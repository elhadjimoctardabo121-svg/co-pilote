package app.brasdroit.domain.courriel

import java.text.Normalizer
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/**
 * Repère, par règles, les e-mails qui demandent une action. Aucune IA, aucun lien suivi, aucune commande exécutée :
 * le texte d'un e-mail ne peut produire qu'une [Proposition], que l'utilisateur confirme ou ignore.
 * Une date n'est donnée que si elle est écrite sans ambiguïté ; sinon la proposition n'en a pas.
 */
object AnalyseCourriel {
    const val OBJET_MAX = 90
    private const val EXTRAIT_MAX = 400
    private const val IMPORTANCE_ACTION = 3
    private const val IMPORTANCE_URGENT = 4
    private const val HEURE_ECHEANCE = 17
    private const val JOURS_SEMAINE = 7L
    private const val MOIS_PAR_AN = 12

    private val ACTIONS =
        listOf(
            "merci de",
            "veuillez",
            "pouvez-vous",
            "pourriez-vous",
            "a rendre",
            "a transmettre",
            "a confirmer",
            "a retourner",
            "a signer",
            "convocation",
            "dernier delai",
            "date limite",
            "echeance",
            "rappel :",
            "avant le",
            "au plus tard",
        )
    private val URGENT = listOf("urgent", "dernier delai", "au plus tard", "immediatement", "sans faute")
    private val PREFIXES = Regex("^((re|fwd?|tr|rv)\\s*:\\s*)+", RegexOption.IGNORE_CASE)
    private val CONTROLES = Regex("[\\p{Cc}\\p{Cf}]")
    private val ESPACES = Regex("\\s+")
    private val NUMERIQUE =
        Regex("""\b(?:avant|pour|d'ici|jusqu'au|au plus tard)\s+(?:le\s+)?(\d{1,2})[/.-](\d{1,2})(?:[/.-](\d{2,4}))?""")
    private val LITTERAL =
        Regex("""\b(?:avant|pour|d'ici|jusqu'au|au plus tard)\s+(?:le\s+)?(\d{1,2})(?:er)?\s+([a-z]+)""")
    private val SEMAINE = Regex("""\b(?:avant|pour|d'ici|jusqu'a)\s+(?:ce\s+)?([a-z]+)\b""")

    private val MOIS =
        listOf(
            "janvier",
            "fevrier",
            "mars",
            "avril",
            "mai",
            "juin",
            "juillet",
            "aout",
            "septembre",
            "octobre",
            "novembre",
            "decembre",
        )

    private val ACCENTS = Regex("\\p{M}+")

    /** Minuscules, sans accents, apostrophes droites, blancs écrasés ; la ponctuation des dates (« 05/01 ») reste. */
    private fun simplifier(texte: String): String =
        Normalizer
            .normalize(texte.replace('’', '\''), Normalizer.Form.NFD)
            .replace(ACCENTS, "")
            .lowercase()
            .replace(ESPACES, " ")
            .trim()

    /** Retire les caractères de contrôle, écrase les blancs et coupe : le texte reçu ne sert qu'à être affiché. */
    fun assainir(
        texte: String,
        max: Int,
    ): String {
        val propre = texte.replace(CONTROLES, " ").replace(ESPACES, " ").trim()
        return if (propre.length <= max) propre else propre.take(max - 1).trimEnd() + "…"
    }

    fun analyser(
        courriels: List<Courriel>,
        maintenant: Instant,
        zone: ZoneId,
    ): List<Proposition> = courriels.mapNotNull { proposer(it, maintenant, zone) }.sortedByDescending { it.importance }

    private fun proposer(
        c: Courriel,
        maintenant: Instant,
        zone: ZoneId,
    ): Proposition? {
        val objet = assainir(c.objet.replace(PREFIXES, ""), OBJET_MAX)
        val texte = simplifier("$objet. ${assainir(c.extrait, EXTRAIT_MAX)}")
        val indice = ACTIONS.firstOrNull { texte.contains(simplifier(it)) }
        if (objet.isBlank() || indice == null) return null
        val urgent = URGENT.any { texte.contains(it) }
        return Proposition(
            courrielId = c.id,
            titre = "E-mail : $objet",
            echeance = echeance(texte, maintenant, zone),
            importance = if (urgent) IMPORTANCE_URGENT else IMPORTANCE_ACTION,
            motif = "Contient « $indice »" + if (urgent) " et un mot d'urgence" else "",
            expediteur = assainir(c.expediteur, OBJET_MAX),
        )
    }

    private fun echeance(
        texte: String,
        maintenant: Instant,
        zone: ZoneId,
    ): Instant? {
        val aujourdhui = maintenant.atZone(zone).toLocalDate()
        val jour =
            when {
                Regex("""\b(?:avant|pour) demain\b""").containsMatchIn(texte) -> aujourdhui.plusDays(1)
                Regex("""\b(?:avant|pour) (?:ce soir|aujourd'hui)\b""").containsMatchIn(texte) -> aujourdhui
                else -> numerique(texte, aujourdhui) ?: litteral(texte, aujourdhui) ?: semaine(texte, aujourdhui)
            }
        return jour?.atTime(LocalTime.of(HEURE_ECHEANCE, 0))?.atZone(zone)?.toInstant()
    }

    private fun numerique(
        texte: String,
        aujourdhui: LocalDate,
    ): LocalDate? {
        val m = NUMERIQUE.find(texte)?.groupValues ?: return null
        return date(m[1].toInt(), m[2].toInt(), m[3].toIntOrNull(), aujourdhui)
    }

    private fun litteral(
        texte: String,
        aujourdhui: LocalDate,
    ): LocalDate? {
        val m = LITTERAL.find(texte)?.groupValues ?: return null
        val mois = MOIS.indexOf(m[2]) + 1
        return if (mois == 0) null else date(m[1].toInt(), mois, null, aujourdhui)
    }

    private fun semaine(
        texte: String,
        aujourdhui: LocalDate,
    ): LocalDate? {
        val nom = SEMAINE.find(texte)?.groupValues?.get(1) ?: return null
        val cible = DayOfWeek.entries.firstOrNull { nomDuJour(it) == nom } ?: return null
        val ecart = (cible.value - aujourdhui.dayOfWeek.value + JOURS_SEMAINE) % JOURS_SEMAINE
        return aujourdhui.plusDays(if (ecart == 0L) JOURS_SEMAINE else ecart)
    }

    private fun nomDuJour(jour: DayOfWeek): String = simplifier(jour.getDisplayName(TextStyle.FULL, Locale.FRENCH))

    /** Sans année, on prend la prochaine occurrence ; une date impossible (31/02) ou déjà passée donne `null`. */
    private fun date(
        jour: Int,
        mois: Int,
        annee: Int?,
        aujourdhui: LocalDate,
    ): LocalDate? {
        if (mois !in 1..MOIS_PAR_AN) return null
        val an = annee?.let { if (it < 100) 2000 + it else it } ?: aujourdhui.year
        val candidate = runCatching { LocalDate.of(an, mois, jour) }.getOrNull() ?: return null
        return when {
            !candidate.isBefore(aujourdhui) -> candidate
            annee == null -> runCatching { LocalDate.of(an + 1, mois, jour) }.getOrNull()
            else -> null
        }
    }
}
