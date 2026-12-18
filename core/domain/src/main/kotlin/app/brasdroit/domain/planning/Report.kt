package app.brasdroit.domain.planning

import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** Règle du geste « Reporter à demain ». */
object Report {
    private val HEURE_PAR_DEFAUT: LocalTime = LocalTime.of(18, 0)

    /**
     * Nouvelle échéance : demain, à l'heure de l'ancienne échéance (18 h si la tâche n'en avait pas).
     * Une tâche déjà en retard est elle aussi ramenée à demain, pas à aujourd'hui.
     */
    fun nouvelleEcheance(
        actuelle: Instant?,
        maintenant: Instant,
        zone: ZoneId,
    ): Instant {
        val demain = maintenant.atZone(zone).toLocalDate().plusDays(1)
        val heure = actuelle?.atZone(zone)?.toLocalTime() ?: HEURE_PAR_DEFAUT
        return demain.atTime(heure).atZone(zone).toInstant()
    }
}
