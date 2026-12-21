package app.brasdroit.domain.voix

import java.time.LocalTime

/** Les durées et les rappels dits (« pendant 2 heures », « rappel 15 minutes avant »), en minutes. */
internal object Durees {
    private const val MINUTES_PAR_HEURE = 60
    private const val DEMI_HEURE = 30
    private const val QUART_D_HEURE = 15
    private const val NOMBRE = """(\d+|un|une|deux|trois|quatre|cinq|six)"""
    private const val UNITE = """(minutes?|min|heures?|h)"""
    private val DUREE =
        Regex(
            """\b(?:pendant|durant|duree(?: de)?)\s+(?:(?:une? )?(demi heure|quart d heure)|$NOMBRE\s*$UNITE""" +
                """(?:\s*(\d{2})\b|\s+et demie\b)?)""",
        )
    private val RAPPEL =
        Regex(
            """\b(?:avec )?(?:un )?(?:rappel|rappelle moi|previens moi|prevenez moi|alerte moi)\s+(?:de |d )?""" +
                """(?:(a l heure)|(?:une? )?(demi heure|quart d heure)|""" +
                """$NOMBRE\s*$UNITE(\s+et demie)?)(?:\s+avant)?\b""",
        )

    /** La durée dite à partir de [depuis], effacée du texte par [effacer] ; `null` si absente. */
    fun duree(
        plat: String,
        depuis: Int,
        effacer: (IntRange) -> Unit,
    ): Int? = DUREE.find(plat, depuis)?.also { effacer(it.range) }?.let(::dureeDe)

    /** Le rappel dit (minutes avant le début) ; 0 veut dire « à l'heure juste ». */
    fun rappel(
        plat: String,
        depuis: Int,
        effacer: (IntRange) -> Unit,
    ): Int? = RAPPEL.find(plat, depuis)?.also { effacer(it.range) }?.let(::rappelDe)

    /** Minutes entre deux heures d'une même journée ; `null` si la fin ne suit pas le début. */
    fun entre(
        debut: LocalTime,
        fin: LocalTime,
    ): Int? {
        val m = (fin.hour * MINUTES_PAR_HEURE + fin.minute) - (debut.hour * MINUTES_PAR_HEURE + debut.minute)
        return m.takeIf { it > 0 }
    }

    private fun nombre(mot: String): Int =
        mot.toIntOrNull()
            ?: when (mot) {
                "un", "une" -> 1
                "deux" -> 2
                "trois" -> 3
                "quatre" -> 4
                "cinq" -> 5
                else -> 6
            }

    private fun enMinutes(
        n: Int,
        unite: String,
    ) = if (unite.startsWith("h")) n * MINUTES_PAR_HEURE else n

    private fun dureeDe(m: MatchResult): Int? {
        val g = m.groupValues
        return when {
            g[1] == "demi heure" -> DEMI_HEURE
            g[1] == "quart d heure" -> QUART_D_HEURE
            g[2].isEmpty() -> null
            else -> {
                val base = enMinutes(nombre(g[2]), g[3])
                val reste = g[4].toIntOrNull() ?: if (m.value.endsWith("et demie")) DEMI_HEURE else 0
                (base + reste).takeIf { it > 0 }
            }
        }
    }

    /** Minutes avant le début ; 0 veut dire « à l'heure juste ». */
    private fun rappelDe(m: MatchResult): Int? {
        val g = m.groupValues
        return when {
            g[1].isNotEmpty() -> 0
            g[2] == "demi heure" -> DEMI_HEURE
            g[2] == "quart d heure" -> QUART_D_HEURE
            g[3].isNotEmpty() -> enMinutes(nombre(g[3]), g[4]) + if (g[5].isNotEmpty()) DEMI_HEURE else 0
            else -> null
        }
    }
}
