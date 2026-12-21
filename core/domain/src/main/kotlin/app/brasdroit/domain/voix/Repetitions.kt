package app.brasdroit.domain.voix

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

enum class Frequence { JOUR, SEMAINE, MOIS }

private const val HORIZON_JOURS = 800

/** « Tous les mardis », « chaque jour jusqu'au 30 juin » : un événement qui se répète. */
data class Repetition(
    val frequence: Frequence,
    /** Pour [Frequence.SEMAINE] : les jours ; vide veut dire le jour du premier événement. */
    val jours: Set<DayOfWeek> = emptySet(),
    val jusqua: DateDite? = null,
) {
    /**
     * Les dates de la série à partir de [premiere] (comprise), au plus [maximum], et jusqu'à [fin] si elle est
     * connue. Sert quand l'agenda du téléphone ne peut pas garder la série lui-même.
     */
    fun dates(
        premiere: LocalDate,
        fin: LocalDate?,
        maximum: Int,
    ): List<LocalDate> {
        val voulus = jours.ifEmpty { setOf(premiere.dayOfWeek) }
        return generateSequence(premiere) { it.plusDays(1) }
            .takeWhile { fin == null || !it.isAfter(fin) }
            .take(HORIZON_JOURS)
            .filter {
                when (frequence) {
                    Frequence.JOUR -> true
                    Frequence.SEMAINE -> it.dayOfWeek in voulus
                    Frequence.MOIS -> it.dayOfMonth == premiere.dayOfMonth
                }
            }.take(maximum)
            .toList()
    }

    /** « tous les mardis jusqu'au 30 juin », « chaque jour », « chaque mois ». */
    fun dit(): String {
        val base =
            when (frequence) {
                Frequence.JOUR -> "chaque jour"
                Frequence.MOIS -> "chaque mois"
                Frequence.SEMAINE ->
                    if (jours.isEmpty()) {
                        "chaque semaine"
                    } else {
                        "tous les " +
                            jours.sorted().joinToString(
                                " et ",
                            ) { it.getDisplayName(TextStyle.FULL, Locale.FRENCH) + "s" }
                    }
            }
        return base +
            (jusqua?.let { " jusqu'${if (it.jour != null) "au" else "à"} ${it.dit().removePrefix("le ")}" }.orEmpty())
    }
}

/** Repère dans un texte aplati une répétition (et sa fin) et la retire du titre. */
internal object Repetitions {
    private const val JOURS = "lundi|mardi|mercredi|jeudi|vendredi|samedi|dimanche"
    private val SEMAINE =
        Regex("""\b(?:tous les|chaque)\s+((?:$JOURS)s?(?:(?:\s+et)?\s+(?:$JOURS)s?)*)\b""")
    private val QUOTIDIEN = Regex("""\b(?:tous les jours|chaque jour|quotidien(?:ne|nement)?)\b""")
    private val HEBDOMADAIRE =
        Regex("""\b(?:toutes les semaines|chaque semaine|hebdomadaire(?:ment)?|une fois par semaine)\b""")
    private val MENSUEL = Regex("""\b(?:tous les mois|chaque mois|mensuel(?:le|lement)?)\b""")
    private val JUSQUA = Regex("""\bjusqu\s+(?:a|au)\s+""")
    private val NOM_DE_JOUR = Regex(JOURS)
    private val ORDRE = JOURS.split('|')

    fun lire(
        plat: String,
        depuis: Int,
        effacer: (IntRange) -> Unit,
    ): Repetition? {
        val (m, base) = repere(plat, depuis) ?: return null
        effacer(m.range)
        val fin = JUSQUA.find(plat, depuis)?.let { j -> finDite(plat, j, effacer) }
        return base.copy(jusqua = fin)
    }

    private fun repere(
        plat: String,
        depuis: Int,
    ): Pair<MatchResult, Repetition>? {
        SEMAINE.find(plat, depuis)?.let { m ->
            val jours =
                NOM_DE_JOUR
                    .findAll(m.groupValues[1])
                    .map { DayOfWeek.of(ORDRE.indexOf(it.value) + 1) }
                    .toSet()
            return m to Repetition(Frequence.SEMAINE, jours)
        }
        QUOTIDIEN.find(plat, depuis)?.let { return it to Repetition(Frequence.JOUR) }
        HEBDOMADAIRE.find(plat, depuis)?.let { return it to Repetition(Frequence.SEMAINE) }
        return MENSUEL.find(plat, depuis)?.let { it to Repetition(Frequence.MOIS) }
    }

    /** « jusqu'au 30 juin » : la date qui suit, effacée avec ses mots d'annonce. */
    private fun finDite(
        plat: String,
        annonce: MatchResult,
        effacer: (IntRange) -> Unit,
    ): DateDite? {
        val trouvee = DatesDites.trouver(plat, annonce.range.last + 1) ?: return null
        if (trouvee.plage.first > annonce.range.last + 1) return null
        effacer(annonce.range)
        effacer(trouvee.plage)
        return trouvee.date
    }
}
