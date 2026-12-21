package app.brasdroit.domain.voix

/** Repère un lieu dit (« salle B », « salle du conseil », « chez le notaire ») : trois mots au plus. */
internal object Lieux {
    private val ESPACES = Regex("""\s+""")
    private val MOT = Regex("""[a-z0-9]+""")
    private val LIEU =
        Regex(
            """\b(lieu|salle|chez)\s+((?:(?:du|de la|de l|des|de|le|la|l|les)\s+)?[a-z0-9]+(?:\s+[a-z0-9]+){0,2})""",
        )
    private val ARTICLES = setOf("du", "de", "la", "l", "des", "le", "les")
    private val FIN =
        setOf(
            "demain",
            "apres",
            "aujourd",
            "pendant",
            "rappel",
            "avec",
            "a",
            "de",
            "du",
            "urgent",
            "important",
            "categorie",
            "ce",
            "cet",
            "lundi",
            "mardi",
            "mercredi",
            "jeudi",
            "vendredi",
            "samedi",
            "dimanche",
            "matin",
            "soir",
            "midi",
            "prochain",
            "tous",
            "toutes",
            "chaque",
            "jusqu",
            "dans",
            "pour",
            "importance",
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

    /** Le lieu avec ses mots d'origine (accents compris) et sa place dans le texte. */
    fun lire(
        brut: String,
        plat: String,
        depuis: Int,
    ): Pair<String, IntRange>? {
        val m = LIEU.find(plat, depuis) ?: return null
        val groupe = m.groups[2]!!
        val mots = MOT.findAll(groupe.value).toList()
        var debut = 0
        while (debut < mots.size && mots[debut].value in ARTICLES) debut += 1
        var fin = debut
        while (fin < mots.size && !finDeLieu(mots, fin)) fin += 1
        if (fin == debut) return null
        val dernier = groupe.range.first + mots[fin - 1].range.last
        val texte = brut.substring(groupe.range.first, dernier + 1).replace(ESPACES, " ").trim()
        val nom = m.groupValues[1]
        return (if (nom == "lieu") texte else "$nom $texte") to (m.range.first..dernier)
    }

    private fun finDeLieu(
        mots: List<MatchResult>,
        i: Int,
    ): Boolean {
        val mot = mots[i].value
        val suivant = mots.getOrNull(i + 1)?.value
        return mot in FIN || (mot == "le" && suivant?.firstOrNull()?.isDigit() == true)
    }
}
