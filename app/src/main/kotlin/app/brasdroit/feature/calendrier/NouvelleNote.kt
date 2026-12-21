package app.brasdroit.feature.calendrier

import java.time.Instant
import java.time.LocalDate

/** Ce que la fiche « Nouvelle note » enregistre. */
data class NouvelleNote(
    val texte: String,
    val jour: LocalDate,
    val rappel: Instant?,
    val importante: Boolean,
)
