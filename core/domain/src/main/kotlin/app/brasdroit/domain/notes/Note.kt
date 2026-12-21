package app.brasdroit.domain.notes

import java.time.Instant
import java.time.LocalDate

/** Une note (dictée ou écrite) rattachée à un jour, pour organiser la journée. */
data class Note(
    val id: Long,
    val texte: String,
    val jour: LocalDate,
    /** Heure du rappel choisie en l'enregistrant ; `null` : jamais rappelée. */
    val rappel: Instant? = null,
    val importante: Boolean = false,
)
