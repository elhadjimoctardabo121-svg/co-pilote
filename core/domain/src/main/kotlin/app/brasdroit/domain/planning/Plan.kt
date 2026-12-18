package app.brasdroit.domain.planning

import java.time.LocalDate

data class Placement(
    val tache: Tache,
    val creneau: Creneau,
    /** Justification en une phrase, tirée du score. */
    val raison: String,
)

enum class MotifNonPlacee {
    /** Plus de place une fois la marge de sécurité réservée. */
    PLUS_DE_PLACE,

    /** Plus longue que le plus grand créneau libre : à découper. */
    TROP_LONGUE,

    /** Une tâche dont elle dépend n'est pas terminée. */
    BLOQUEE_PAR_DEPENDANCE,
}

data class NonPlacee(
    val tache: Tache,
    val motif: MotifNonPlacee,
)

enum class ActionProposee { REPORTER, DELEGUER_OU_SUPPRIMER, DECOUPER, DECIDER }

data class Proposition(
    val tache: Tache,
    val action: ActionProposee,
    val phrase: String,
)

enum class NiveauCharge { LEGERE, NORMALE, CHARGEE, SURCHARGE }

data class Charge(
    val minutesLibres: Long,
    val minutesUtilisables: Long,
    val minutesDemandees: Long,
    val minutesPlanifiees: Long,
) {
    val ratio: Double
        get() =
            when {
                minutesUtilisables > 0 -> minutesDemandees.toDouble() / minutesUtilisables
                minutesDemandees > 0 -> Double.POSITIVE_INFINITY
                else -> 0.0
            }

    val surcharge: Boolean get() = ratio > 1.0

    val niveau: NiveauCharge
        get() =
            when {
                ratio > 1.0 -> NiveauCharge.SURCHARGE
                ratio > SEUIL_CHARGEE -> NiveauCharge.CHARGEE
                ratio > SEUIL_NORMALE -> NiveauCharge.NORMALE
                else -> NiveauCharge.LEGERE
            }

    private companion object {
        const val SEUIL_CHARGEE = 0.8
        const val SEUIL_NORMALE = 0.4
    }
}

data class Plan(
    val date: LocalDate,
    val evenements: List<Evenement>,
    val evenementsToutLaJournee: List<Evenement>,
    val conflits: List<Pair<Evenement, Evenement>>,
    val placements: List<Placement>,
    val nonPlacees: List<NonPlacee>,
    val propositions: List<Proposition>,
    val creneauxLibres: List<Creneau>,
    val charge: Charge,
)
