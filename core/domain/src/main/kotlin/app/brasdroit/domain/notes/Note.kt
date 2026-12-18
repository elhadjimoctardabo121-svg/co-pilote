package app.brasdroit.domain.notes

import java.time.LocalDate

/** Une note (dictée ou écrite) rattachée à un jour, pour organiser la journée. */
data class Note(
    val id: Long,
    val texte: String,
    val jour: LocalDate,
)
