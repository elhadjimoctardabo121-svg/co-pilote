package app.brasdroit.domain.rappels

import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Phrases
import app.brasdroit.domain.planning.Placement
import app.brasdroit.domain.planning.Tache
import app.brasdroit.domain.voix.Brief
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

enum class TypeRappel { BRIEF, BILAN, ANTICIPE, A_LHEURE, RELANCE, VERIFICATION, COURRIEL, FIN, NOTE }

/**
 * Un réveil à programmer. [cle] est stable d'un calcul à l'autre : la même échéance donne la même clé,
 * ce qui permet de remplacer une alarme existante au lieu d'en empiler une seconde.
 */
data class Rappel(
    val quand: Instant,
    val type: TypeRappel,
    val titre: String,
    val cle: String,
    /** Avance propre à ce rappel (choisie à la voix) ; `null` : celle des réglages. */
    val avanceMinutes: Long? = null,
)

/** Heures fixées avec l'utilisateur : brief à 10:00, bilan à 20:00, rappels 1 h avant puis toutes les 30 min. */
data class Horaires(
    val brief: LocalTime = LocalTime.of(10, 0),
    val bilan: LocalTime = LocalTime.of(20, 0),
    val avanceMinutes: Long = 60,
    /** Point de contrôle « rien oublié d'enregistrer ? » toutes les N heures après le brief ; 0 le coupe. */
    val verificationHeures: Int = 3,
    /** Vérification des nouveaux e-mails toutes les N minutes pendant la journée ; 0 la coupe. */
    val courrielMinutes: Int = 0,
    val debutJournee: LocalTime = LocalTime.of(7, 0),
    val finJournee: LocalTime = LocalTime.of(21, 0),
    /** Un rappel muet à la fin de chaque rendez-vous : « une note ou une suite à donner ? ». */
    val finReunion: Boolean = false,
    /** Nuit : ni point de contrôle, ni relance, ni e-mails. Les rappels de rendez-vous et de tâches ne changent pas. */
    val silenceDebut: LocalTime = LocalTime.of(22, 0),
    val silenceFin: LocalTime = LocalTime.of(6, 0),
) {
    /** Vrai si [heure] tombe dans la nuit de silence (qui peut passer minuit). */
    fun enSilence(heure: LocalTime): Boolean =
        when {
            silenceDebut == silenceFin -> false
            silenceDebut.isBefore(silenceFin) -> !heure.isBefore(silenceDebut) && heure.isBefore(silenceFin)
            else -> !heure.isBefore(silenceDebut) || heure.isBefore(silenceFin)
        }

    /** Les rappels « de confort » qui se taisent la nuit ; ceux d'un rendez-vous ou d'une tâche sonnent toujours. */
    fun filtrerNuit(
        rappels: List<Rappel>,
        zone: ZoneId,
    ): List<Rappel> = rappels.filterNot { it.type in TYPES_NUIT && enSilence(it.quand.atZone(zone).toLocalTime()) }

    private companion object {
        val TYPES_NUIT = setOf(TypeRappel.VERIFICATION, TypeRappel.RELANCE, TypeRappel.COURRIEL)
    }
}

/** Une note qui a une heure de rappel. */
data class NoteARappeler(
    val id: Long,
    val texte: String,
    val quand: Instant,
)

/** Calcul pur des prochains rappels. Rien n'est inventé : seuls l'agenda et les tâches placées en produisent. */
object Rappels {
    private const val HORIZON_HEURES = 36L
    private const val JOURS_A_ESSAYER = 2L
    private const val PAS_MINUTES = 30L
    private const val IMPORTANTE = 4
    private const val AVANCE_IMPORTANTE = 120
    private const val AVANCE_NORMALE = 60

    /** « Non » choisi pour une tâche qui a une heure : elle ne sonne jamais, ni avant, ni à l'heure, ni après. */
    const val AUCUN_RAPPEL = -1

    /** Dite à voix haute puis affichée : une question, jamais une écoute en arrière-plan. */
    const val VERIFICATION =
        "Point de contrôle. Avez-vous un événement ou une tâche à enregistrer ? Touchez le micro et dites par exemple : ajoute, suivi de la tâche."

    fun prochains(
        maintenant: Instant,
        zone: ZoneId,
        evenements: List<Evenement>,
        placements: List<Placement>,
        horaires: Horaires = Horaires(),
        taches: List<Tache> = emptyList(),
        notes: List<NoteARappeler> = emptyList(),
    ): List<Rappel> {
        val limite = maintenant.plus(Duration.ofHours(HORIZON_HEURES))
        val agenda =
            evenements
                .filter { !it.toutLaJournee }
                .flatMap { echeances("evt", it.id, it.titre, it.debut, horaires, it.rappelMinutes) }
        val fins =
            if (!horaires.finReunion) {
                emptyList()
            } else {
                evenements
                    .filter {
                        !it.toutLaJournee
                    }.map { Rappel(it.fin, TypeRappel.FIN, it.titre, "fin-${it.id}-${it.fin.epochSecond}") }
            }
        val placees =
            // Tâche sans heure, placée par le planificateur : 30 min avant puis à l'heure, et elle glisse (relance).
            // Règle du 24/12/2026 : une tâche dont l'utilisateur a fixé l'heure (donc son rappel) n'a QUE ses propres
            // rappels ; une tâche datée sans heure n'est annoncée que le jour même. Jamais les jours d'avant.
            placements.filter { sansRappelPropre(it.tache, it.creneau.debut, zone) }.flatMap {
                echeances(
                    "tache",
                    it.tache.id,
                    it.tache.titre,
                    it.creneau.debut,
                    horaires,
                    PAS_MINUTES.toInt(),
                )
            }
        val rappelees = taches.filter { !it.faite }.flatMap(::rappelsDeTache)
        return (
            quotidiens(maintenant, zone, horaires) + courriels(maintenant, zone, horaires) + agenda + fins + placees +
                rappelees + notes.flatMap(::rappelDeNote)
        ).filter { it.quand.isAfter(maintenant) && !it.quand.isAfter(limite) }
            .let { horaires.filtrerNuit(it, zone) }
            .sortedBy { it.quand }
    }

    private fun quotidiens(
        maintenant: Instant,
        zone: ZoneId,
        horaires: Horaires,
    ): List<Rappel> {
        val aujourdhui = maintenant.atZone(zone).toLocalDate()
        return (0L..JOURS_A_ESSAYER).flatMap { decalage ->
            val jour = aujourdhui.plusDays(decalage)
            verifications(jour, zone, horaires) +
                listOf(
                    Rappel(
                        jour.atTime(horaires.brief).atZone(zone).toInstant(),
                        TypeRappel.BRIEF,
                        "Brief du matin",
                        "brief-$jour",
                    ),
                    Rappel(
                        jour.atTime(horaires.bilan).atZone(zone).toInstant(),
                        TypeRappel.BILAN,
                        "Bilan du soir",
                        "bilan-$jour",
                    ),
                )
        }
    }

    /** Un seul créneau à la fois, le prochain : la sonnerie reprogramme le suivant. */
    private fun courriels(
        maintenant: Instant,
        zone: ZoneId,
        horaires: Horaires,
    ): List<Rappel> {
        if (horaires.courrielMinutes <= 0) return emptyList()
        val pas = horaires.courrielMinutes.toLong()
        val aujourdhui = maintenant.atZone(zone).toLocalDate()
        val prochain =
            (0L..1L).firstNotNullOfOrNull { decalage ->
                val jour = aujourdhui.plusDays(decalage)
                generateSequence(jour.atTime(horaires.debutJournee)) { it.plusMinutes(pas) }
                    .takeWhile { !it.isAfter(jour.atTime(horaires.finJournee)) }
                    .map { it.atZone(zone).toInstant() }
                    .firstOrNull { it.isAfter(maintenant) }
            } ?: return emptyList()
        return listOf(Rappel(prochain, TypeRappel.COURRIEL, "Courriels", "courriel-${prochain.epochSecond}"))
    }

    /** Brief + 2 h, + 4 h… tant que l'on reste avant le bilan : à 10:00 et 20:00, cela donne 12, 14, 16 et 18 h. */
    private fun verifications(
        jour: LocalDate,
        zone: ZoneId,
        horaires: Horaires,
    ): List<Rappel> {
        if (horaires.verificationHeures <= 0) return emptyList()
        return generateSequence(horaires.brief.plusHours(horaires.verificationHeures.toLong())) {
            it.plusHours(horaires.verificationHeures.toLong())
        }.takeWhile { it.isAfter(horaires.brief) && it.isBefore(horaires.bilan) }
            .map { heure ->
                Rappel(
                    jour.atTime(heure).atZone(zone).toInstant(),
                    TypeRappel.VERIFICATION,
                    "Point de contrôle",
                    "verif-$jour-$heure",
                )
            }.toList()
    }

    private fun echeances(
        origine: String,
        id: Long,
        titre: String,
        debut: Instant,
        horaires: Horaires,
        rappelMinutes: Int? = null,
    ): List<Rappel> {
        val base = "$origine-$id-${debut.epochSecond}"
        val avance = rappelMinutes?.toLong() ?: horaires.avanceMinutes
        val heure = Rappel(debut, TypeRappel.A_LHEURE, titre, "$base-heure")
        // Règle du 21/12/2026 : à partir de l'avance choisie, puis toutes les 30 minutes jusqu'à l'heure
        // (1 h avant → 1 h, 30 min, à l'heure). Rien ne sonne avant.
        val avants =
            generateSequence(avance) { it - PAS_MINUTES }
                .takeWhile { it > 0L }
                .map { m ->
                    val cle = if (m == avance) "$base-avant" else "$base-avant$m"
                    Rappel(debut.minus(Duration.ofMinutes(m)), TypeRappel.ANTICIPE, titre, cle, m)
                }.toList()
        return avants + heure
    }

    /** Vrai si la tâche n'a pas de rappel réglé à respecter : sans heure, et due ce jour-là au plus tard. */
    fun sansRappelPropre(
        t: Tache,
        moment: Instant,
        zone: ZoneId,
    ): Boolean {
        if (t.rappelMinutes != null) return false
        val echeance = t.echeance ?: return true
        return !echeance.atZone(zone).toLocalDate().isAfter(moment.atZone(zone).toLocalDate())
    }

    /** Une note rappelée une seule fois, à l'heure choisie en l'enregistrant. */
    private fun rappelDeNote(n: NoteARappeler): List<Rappel> =
        listOf(Rappel(n.quand, TypeRappel.NOTE, n.texte, "note-${n.id}-${n.quand.epochSecond}"))

    /** Une tâche dont l'utilisateur a demandé un rappel : il sonne avant l'échéance et à l'heure juste. */
    private fun rappelsDeTache(t: Tache): List<Rappel> {
        val echeance = t.echeance ?: return emptyList()
        val choisi = t.rappelMinutes?.takeIf { it >= 0 } ?: return emptyList()
        return echeances("tache-due", t.id, t.titre, echeance, Horaires(), avanceDeTache(t.importance, choisi))
    }

    /**
     * Règle du 24/12/2026 : l'avance choisie par l'utilisateur est respectée telle quelle, puis toutes les 30 min
     * jusqu'à l'heure. (Une tâche importante propose 2 h par défaut à sa création, voir [avanceParDefaut].)
     */
    @Suppress("UNUSED_PARAMETER")
    fun avanceDeTache(
        importance: Int,
        choisi: Int,
    ): Int = choisi

    /** Avance proposée à la création quand l'utilisateur n'en choisit pas : 2 h si importante, sinon 1 h. */
    fun avanceParDefaut(importance: Int): Int = if (importance >= IMPORTANTE) AVANCE_IMPORTANTE else AVANCE_NORMALE

    /** Phrase des rappels d'événement. Brief et bilan sont composés à la sonnerie, avec le plan du moment. */
    fun phrase(
        rappel: Rappel,
        zone: ZoneId,
        avanceMinutes: Long = Horaires().avanceMinutes,
        debut: Instant? = null,
    ): String =
        when (rappel.type) {
            TypeRappel.ANTICIPE ->
                "Dans ${Brief.dureeParlee(rappel.avanceMinutes ?: avanceMinutes)} : ${rappel.titre}" +
                    (debut?.let { " à ${Phrases.heure(it, zone)}" } ?: "") + "."
            TypeRappel.A_LHEURE -> "C'est l'heure : ${rappel.titre}."
            TypeRappel.BRIEF -> "Brief du matin."
            TypeRappel.BILAN -> "Bilan du soir."
            TypeRappel.RELANCE -> "Relance."
            TypeRappel.VERIFICATION -> VERIFICATION
            TypeRappel.COURRIEL -> "Nouveaux e-mails."
            TypeRappel.NOTE -> "Note : ${rappel.titre}"
            TypeRappel.FIN ->
                "« ${rappel.titre} » est terminé. Une note, une décision ou une suite à donner ? Touchez pour la dicter."
        }
}
