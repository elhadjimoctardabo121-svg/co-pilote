package app.brasdroit.domain.voix

import java.time.LocalDate
import java.time.Month
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/**
 * Une date dite qui ne se calcule qu'avec le jour d'aujourd'hui : « le 12 janvier », « le 25 », « dans 3 jours »,
 * « fin du mois ». L'analyse ne connaît pas l'horloge ; c'est [resoudre] qui fixe la date.
 */
data class DateDite(
    val jour: Int? = null,
    val mois: Int? = null,
    val annee: Int? = null,
    val dansJours: Int? = null,
    val finDeMois: Boolean = false,
) {
    /** La date visée, jamais avant [aujourdhui] quand l'année n'est pas dite ; `null` si elle n'existe pas. */
    fun resoudre(aujourdhui: LocalDate): LocalDate? =
        when {
            dansJours != null -> aujourdhui.plusDays(dansJours.toLong())
            finDeMois -> aujourdhui.with(TemporalAdjusters.lastDayOfMonth())
            jour != null && mois != null -> jourEtMois(aujourdhui, jour, mois)
            jour != null -> prochainJourDuMois(aujourdhui, jour)
            else -> null
        }

    /** La façon de dire cette date à voix haute : « le 12 janvier », « dans 3 jours », « fin du mois ». */
    fun dit(): String =
        when {
            dansJours != null -> if (dansJours == 1) "demain" else "dans $dansJours jours"
            finDeMois -> "fin du mois"
            jour != null && mois != null ->
                "le $jour ${Month.of(mois).getDisplayName(TextStyle.FULL, Locale.FRENCH)}" +
                    (annee?.let { " $it" } ?: "")
            jour != null -> "le $jour"
            else -> ""
        }

    private fun jourEtMois(
        aujourdhui: LocalDate,
        jour: Int,
        mois: Int,
    ): LocalDate? {
        val annee = annee ?: aujourdhui.year
        val date = valide(annee, mois, jour) ?: return null
        return if (this.annee == null && date.isBefore(aujourdhui)) valide(annee + 1, mois, jour) else date
    }

    private fun prochainJourDuMois(
        aujourdhui: LocalDate,
        jour: Int,
    ): LocalDate? =
        (0L..MOIS_A_ESSAYER)
            .asSequence()
            .map { aujourdhui.withDayOfMonth(1).plusMonths(it) }
            .mapNotNull { valide(it.year, it.monthValue, jour) }
            .firstOrNull { !it.isBefore(aujourdhui) }

    private fun valide(
        annee: Int,
        mois: Int,
        jour: Int,
    ): LocalDate? = runCatching { LocalDate.of(annee, mois, jour) }.getOrNull()

    private companion object {
        const val MOIS_A_ESSAYER = 12L
    }
}

/** Une date repérée dans une phrase et sa place dans le texte aplati. */
internal data class DateTrouvee(
    val date: DateDite,
    val plage: IntRange,
)

/** Un délai dit en minutes (« dans 2 heures ») et sa place dans le texte aplati. */
internal data class DelaiTrouve(
    val minutes: Int,
    val plage: IntRange,
)

/** Repère les dates dites (« avant le 30 décembre », « dans 3 jours »…) dans un texte aplati. */
internal object DatesDites {
    private const val MINUTES_PAR_HEURE = 60
    private const val DEMI_HEURE = 30
    private const val QUART_D_HEURE = 15
    private const val JOURS_PAR_SEMAINE = 7
    private const val JOURS_PAR_MOIS = 30
    private const val MAX_JOUR = 31
    private const val MOIS =
        "janvier|fevrier|mars|avril|mai|juin|juillet|aout|septembre|octobre|novembre|decembre"
    private const val AVANT = """(?:(?:avant|pour|d ici|au plus tard)\s+)?"""
    private const val NOMBRE = """(\d+|un|une)"""
    private val NOMS_DE_MOIS = MOIS.split('|')
    private val JOUR_ET_MOIS = Regex("""\b$AVANT(?:le\s+)?(\d{1,2})(?:\s*er)?\s+($MOIS)(?:\s+(20\d{2}))?\b""")
    private val JOUR_SEUL =
        Regex(
            """\b$AVANT(?:le)\s+(\d{1,2})\b(?!\s*(?:h\b|heures?\b|min\b|minutes?\b|f\b|fcfa|euros?|%|ans\b|""" +
                """personnes|jours|pages|\d))""",
        )
    private val DANS_JOURS = Regex("""\bdans\s+$NOMBRE\s+(jours?|semaines?|mois)\b""")
    private val DANS_DUREE =
        Regex("""\bdans\s+(?:$NOMBRE\s+(heures?|minutes?|min)|une? (demi heure|quart d heure))\b""")
    private val FIN_DE_MOIS = Regex("""\b$AVANT(?:a la |a |de |ce )?fin (?:du|de ce|de) mois\b""")
    private val SEMAINE_PROCHAINE = Regex("""\b(?:pour |dans )?(?:la )?semaine prochaine\b""")

    /** La première date « calendaire » dite à partir de [depuis] (pas les jours de semaine, traités à part). */
    fun trouver(
        plat: String,
        depuis: Int,
    ): DateTrouvee? =
        jourEtMois(plat, depuis) ?: dansJours(plat, depuis) ?: finDeMois(plat, depuis) ?: jourSeul(plat, depuis)
            ?: semaineProchaine(plat, depuis)

    /** « dans 2 heures », « dans une demi-heure » : un délai en minutes. */
    fun delai(
        plat: String,
        depuis: Int,
    ): DelaiTrouve? {
        val m = DANS_DUREE.find(plat, depuis) ?: return null
        val g = m.groupValues
        val minutes =
            when {
                g[3] == "demi heure" -> DEMI_HEURE
                g[3] == "quart d heure" -> QUART_D_HEURE
                else -> nombre(g[1]) * if (g[2].startsWith("h")) MINUTES_PAR_HEURE else 1
            }
        return DelaiTrouve(minutes, m.range)
    }

    private fun nombre(mot: String): Int = mot.toIntOrNull() ?: 1

    private fun jourEtMois(
        plat: String,
        depuis: Int,
    ): DateTrouvee? {
        val m = JOUR_ET_MOIS.find(plat, depuis) ?: return null
        val jour = m.groupValues[1].toInt()
        if (jour !in 1..MAX_JOUR) return null
        val mois = NOMS_DE_MOIS.indexOf(m.groupValues[2]) + 1
        return DateTrouvee(DateDite(jour, mois, m.groupValues[3].toIntOrNull()), m.range)
    }

    private fun jourSeul(
        plat: String,
        depuis: Int,
    ): DateTrouvee? {
        val m = JOUR_SEUL.find(plat, depuis) ?: return null
        val jour = m.groupValues[1].toInt()
        return if (jour in 1..MAX_JOUR) DateTrouvee(DateDite(jour), m.range) else null
    }

    private fun dansJours(
        plat: String,
        depuis: Int,
    ): DateTrouvee? {
        val m = DANS_JOURS.find(plat, depuis) ?: return null
        val n = nombre(m.groupValues[1])
        val jours =
            when {
                m.groupValues[2].startsWith("semaine") -> n * JOURS_PAR_SEMAINE
                m.groupValues[2] == "mois" -> n * JOURS_PAR_MOIS
                else -> n
            }
        return DateTrouvee(DateDite(dansJours = jours), m.range)
    }

    private fun finDeMois(
        plat: String,
        depuis: Int,
    ): DateTrouvee? = FIN_DE_MOIS.find(plat, depuis)?.let { DateTrouvee(DateDite(finDeMois = true), it.range) }

    private fun semaineProchaine(
        plat: String,
        depuis: Int,
    ): DateTrouvee? =
        SEMAINE_PROCHAINE.find(plat, depuis)?.let { DateTrouvee(DateDite(dansJours = JOURS_PAR_SEMAINE), it.range) }
}
