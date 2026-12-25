package app.brasdroit.domain.rappels

import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Phrases
import app.brasdroit.domain.planning.PlageProtegee
import app.brasdroit.domain.planning.Tache
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Quand et à quelle cadence relancer. Les relances tombent entre le brief et le bilan, jamais après. */
data class RegleRelances(
    val intervalleMinutes: Int,
    val brief: LocalTime,
    val bilan: LocalTime,
    val debutJournee: LocalTime,
    val finJournee: LocalTime,
    val plages: List<PlageProtegee>,
)

/**
 * Insistance : relancer, sans harceler, quand une tâche importante n'est pas faite.
 *
 * Tout est calculé par règles, sans IA. Les garde-fous sont les mêmes à chaque fois :
 * - au plus [MAX_PAR_JOUR] relances par jour, en un seul message (la plus pressante, plus un compte des autres) ;
 * - jamais dans une plage protégée, jamais pendant un événement de l'agenda, jamais hors de la journée de travail ;
 * - à la sonnerie, la liste est relue : une tâche faite ou reportée entre-temps ne déclenche plus rien ;
 * - le ton monte d'un cran à chaque relance, la dernière du jour propose de reporter plutôt que d'insister encore.
 */
object Insistance {
    const val MAX_PAR_JOUR = 4
    const val INTERVALLE_MIN = 30
    const val INTERVALLE_MAX = 360
    private const val IMPORTANCE_SEUIL = 4
    private const val IMPORTANCE_SEUIL_ECHEANCE = 3
    private const val HORIZON_HEURES = 36L
    private const val JOURS_A_ESSAYER = 1L
    private const val PREFIXE = "relance"
    private const val ELEMENTS_CLE = 6

    /**
     * Tâches qui méritent une relance : sans date, ou dont l'échéance est passée, ou datées sans heure le jour même ;
     * et importantes (ou moyennes à échéance proche). Une tâche à heure fixe n'est jamais relancée avant son heure :
     * ses propres rappels suffisent ; une tâche datée n'est jamais relancée les jours d'avant (règle du 24/12/2026).
     */
    fun concernees(
        taches: List<Tache>,
        moment: Instant,
        zone: ZoneId,
    ): List<Tache> {
        val jour = moment.atZone(zone).toLocalDate()
        return taches
            .filter { t ->
                val e = t.echeance
                when {
                    t.faite -> false
                    e == null -> t.importance >= IMPORTANCE_SEUIL
                    t.importance < IMPORTANCE_SEUIL_ECHEANCE -> false
                    // Le jour du calendrier, pas 24 h glissantes : à 20 h, une tâche de demain ne dit rien.
                    e.atZone(zone).toLocalDate().isAfter(jour) -> false
                    t.rappelMinutes == Rappels.AUCUN_RAPPEL -> false
                    else -> t.rappelMinutes == null || e.isBefore(moment)
                }
            }.sortedWith(
                compareBy<Tache> { it.echeance ?: Instant.MAX }.thenByDescending { it.importance }.thenBy { it.creeLe },
            )
    }

    /** Heures de relance d'un jour : brief + n × intervalle, en deçà du bilan, sans les heures interdites. */
    fun creneaux(
        jour: LocalDate,
        zone: ZoneId,
        regle: RegleRelances,
        evenements: List<Evenement>,
    ): List<Instant> {
        val pas = Duration.ofMinutes(regle.intervalleMinutes.toLong())
        val fin = jour.atTime(regle.bilan).atZone(zone).toInstant()
        return generateSequence(
            jour
                .atTime(regle.brief)
                .atZone(zone)
                .toInstant()
                .plus(pas),
        ) { it.plus(pas) }
            .takeWhile { it.isBefore(fin) }
            .filter { autorise(it.atZone(zone).toLocalTime(), regle) }
            .filter { libre(it, evenements) }
            .take(MAX_PAR_JOUR)
            .toList()
    }

    /** Vrai si aucun rendez-vous (hors « toute la journée ») n'est en cours à cet instant. */
    internal fun libre(
        quand: Instant,
        evenements: List<Evenement>,
    ): Boolean = evenements.none { !it.toutLaJournee && !quand.isBefore(it.debut) && quand.isBefore(it.fin) }

    internal fun autorise(
        heure: LocalTime,
        regle: RegleRelances,
    ): Boolean =
        !heure.isBefore(regle.debutJournee) &&
            heure.isBefore(regle.finJournee) &&
            regle.plages.none { contient(it, heure) }

    private fun contient(
        plage: PlageProtegee,
        heure: LocalTime,
    ): Boolean =
        if (plage.debut.isBefore(plage.fin)) {
            !heure.isBefore(plage.debut) && heure.isBefore(plage.fin)
        } else {
            !heure.isBefore(plage.debut) || heure.isBefore(plage.fin)
        }

    /**
     * Relances à programmer. Rien n'est programmé s'il n'y a aucune tâche à relancer : un jour tranquille reste
     * silencieux. La clé porte le rang et le total du jour, ce qui règle le ton à la sonnerie.
     */
    fun prochaines(
        maintenant: Instant,
        zone: ZoneId,
        taches: List<Tache>,
        evenements: List<Evenement>,
        regle: RegleRelances,
    ): List<Rappel> {
        val limite = maintenant.plus(Duration.ofHours(HORIZON_HEURES))
        val aujourdhui = maintenant.atZone(zone).toLocalDate()
        return (0L..JOURS_A_ESSAYER)
            .flatMap { decalage ->
                val jour = aujourdhui.plusDays(decalage)
                val creneaux = creneaux(jour, zone, regle, evenements)
                creneaux.mapIndexed {
                    i,
                    quand,
                    ->
                    Rappel(quand, TypeRappel.RELANCE, "Relance", cle(jour, i + 1, creneaux.size))
                }
            }.filter { it.quand.isAfter(maintenant) && !it.quand.isAfter(limite) }
            // Chaque créneau est jugé à SON heure : celui de ce soir ne sonne pas pour une tâche de demain.
            .filter { concernees(taches, it.quand, zone).isNotEmpty() }
    }

    private fun cle(
        jour: LocalDate,
        rang: Int,
        total: Int,
    ) = "$PREFIXE-$jour-$rang-$total"

    /** Rang et total lus dans la clé ; `null` si la clé n'est pas celle d'une relance. */
    fun lireCle(cle: String): Pair<Int, Int>? {
        val morceaux = cle.split('-')
        if (morceaux.size != ELEMENTS_CLE || morceaux[0] != PREFIXE) return null
        val rang = morceaux[4].toIntOrNull() ?: return null
        val total = morceaux[5].toIntOrNull() ?: return null
        return if (rang in 1..total) rang to total else null
    }

    /** Phrase de la relance, ou `null` s'il n'y a plus rien à relancer (tâche faite ou reportée entre-temps). */
    fun phrase(
        cle: String,
        taches: List<Tache>,
        maintenant: Instant,
        zone: ZoneId,
    ): String? {
        val (rang, total) = lireCle(cle) ?: return null
        val aRelancer = concernees(taches, maintenant, zone)
        val premiere = aRelancer.firstOrNull() ?: return null
        val autres = aRelancer.size - 1
        val corps =
            when {
                rang == total && total > 1 ->
                    "Dernière relance du jour : la tâche « ${premiere.titre} » n'est pas faite. " +
                        "Faites-la maintenant, ou reportez-la à demain."
                rang == 1 -> "Rappel : la tâche « ${premiere.titre} » n'est pas encore faite.${echeance(
                    premiere,
                    maintenant,
                    zone,
                )}"
                else -> "La tâche « ${premiere.titre} » attend toujours.${echeance(
                    premiere,
                    maintenant,
                    zone,
                )} C'est le moment."
            }
        return corps + suite(autres)
    }

    private fun echeance(
        tache: Tache,
        maintenant: Instant,
        zone: ZoneId,
    ): String {
        val limite = tache.echeance ?: return ""
        return if (limite.isBefore(maintenant)) {
            " L'échéance est dépassée."
        } else {
            " Échéance à ${Phrases.heure(limite, zone)}."
        }
    }

    private fun suite(autres: Int): String =
        when (autres) {
            0 -> ""
            1 -> " Une autre tâche importante attend aussi."
            else -> " $autres autres tâches importantes attendent aussi."
        }
}
