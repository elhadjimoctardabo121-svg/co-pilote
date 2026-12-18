package app.brasdroit.domain.planning

import java.time.Duration
import java.time.Instant
import java.time.LocalDate

data class PrevisionJour(
    val date: LocalDate,
    val minutesUtilisables: Long,
    val minutesDues: Long,
    val nbEcheances: Int,
) {
    val ratio: Double
        get() =
            when {
                minutesUtilisables > 0 -> minutesDues.toDouble() / minutesUtilisables
                minutesDues > 0 -> Double.POSITIVE_INFINITY
                else -> 0.0
            }
}

data class Previsions(
    val jours: List<PrevisionJour>,
    /** Tâches non faites dont l'échéance est déjà dépassée. */
    val nbEnRetard: Int,
    val retardMaxJours: Long,
    val joursCritiques: List<LocalDate>,
    val joursEcheancesRegroupees: List<LocalDate>,
)

object Previsions7Jours {
    private const val SEUIL_CRITIQUE = 0.9
    private const val ECHEANCES_REGROUPEES = 3
    private const val NB_JOURS = 7

    /**
     * Charge des 7 jours à partir de [debut]. Les tâches en retard sont comptées sur le premier jour ;
     * celles qui échoient au-delà de la semaine sont ignorées.
     */
    fun calculer(
        debut: LocalDate,
        taches: List<Tache>,
        evenements: List<Evenement>,
        p: Parametres,
        maintenant: Instant,
    ): Previsions {
        val zone = p.zone
        val aujourdhui = maintenant.atZone(zone).toLocalDate()
        val actives = taches.filter { !it.faite && it.echeance != null }

        val jours =
            (0 until NB_JOURS).map { i ->
                val date = debut.plusDays(i.toLong())
                val libres = Creneaux.libres(date, evenements, p, apres = if (date == aujourdhui) maintenant else null)
                val utilisables = libres.sumOf { it.minutes } * (100 - p.tamponPourcent) / 100
                val dues =
                    actives.filter { t ->
                        val jourEcheance = t.echeance!!.atZone(zone).toLocalDate()
                        if (i == 0) !jourEcheance.isAfter(date) else jourEcheance == date
                    }
                PrevisionJour(date, utilisables, dues.sumOf { it.dureeMinutes }.toLong(), dues.size)
            }

        val enRetard = actives.filter { it.echeance!! < maintenant }
        val retardMax = enRetard.maxOfOrNull { Duration.between(it.echeance, maintenant).toDays() } ?: 0L
        return Previsions(
            jours = jours,
            nbEnRetard = enRetard.size,
            retardMaxJours = retardMax,
            joursCritiques = jours.filter { it.minutesDues > 0 && it.ratio >= SEUIL_CRITIQUE }.map { it.date },
            joursEcheancesRegroupees = jours.filter { it.nbEcheances >= ECHEANCES_REGROUPEES }.map { it.date },
        )
    }
}
