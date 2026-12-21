package app.brasdroit.domain.voix

/**
 * Range une tâche dite à voix haute dans l'une des catégories de l'utilisateur (enseignement, hôpital, études,
 * mémoire, entreprise, élevage, construction, personnel) d'après les mots qu'elle contient. Ce n'est qu'une
 * supposition : la phrase de confirmation nomme la catégorie, et l'utilisateur peut refuser. Sans mot reconnu,
 * aucune catégorie n'est choisie plutôt que d'en deviner une.
 */
object Domaines {
    /** Dans l'ordre d'essai : le premier domaine dont un mot est reconnu l'emporte. */
    private val MOTS_PAR_CATEGORIE: List<Pair<String, List<String>>> =
        listOf(
            "Mémoire" to listOf("memoire", "bibliographie", "problematique", "soutenance"),
            "Études" to
                listOf(
                    "reviser",
                    "revision",
                    "revisions",
                    "examen",
                    "examens",
                    "partiel",
                    "td",
                    "tp",
                    "expose",
                    "universite",
                    "fac",
                    "bibliotheque",
                    "polycopie",
                    "travaux diriges",
                    "master",
                    "licence",
                ),
            "Hôpital / Administration" to
                listOf(
                    "hopital",
                    "recrutement",
                    "embauche",
                    "contrat",
                    "contrats",
                    "paie",
                    "paye",
                    "conge",
                    "conges",
                    "garde",
                    "gardes",
                    "infirmier",
                    "infirmiere",
                    "infirmiers",
                    "drh",
                    "note de service",
                    "ressources humaines",
                    "rh",
                    "absence",
                    "absences",
                    "absenteisme",
                    "effectifs",
                    "ipres",
                    "agents",
                    "commission",
                    "direction",
                ),
            "Enseignement" to
                listOf(
                    "copie",
                    "copies",
                    "corriger",
                    "correction",
                    "corrections",
                    "eleve",
                    "eleves",
                    "classe",
                    "cours",
                    "lecon",
                    "lecons",
                    "sequence",
                    "bulletin",
                    "bulletins",
                    "composition",
                    "devoir surveille",
                    "fiche de preparation",
                    "surveillance",
                    "parents d eleves",
                    "cahier de textes",
                    "ecole",
                    "college",
                    "lycee",
                    "enseignement",
                ),
            "Construction" to
                listOf(
                    "chantier",
                    "macon",
                    "macons",
                    "ciment",
                    "fondation",
                    "fondations",
                    "beton",
                    "toiture",
                    "carrelage",
                    "ferraille",
                    "briques",
                    "parpaings",
                    "ouvrier",
                    "ouvriers",
                    "plombier",
                    "electricien",
                    "materiaux",
                ),
            "Élevage" to
                listOf(
                    "elevage",
                    "poule",
                    "poules",
                    "poulet",
                    "poulets",
                    "poulailler",
                    "betail",
                    "vache",
                    "vaches",
                    "mouton",
                    "moutons",
                    "chevre",
                    "chevres",
                    "veterinaire",
                    "enclos",
                    "poussins",
                    "abreuvoir",
                ),
            "Projets / Entreprise" to
                listOf(
                    "client",
                    "clients",
                    "devis",
                    "facture",
                    "factures",
                    "fournisseur",
                    "fournisseurs",
                    "business plan",
                    "investisseur",
                    "marketing",
                    "prospect",
                    "prospects",
                    "partenaire",
                    "partenariat",
                    "comptabilite",
                    "entreprise",
                    "startup",
                    "vente",
                    "ventes",
                    "projet",
                ),
            "Personnel" to
                listOf(
                    "famille",
                    "epouse",
                    "enfants",
                    "maman",
                    "papa",
                    "courses",
                    "anniversaire",
                    "mariage",
                    "dentiste",
                    "pharmacie",
                    "medecin",
                    "sport",
                    "maison",
                ),
        )

    private val MOTIFS: List<Pair<String, Regex>> =
        MOTS_PAR_CATEGORIE.map { (categorie, mots) ->
            categorie to Regex("""\b(?:${mots.joinToString("|") { Regex.escape(it) }})\b""")
        }

    /** Les noms que l'on peut dire après « catégorie » : « catégorie hôpital », « catégorie études »… */
    private val NOMS_DITS: Map<String, String> =
        mapOf(
            "enseignement" to "Enseignement",
            "hopital" to "Hôpital / Administration",
            "administration" to "Hôpital / Administration",
            "etudes" to "Études",
            "etude" to "Études",
            "memoire" to "Mémoire",
            "entreprise" to "Projets / Entreprise",
            "projets" to "Projets / Entreprise",
            "projet" to "Projets / Entreprise",
            "elevage" to "Élevage",
            "construction" to "Construction",
            "personnel" to "Personnel",
        )

    /** La catégorie suggérée pour ce titre, ou `null` si aucun mot connu n'apparaît. */
    fun categorieDe(titre: String): String? {
        val texte = AnalyseurCommande.normaliser(titre)
        return MOTIFS.firstOrNull { (_, motif) -> motif.containsMatchIn(texte) }?.first
    }

    /** La catégorie désignée par un mot dit après « catégorie » (« hôpital »), ou `null`. */
    fun categorieNommee(mot: String): String? = NOMS_DITS[AnalyseurCommande.normaliser(mot)]
}
