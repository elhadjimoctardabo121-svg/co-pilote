package app.brasdroit.domain.voix

import app.brasdroit.domain.planning.Phrases
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Toute question que les règles précises ne reconnaissent pas (« dans quelle salle ai-je cours à 10 h ? »,
 * « quand est la prochaine vidange ? ») : on en garde les mots qui portent le sens et on les cherche dans
 * l'agenda, les tâches et les notes. Si rien n'est noté, on le dit et on propose de l'enregistrer.
 */
data class QuestionOuverte(
    val mots: List<String>,
    val periode: Periode?,
) : Commande.QuestionPlus

/** Ce qu'on a trouvé, d'où qu'il vienne. */
data class Trouvaille(
    val genre: String,
    val texte: String,
    val jour: LocalDate?,
    val heure: Instant? = null,
)

object QuestionsOuvertes {
    private const val MAX_DITES = 4
    private const val LONGUEUR_RACINE = 6
    private const val LONGUEUR_PLURIEL = 3
    private const val PLURIEL_AUX = 3
    private const val LONGUEUR_MIN = 3

    private val INTERROGATIFS =
        Regex(
            """^(?:quel|quels|quelle|quelles|quand|ou|comment|combien|pourquoi|qui|que|quoi|qu|est ce|ai je|""" +
                """y a t il|dois je|suis je|puis je|faut il|a t on|lesquel|lesquels|lesquelles|""" +
                """mes|ma|mon|reste t il|avons nous|sommes nous|devons nous)\b""",
        )

    private val PERIODES =
        listOf(
            Regex(
                """\baujourd hui\b|\bce (?:matin|soir|midi)\b|\bcet apres midi\b|\bce jour\b""",
            ) to Periode.AUJOURDHUI,
            Regex("""\bdemain\b""") to Periode.DEMAIN,
            Regex("""(?<!avant )\bhier\b""") to Periode.HIER,
            Regex("""\bsemaine (?:derniere|passee)\b""") to Periode.SEMAINE_DERNIERE,
            Regex("""\bmois prochain\b""") to Periode.MOIS_PROCHAIN,
            Regex("""\bsemaine prochaine\b""") to Periode.SEMAINE_PROCHAINE,
            Regex("""\bcette semaine\b""") to Periode.SEMAINE,
            Regex("""\bce mois\b""") to Periode.MOIS,
        )

    /** Mots-outils et mots de question : ils ne disent pas de quoi on parle. */
    private val VIDES =
        (
            "quel quels quelle quelles quand ou comment combien pourquoi qui que quoi qu est ce ces cet cette " +
                "ai as a avons avez ont je j tu il elle ils elles on nous vous y t me m moi mes mon ma ta ton tes " +
                "se s sa son ses leur leurs nos notre vos votre le la les l un une des de du d en au aux et ou " +
                "pour par sur sous avec dans chez entre vers sans ne n pas plus moins tres bien tout tous toute " +
                "toutes deja encore aussi si dont lequel laquelle lesquels lesquelles cela ca ci " +
                "dois doit devons devez doivent devrais faut faire fais fait faites font suis es sont sommes etes " +
                "etre ete etait sera seront serai peux peut pouvons puis vais va vont avoir eu " +
                "aujourd hui demain hier semaine mois annee jour jours matin soir midi apres avant prochain " +
                "prochaine prochains prochaines dernier derniere derniers dernieres h heure heures min minutes " +
                "reste restent rest prevu prevue prevus prevues ensuite chaque autre autres actuellement " +
                "mettre noter note notes noter rappeler rappel rappels quelqu chose choses liste"
        ).split(' ').toSet()

    /**
     * Verbes et mots passe-partout (« respecter », « prévoir », « disponibles »…) : gardés, car ils aident quand
     * rien d'autre ne correspond, mais ils pèsent moitié moins que les mots qui disent le sujet (« patients »,
     * « factures », « vidange »). Liste tirée des 2 100 questions de la banque.
     */
    private val SECONDAIRES =
        (
            "respecter venir prevoir preparer arrivent arrive suivre payer renouveler rediger verifier surveiller " +
                "consulter donner contacter attendent attend prendre utiliser remettre programmer programme " +
                "programmees programmes manquent manque regler rencontrer commander vendre besoin lieu moments " +
                "moment personnelles personnel personnels disponibles disponible nouveaux nouvelle nouvelles " +
                "nouveau signales signale fixes fixe recus recu etat cas temps priorite urgence attente envoyer " +
                "recevoir appeler organiser planifier gerer traiter faut necessaire necessaires important " +
                "importants importante importantes principal principaux principales prochainement bientot"
        ).split(' ').toSet()

    private const val POIDS_SUJET = 2

    /** Sigles de deux lettres qui disent le sujet (« TD », « TP », « CV », « RH »…) : gardés malgré leur taille. */
    private val SIGLES = setOf("td", "tp", "cv", "rh", "ag", "ca", "pv", "bl", "ia", "tv")

    /** Lit une question ; `null` si la phrase n'en est pas une. */
    fun lire(
        texte: String,
        dit: String,
    ): QuestionOuverte? {
        val question = dit.trim().endsWith("?") || INTERROGATIFS.containsMatchIn(texte)
        if (!question) return null
        return QuestionOuverte(motsCles(texte), periode(texte))
    }

    fun periode(texte: String): Periode? = PERIODES.firstOrNull { (r, _) -> r.containsMatchIn(texte) }?.second

    fun motsCles(texte: String): List<String> =
        texte
            .split(' ')
            .filter { (it.length >= LONGUEUR_MIN || it in SIGLES) && it !in VIDES && it.any(Char::isLetter) }
            .distinct()

    /**
     * Racine grossière : sans le pluriel, six lettres au plus (« reunions » et « reunion », « dons » et « don »,
     * « canaux » et « canal » se rejoignent).
     */
    fun racine(mot: String): String {
        val sing =
            when {
                mot == "travaux" -> "travail"
                mot.length > LONGUEUR_PLURIEL && mot.endsWith("aux") -> mot.dropLast(PLURIEL_AUX) + "al"
                mot.length > LONGUEUR_PLURIEL && (mot.endsWith('s') || mot.endsWith('x')) -> mot.dropLast(1)
                else -> mot
            }
        return sing.take(LONGUEUR_RACINE)
    }

    /** Mots de la question retrouvés dans le texte : 2 points pour un mot du sujet, 1 pour un mot passe-partout. */
    fun score(
        mots: List<String>,
        texte: String,
    ): Int {
        val racines =
            AnalyseurCommande
                .normaliser(texte)
                .split(' ')
                .map(::racine)
                .toSet()
        return mots.filter { racine(it) in racines }.sumOf { if (it in SECONDAIRES) 1 else POIDS_SUJET }
    }

    /** Les mots qui disent le sujet de la question (ni outils, ni passe-partout). */
    fun motsSujet(mots: List<String>): List<String> = mots.filter { it !in SECONDAIRES }

    /** Les trouvailles qui partagent le plus de mots avec la question, dans l'ordre du temps. */
    fun meilleures(
        mots: List<String>,
        candidats: List<Trouvaille>,
    ): List<Trouvaille> {
        // « Qui dois-je rencontrer cette semaine ? » ne dit pas de sujet : tout ce qui est prévu sur la période répond.
        if (motsSujet(mots).isEmpty() && candidats.none { score(mots, it.texte) > 0 }) {
            return candidats.sortedBy { it.jour ?: LocalDate.MAX }
        }
        val notes = candidats.map { it to score(mots, it.texte) }.filter { it.second > 0 }
        val haut = notes.maxOfOrNull { it.second } ?: return emptyList()
        return notes.filter { it.second == haut }.map { it.first }.sortedBy { it.jour ?: LocalDate.MAX }
    }

    fun repondre(
        q: QuestionOuverte,
        trouves: List<Trouvaille>,
        zone: ZoneId,
    ): String {
        val sujet = q.mots.joinToString(", ")
        val quand = q.periode?.let { " ${it.libelle}" }.orEmpty()
        if (trouves.isEmpty()) {
            return "Je n'ai rien noté sur « $sujet »$quand, ni dans l'agenda, ni dans les tâches, ni dans les notes. " +
                "Pour que je puisse vous répondre, enregistrez-le : dites par exemple « note $sujet … » " +
                "ou ajoutez un rendez-vous."
        }
        val dites = trouves.take(MAX_DITES).joinToString(" ; ") { dire(it, zone) }
        val reste = (trouves.size - MAX_DITES).takeIf { it > 0 }?.let { " Et $it autre(s)." }.orEmpty()
        return "Sur « $sujet »$quand : $dites.$reste"
    }

    private fun dire(
        t: Trouvaille,
        zone: ZoneId,
    ): String {
        val jour = t.jour?.let { " ${ReponsesAgenda.jourDit(it)}" }.orEmpty()
        val heure = t.heure?.let { " à ${Phrases.heure(it, zone)}" }.orEmpty()
        return "${t.genre} « ${t.texte} »$jour$heure"
    }
}
