package app.brasdroit.domain.rappels

import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Tache
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Règle du 19/12/2026 : « les tâches sans heure fixe doivent être annoncées toutes les 30 minutes jusqu'à leur prise
 * en charge ».
 *
 * Chaque tâche a son propre rythme, compté depuis sa création. Il ne dépend ni des autres tâches ni du moment du
 * calcul : avant la version 0.24.1, le rappel suivait la place de la tâche dans le plan du jour, et chaque recalcul
 * la repoussait derrière les autres. Elle pouvait alors ne plus jamais sonner.
 *
 * On ne sonne que dans la journée réglée, hors plage protégée et hors rendez-vous. Une tâche datée sans heure n'est
 * annoncée qu'à partir de son jour (règle du 24/12/2026).
 */
object SansHeure {
    private const val PAS_S = 30 * 60L
    private const val HORIZON_HEURES = 36L

    /** Le prochain rappel de chaque tâche sans heure ; la sonnerie reprogramme le suivant. */
    fun prochains(
        maintenant: Instant,
        zone: ZoneId,
        taches: List<Tache>,
        evenements: List<Evenement>,
        regle: RegleRelances,
    ): List<Rappel> {
        val limite = maintenant.plus(Duration.ofHours(HORIZON_HEURES))
        val aFaire = taches.filter { !it.faite }.map { it.id }.toSet()
        return taches
            .filter { t -> !t.faite && t.rappelMinutes == null && t.dependDe.none { it in aFaire } }
            .mapNotNull { t ->
                generateSequence(suivant(t.creeLe, maintenant)) { it.plusSeconds(PAS_S) }
                    .takeWhile { !it.isAfter(limite) }
                    .firstOrNull { permis(it, t, zone, evenements, regle) }
                    ?.let { Rappel(it, TypeRappel.A_LHEURE, t.titre, "tache-${t.id}-${it.epochSecond}-heure") }
            }
    }

    /** Premier multiple de 30 minutes depuis la création, strictement après [maintenant]. */
    private fun suivant(
        creeLe: Instant,
        maintenant: Instant,
    ): Instant {
        val ecoule = Duration.between(creeLe, maintenant).seconds.coerceAtLeast(0)
        return creeLe.plusSeconds((ecoule / PAS_S + 1) * PAS_S)
    }

    private fun permis(
        quand: Instant,
        t: Tache,
        zone: ZoneId,
        evenements: List<Evenement>,
        regle: RegleRelances,
    ): Boolean {
        val moment = quand.atZone(zone)
        // Une tâche datée attend son jour : son échéance tombe avant la fin du jour où l'on sonnerait.
        val finDuJour =
            moment
                .toLocalDate()
                .plusDays(1)
                .atStartOfDay(zone)
                .toInstant()
        val sonJour = t.echeance?.isBefore(finDuJour) ?: true
        return sonJour && Insistance.autorise(moment.toLocalTime(), regle) && Insistance.libre(quand, evenements)
    }
}
