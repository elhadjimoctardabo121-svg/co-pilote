package app.brasdroit.domain.planning

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Gabarits de phrases courtes en français, utilisés à l'écran et plus tard par la voix. */
object Phrases {
    private const val SECONDES_PAR_MINUTE = 60L
    private const val MINUTES_PAR_HEURE = 60L

    fun heure(
        instant: Instant,
        zone: ZoneId,
    ): String = DateTimeFormatter.ofPattern("HH:mm").withZone(zone).format(instant)

    fun compteARebours(
        maintenant: Instant,
        debut: Instant,
        fin: Instant,
        zone: ZoneId,
    ): String {
        if (!maintenant.isBefore(fin)) return "terminé"
        if (!maintenant.isBefore(debut)) return "en cours, fin à ${heure(fin, zone)}"
        val minutes = (Duration.between(maintenant, debut).seconds + SECONDES_PAR_MINUTE - 1) / SECONDES_PAR_MINUTE
        if (minutes < MINUTES_PAR_HEURE) return "dans $minutes min"
        val heures = minutes / MINUTES_PAR_HEURE
        val reste = minutes % MINUTES_PAR_HEURE
        return if (reste == 0L) "dans $heures h" else "dans $heures h ${reste.toString().padStart(2, '0')}"
    }

    fun echeance(
        echeance: Instant?,
        maintenant: Instant,
        zone: ZoneId,
    ): String {
        if (echeance == null) return "Sans échéance"
        val jourCourt = DateTimeFormatter.ofPattern("d MMM", Locale.FRENCH).withZone(zone)
        val heure = heure(echeance, zone)
        val jourEcheance = echeance.atZone(zone).toLocalDate()
        val aujourdhui = maintenant.atZone(zone).toLocalDate()
        return when {
            echeance.isBefore(maintenant) -> "En retard : ${jourCourt.format(echeance)} à $heure"
            jourEcheance == aujourdhui -> "Aujourd'hui à $heure"
            jourEcheance == aujourdhui.plusDays(1) -> "Demain à $heure"
            else -> "${jourCourt.format(echeance)} à $heure"
        }
    }
}
