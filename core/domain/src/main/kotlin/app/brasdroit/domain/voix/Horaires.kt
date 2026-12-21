package app.brasdroit.domain.voix

import java.time.LocalTime

/** Repère dans un texte aplati l'heure dite : « à 14 h 30 », « de 10 h à 12 h », « jeudi 17h », « le matin ». */
internal object Horaires {
    private const val MIDI = 12
    private const val MAX_HEURE = 23
    private const val MAX_MINUTE = 59
    private const val GROUPE_MOT = 3
    private const val DEMI = 30
    private const val QUART = 15
    private const val DERNIERE_HEURE_DU_SOIR = 6
    private const val MATIN = 9
    private const val APRES_MIDI = 14
    private const val SOIR = 19

    private val HEURE =
        Regex("""\ba\s+(\d{1,2})\s*(?:h|heures?)(?![a-z])(?:\s*(\d{2})\b)?|\ba\s+(midi|minuit)\b""")
    private val HEURE_NUE =
        Regex(
            """(?<![\d/])(?<!de )(?<!pour )(?<!pendant )(?<!durant )(?<!dans )\b(\d{1,2})\s*h(?![a-z])""" +
                """(?:\s*(\d{2})\b)?""",
        )
    private val MIDI_NU = Regex("""(?<!apres )\b(midi|minuit)\b""")
    private val PRECISION = Regex("""\s+(du matin|de la nuit|du soir|de l apres midi)\b""")
    private val SUFFIXE = Regex("""\s+(et demie?|et quart|moins le quart|moins (\d{1,2}))\b""")
    private val MOMENT = Regex("""\b(?:ce |cet )?(matin|apres midi|soir)\b""")
    private val PLAGE =
        Regex("""\bde\s+(\d{1,2})\s*(?:h|heures?)\s*(\d{2})?\s+a\s+(\d{1,2})\s*(?:h|heures?)\s*(\d{2})?\b""")

    private fun valide(
        h: Int,
        min: Int,
    ): LocalTime? = if (h in 0..MAX_HEURE && min in 0..MAX_MINUTE) LocalTime.of(h, min) else null

    /** « de 10 h à 12 h » : début, fin et place dans le texte. */
    fun plage(
        plat: String,
        depuis: Int,
    ): Triple<LocalTime, LocalTime, IntRange>? {
        val m = PLAGE.find(plat, depuis) ?: return null
        val g = m.groupValues
        val debut = valide(g[1].toInt(), g[2].toIntOrNull() ?: 0) ?: return null
        val fin = valide(g[3].toInt(), g[4].toIntOrNull() ?: 0) ?: return null
        return Triple(debut, fin, m.range)
    }

    /** « le matin » 9 h, « l'après-midi » 14 h, « le soir » 19 h : une heure par défaut, si aucune n'est dite. */
    fun moment(
        plat: String,
        depuis: Int,
    ): Pair<LocalTime, IntRange>? {
        val m = MOMENT.find(plat, depuis) ?: return null
        val h =
            when (m.groupValues[1]) {
                "matin" -> MATIN
                "soir" -> SOIR
                else -> APRES_MIDI
            }
        return LocalTime.of(h, 0) to m.range
    }

    /** L'heure dite (« à 14 h 30 », « à midi », « jeudi 17h », « à 8 heures moins le quart ») et sa place. */
    fun heure(
        plat: String,
        depuis: Int,
    ): Pair<LocalTime, IntRange>? {
        val m = HEURE.find(plat, depuis) ?: HEURE_NUE.find(plat, depuis)
        if (m == null) return MIDI_NU.find(plat, depuis)?.let { heureDeMidi(it.value) to it.range }
        val mot = if (m.groups.size > GROUPE_MOT) m.groups[GROUPE_MOT]?.value else null
        val h =
            if (mot == null) {
                m.groupValues[1].toInt()
            } else if (mot == "midi") {
                MIDI
            } else {
                0
            }
        val base = valide(h, m.groups[2]?.value?.toInt() ?: 0) ?: return null
        val suffixe = SUFFIXE.matchAt(plat, m.range.last + 1)
        val corrigee = suffixe?.let { corriger(base, it.groupValues[1], it.groupValues[2]) } ?: base
        val fin = suffixe?.range?.last ?: m.range.last
        val precision = PRECISION.matchAt(plat, fin + 1)
        val finale = if (mot == null) selonMoment(corrigee, precision?.groupValues?.get(1)) else corrigee
        return finale to (m.range.first..(precision?.range?.last ?: fin))
    }

    private fun heureDeMidi(mot: String): LocalTime = LocalTime.of(if (mot == "midi") MIDI else 0, 0)

    /** « trois heures » seul veut dire 15 h (1 à 6 h) ; « du matin » le garde, « du soir » ajoute 12 h. */
    private fun selonMoment(
        heure: LocalTime,
        precision: String?,
    ): LocalTime =
        when {
            precision == "du matin" || precision == "de la nuit" -> heure
            precision != null && heure.hour < MIDI -> heure.plusHours(MIDI.toLong())
            precision == null && heure.hour in 1..DERNIERE_HEURE_DU_SOIR -> heure.plusHours(MIDI.toLong())
            else -> heure
        }

    /** « et demie » +30 min, « et quart » +15, « moins le quart » ou « moins dix » : retire des minutes. */
    private fun corriger(
        base: LocalTime,
        mots: String,
        moins: String,
    ): LocalTime =
        when {
            mots.startsWith("et demi") -> base.withMinute(DEMI)
            mots == "et quart" -> base.withMinute(QUART)
            mots == "moins le quart" -> base.minusMinutes(QUART.toLong())
            else -> base.minusMinutes(moins.toLong())
        }
}
