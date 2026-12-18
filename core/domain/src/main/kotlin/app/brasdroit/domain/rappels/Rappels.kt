package app.brasdroit.domain.rappels

import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Phrases
import app.brasdroit.domain.planning.Placement
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

enum class TypeRappel { BRIEF, BILAN, ANTICIPE, A_LHEURE, RELANCE }

/**
 * Un réveil à programmer. [cle] est stable d'un calcul à l'autre : la même échéance donne la même clé,
 * ce qui permet de remplacer une alarme existante au lieu d'en empiler une seconde.
 */
data class Rappel(
    val quand: Instant,
    val type: TypeRappel,
    val titre: String,
    val cle: String,
)

/** Heures fixées avec l'utilisateur : brief à 10:00, bilan à 20:00, rappels 30 minutes avant puis à l'heure. */
data class Horaires(
    val brief: LocalTime = LocalTime.of(10, 0),
    val bilan: LocalTime = LocalTime.of(20, 0),
    val avanceMinutes: Long = 30,
)

/** Calcul pur des prochains rappels. Rien n'est inventé : seuls l'agenda et les tâches placées en produisent. */
object Rappels {
    private const val HORIZON_HEURES = 36L
    private const val JOURS_A_ESSAYER = 2L

    fun prochains(
        maintenant: Instant,
        zone: ZoneId,
        evenements: List<Evenement>,
        placements: List<Placement>,
        horaires: Horaires = Horaires(),
    ): List<Rappel> {
        val limite = maintenant.plus(Duration.ofHours(HORIZON_HEURES))
        val agenda =
            evenements
                .filter { !it.toutLaJournee }
                .flatMap { echeances("evt", it.id, it.titre, it.debut, horaires) }
        val taches =
            placements.flatMap { echeances("tache", it.tache.id, it.tache.titre, it.creneau.debut, horaires) }
        return (quotidiens(maintenant, zone, horaires) + agenda + taches)
            .filter { it.quand.isAfter(maintenant) && !it.quand.isAfter(limite) }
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

    private fun echeances(
        origine: String,
        id: Long,
        titre: String,
        debut: Instant,
        horaires: Horaires,
    ): List<Rappel> {
        val base = "$origine-$id-${debut.epochSecond}"
        return listOf(
            Rappel(debut.minus(Duration.ofMinutes(horaires.avanceMinutes)), TypeRappel.ANTICIPE, titre, "$base-avant"),
            Rappel(debut, TypeRappel.A_LHEURE, titre, "$base-heure"),
        )
    }

    /** Phrase des rappels d'événement. Brief et bilan sont composés à la sonnerie, avec le plan du moment. */
    fun phrase(
        rappel: Rappel,
        zone: ZoneId,
        avanceMinutes: Long = Horaires().avanceMinutes,
        debut: Instant? = null,
    ): String =
        when (rappel.type) {
            TypeRappel.ANTICIPE ->
                "Dans $avanceMinutes minutes : ${rappel.titre}" +
                    (debut?.let { " à ${Phrases.heure(it, zone)}" } ?: "") + "."
            TypeRappel.A_LHEURE -> "C'est l'heure : ${rappel.titre}."
            TypeRappel.BRIEF -> "Brief du matin."
            TypeRappel.BILAN -> "Bilan du soir."
            TypeRappel.RELANCE -> "Relance."
        }
}
