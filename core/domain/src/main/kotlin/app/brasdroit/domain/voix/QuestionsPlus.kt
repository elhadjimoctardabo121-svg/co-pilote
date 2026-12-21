package app.brasdroit.domain.voix

import app.brasdroit.domain.planning.JoursFeries
import java.time.LocalDate

/** Moment de la journée qui restreint une recherche de créneau. */
enum class PartieJour { MATIN, APRES_MIDI, SOIR }

/** « Qu'est-ce que j'ai cette semaine / le 22 décembre ». [date] prime sur [periode]. */
data class AgendaPeriode(
    val periode: Periode,
    val date: DateDite? = null,
) : Commande.QuestionPlus

/** « Trouve-moi un créneau d'une heure cette semaine », « quand suis-je libre demain après-midi ». */
data class CreneauLibre(
    val dureeMinutes: Int,
    val periode: Periode,
    val jour: EcheanceDite = EcheanceDite.AUCUNE,
    val partie: PartieJour? = null,
) : Commande.QuestionPlus

/** « À quelle heure je commence demain » ([premier]) ou « à quelle heure je finis ». */
data class PremierDernier(
    val premier: Boolean,
    val jour: EcheanceDite,
    val date: DateDite? = null,
) : Commande.QuestionPlus

/** « Quand est ma prochaine réunion RH », « c'est quand le conseil de classe ». */
data class Chercher(
    val mots: String,
) : Commande.QuestionPlus

/** « Ma semaine est-elle chargée », « quel est mon jour le plus chargé ». */
data class Charge(
    val periode: Periode,
) : Commande.QuestionPlus

/** « Combien d'heures de cours cette semaine ». */
data class HeuresDe(
    val nom: String,
    val periode: Periode,
) : Commande.QuestionPlus

/** Les tâches urgentes, celles d'un jour ou d'une période, ou d'une catégorie ([categorie] : mots dits). */
data class TachesChoisies(
    val urgentes: Boolean = false,
    val jour: EcheanceDite = EcheanceDite.AUCUNE,
    val periode: Periode? = null,
    val categorie: String? = null,
) : Commande.QuestionPlus

/** « Quel jour sommes-nous » ([date] `null`), « quel jour tombe le 1er janvier », « quelle date dans 10 jours ». */
data class QuelleDate(
    val date: DateDite? = null,
) : Commande.QuestionPlus

/**
 * Familles de questions comprises sans modèle de langage. Chaque règle ne s'applique qu'à une phrase qui commence
 * comme une question : elle ne peut pas voler un ordre (« ajoute… », « annule… »).
 */
internal object QuestionsPlus {
    private val DATE_DU_JOUR =
        Regex("""^(?:quel jour (?:sommes nous|on est|est on|nous sommes)|on est quel jour|quelle (?:est la )?date)""")
    private val QUEL_JOUR = Regex("""^(?:quel jour|quelle date|c est quel jour|ca tombe quel jour)\b""")
    private val COMBIEN_JOURS = Regex("""^dans combien de jours\b""")
    private val URGENT =
        Regex(
            """^(?:qu est ce qui est urgent|quoi d urgent|qu ai je d urgent|mes urgences|mes taches urgentes|""" +
                """quelles sont (?:mes|les) urgences|les taches urgentes)\b""",
        )
    private val MES_TACHES =
        Regex("""^(?:mes taches|quelles sont mes taches|liste de mes taches)\s+(?:de |d |du |pour |a faire )?(.+)$""")
    private val COMMENCE =
        Regex(
            """^(?:a quelle heure (?:je commence|est ce que je commence|commence ma journee|debute ma journee)|""" +
                """mon premier (?:rendez vous|rdv|cours|evenement))\b""",
        )
    private val FINIT =
        Regex(
            """^(?:a quelle heure (?:je finis|je termine|est ce que je finis|finit ma journee|""" +
                """se termine ma journee)|""" +
                """mon dernier (?:rendez vous|rdv|cours|evenement))\b""",
        )
    private val CRENEAU =
        Regex(
            """^(?:trouve moi|trouve|cherche moi|cherche|propose moi|propose|ai je|y a t il|il me faut)\s+""" +
                """(?:un |une )?(?:creneau|moment libre|plage libre)|""" +
                """^quand (?:suis je|serai je|est ce que je suis) libre|""" +
                """^quand (?:puis je|pourrais je) (?:placer|caser|mettre|faire)""",
        )
    private val CHARGE =
        Regex(
            """\b(?:est elle chargee|suis je charge|suis je debord|jour le plus charge|charge de travail|""" +
                """est ce que ma semaine est chargee|ma semaine est chargee)\b""",
        )
    private val HEURES =
        Regex(
            """^combien d heures (?:de |d )(.+?)""" +
                """(?: cette semaine| la semaine prochaine| ce mois| aujourd hui| demain)?$""",
        )
    private val AGENDA =
        Regex(
            """^(?:qu est ce que j ai|qu est ce qu il y a|j ai quoi|mon agenda|mon programme|mon planning|""" +
                """que dois je faire|qu ai je)\b""",
        )
    private val QUAND =
        Regex(
            """^(?:c est quand|quand (?:est|a lieu|aura lieu|ai je|j ai|sera|tombe))\s+""" +
                """(?:ma |mon |mes |le |la |les |l )?(?:prochaine? )?(.+)$""",
        )
    private val DUREE = Regex("""\b(?:d |de )(une|un|\d+)\s*(heures?|h|minutes?|min)\b|\b(demi heure)\b""")
    private val VIDES_TACHES = setOf("faire", "en cours", "en attente")
    private const val MINUTES_PAR_HEURE = 60
    private const val DEMI_HEURE = 30

    fun lire(texte: String): Commande? =
        dates(texte) ?: taches(texte) ?: journee(texte) ?: agenda(texte) ?: chercher(texte)

    private fun dates(texte: String): Commande? =
        when {
            DATE_DU_JOUR.containsMatchIn(texte) && DatesDites.trouver(texte, 0) == null -> QuelleDate()
            QUEL_JOUR.containsMatchIn(texte) || COMBIEN_JOURS.containsMatchIn(texte) ->
                DatesDites.trouver(texte.replace(Regex("""\b1er\b"""), "1"), 0)?.let { QuelleDate(it.date) }
                    ?: feteDite(texte)?.let { Commande.Fete(it) }
            else -> null
        }

    private fun taches(texte: String): Commande? {
        if (URGENT.containsMatchIn(texte)) return TachesChoisies(urgentes = true)
        val reste =
            MES_TACHES
                .find(texte)
                ?.groupValues
                ?.get(1)
                ?.trim() ?: return null
        val jour = Details.jourDit(reste)
        return when {
            jour != null -> TachesChoisies(jour = jour)
            reste.contains("semaine") || reste.contains("mois") -> TachesChoisies(periode = Periode.lire(reste))
            reste.contains("retard") || reste in VIDES_TACHES -> null
            else -> TachesChoisies(categorie = reste.removePrefix("categorie ").removePrefix("la ").trim())
        }
    }

    private fun journee(texte: String): Commande? {
        val jour = Details.jourDit(texte) ?: EcheanceDite.AUJOURDHUI
        val date = DatesDites.trouver(texte, 0)?.date
        return when {
            COMMENCE.containsMatchIn(texte) -> PremierDernier(true, jour, date)
            FINIT.containsMatchIn(texte) -> PremierDernier(false, jour, date)
            CRENEAU.containsMatchIn(texte) ->
                CreneauLibre(
                    duree(texte),
                    Periode.lire(texte),
                    Details.jourDit(texte) ?: EcheanceDite.AUCUNE,
                    partie(texte),
                )
            CHARGE.containsMatchIn(
                texte,
            ) -> Charge(if (texte.contains("journee")) Periode.AUJOURDHUI else Periode.lire(texte))
            else -> HEURES.find(texte)?.let { HeuresDe(it.groupValues[1].trim(), Periode.lire(texte)) }
        }
    }

    /** « Qu'est-ce que j'ai cette semaine / le 22 » ; le jour seul (« demain ») reste aux règles déjà en place. */
    private fun agenda(texte: String): Commande? {
        if (!AGENDA.containsMatchIn(texte)) return null
        val date = DatesDites.trouver(texte, 0)?.date
        return when {
            date != null && date.dansJours == null -> AgendaPeriode(Periode.AUJOURDHUI, date)
            texte.contains("semaine") || texte.contains("mois") -> AgendaPeriode(Periode.lire(texte))
            else -> null
        }
    }

    /** « Quand est ma réunion RH » ; une fête ou un « prochain rendez-vous » sans nom restent aux autres règles. */
    private fun chercher(texte: String): Commande? {
        if (feteDite(texte) != null) return null
        val mots =
            QUAND
                .find(texte)
                ?.groupValues
                ?.get(1)
                ?.trim() ?: return null
        val utiles = mots.split(' ').filter { it !in setOf("rendez", "vous", "rdv", "evenement") }
        return if (utiles.isEmpty() || mots.startsWith("je ") || mots.startsWith("suis ")) null else Chercher(mots)
    }

    private fun feteDite(texte: String): String? =
        JoursFeries
            .pour(LocalDate.now().year)
            .firstOrNull { f -> f.motsCles.any { Regex("""\b$it\b""").containsMatchIn(texte) } }
            ?.motsCles
            ?.first()

    private fun duree(texte: String): Int {
        val m = DUREE.find(texte) ?: return MINUTES_PAR_HEURE
        if (m.groupValues[3].isNotEmpty()) return DEMI_HEURE
        val n = m.groupValues[1].toIntOrNull() ?: 1
        return if (m.groupValues[2].startsWith("h")) n * MINUTES_PAR_HEURE else n
    }

    private fun partie(texte: String): PartieJour? =
        when {
            texte.contains("apres midi") -> PartieJour.APRES_MIDI
            texte.contains("matin") -> PartieJour.MATIN
            texte.contains("soir") -> PartieJour.SOIR
            else -> null
        }
}
