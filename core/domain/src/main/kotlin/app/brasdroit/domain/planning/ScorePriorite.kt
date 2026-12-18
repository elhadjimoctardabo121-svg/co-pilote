package app.brasdroit.domain.planning

import java.time.Duration
import java.time.Instant

/** Score de priorité entre 0 et 1,1, avec la justification en une phrase. */
data class Score(
    val valeur: Double,
    val urgence: Double,
    val importance: Double,
    val risque: Double,
    val anciennete: Double,
    val explication: String,
)

/**
 * Score explicable : 40 % urgence, 30 % importance, 20 % risque de retard, 10 % ancienneté,
 * plus un bonus (plafonné à 0,1) pour chaque tâche qui en débloque d'autres.
 */
object ScorePriorite {
    private const val POIDS_URGENCE = 0.40
    private const val POIDS_IMPORTANCE = 0.30
    private const val POIDS_RISQUE = 0.20
    private const val POIDS_ANCIENNETE = 0.10
    private const val BONUS_PAR_DEPENDANT = 0.05
    private const val BONUS_MAX = 0.10
    private const val ANCIENNETE_MAX_JOURS = 14.0
    private const val PART_UTILISABLE_DU_TEMPS = 0.4

    fun calculer(
        tache: Tache,
        maintenant: Instant,
        nbDependants: Int = 0,
    ): Score {
        val minutesRestantes = tache.echeance?.let { Duration.between(maintenant, it).toMinutes() }
        val urgence = urgence(minutesRestantes)
        val importance = tache.importance / 5.0
        val risque = risque(tache.dureeMinutes, minutesRestantes)
        val joursAttente = Duration.between(tache.creeLe, maintenant).toMinutes() / MINUTES_PAR_JOUR
        val anciennete = (joursAttente / ANCIENNETE_MAX_JOURS).coerceIn(0.0, 1.0)
        val bonus = (nbDependants * BONUS_PAR_DEPENDANT).coerceAtMost(BONUS_MAX)

        val valeur =
            POIDS_URGENCE * urgence + POIDS_IMPORTANCE * importance +
                POIDS_RISQUE * risque + POIDS_ANCIENNETE * anciennete + bonus
        return Score(
            valeur,
            urgence,
            importance,
            risque,
            anciennete,
            explication(tache, minutesRestantes, joursAttente, nbDependants),
        )
    }

    private fun urgence(minutesRestantes: Long?): Double {
        if (minutesRestantes == null) return 0.05
        val heures = minutesRestantes / MINUTES_PAR_HEURE
        return when {
            heures <= 0 -> 1.0
            heures <= 24 -> 0.9
            heures <= 48 -> 0.7
            heures <= 72 -> 0.55
            heures <= 168 -> 0.4
            else -> 0.1
        }
    }

    private fun risque(
        dureeMinutes: Int,
        minutesRestantes: Long?,
    ): Double {
        if (minutesRestantes == null) return 0.0
        if (minutesRestantes <= 0) return 1.0
        val disponible = minutesRestantes * PART_UTILISABLE_DU_TEMPS
        return (dureeMinutes / disponible).coerceIn(0.0, 1.0)
    }

    private fun explication(
        tache: Tache,
        minutesRestantes: Long?,
        joursAttente: Double,
        nbDependants: Int,
    ): String {
        val morceaux = mutableListOf<String>()
        if (minutesRestantes == null) {
            morceaux += "sans échéance"
        } else if (minutesRestantes <= 0) {
            morceaux += "en retard"
        } else if (minutesRestantes < MINUTES_PAR_JOUR) {
            morceaux += "échéance dans ${minutesRestantes / 60} h"
        } else {
            morceaux += "échéance dans ${(minutesRestantes / MINUTES_PAR_JOUR).toInt()} j"
        }
        morceaux += "importance ${tache.importance}/5"
        if (joursAttente >= 3) morceaux += "en attente depuis ${joursAttente.toInt()} j"
        if (nbDependants > 0) morceaux += "débloque $nbDependants tâche(s)"
        return morceaux.joinToString(", ").replaceFirstChar { it.uppercase() }
    }

    private const val MINUTES_PAR_HEURE = 60.0
    private const val MINUTES_PAR_JOUR = 1440.0
}
