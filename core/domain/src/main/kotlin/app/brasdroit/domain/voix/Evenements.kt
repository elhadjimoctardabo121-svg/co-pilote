package app.brasdroit.domain.voix

import java.time.LocalDate

/** Reconnaît qu'une phrase d'ajout parle d'un rendez-vous (et non d'une tâche) et le construit. */
object Evenements {
    private const val MOTS =
        "rendez vous|rdv|reunion|cours|evenement|seance|consultation|visite|entretien|formation|conseil|" +
            "conference|atelier|examen|soutenance|ceremonie|audience|visio|mariage|bapteme|deces|enterrement|" +
            "dejeuner|diner|vol|voyage|deplacement|mission|signature|surveillance|seminaire|colloque|congres|" +
            "assemblee|comite|commission|jury|deliberation|repetition|spectacle|concert|anniversaire|rencontre|" +
            "briefing|webinaire|td|tp|controle|epreuve|inauguration|permanence|garde|astreinte|messe|priere|match"

    /** Début d'une phrase sans verbe d'ajout : « réunion… », « j'ai un rendez-vous… ». Le nom reste dans le titre. */
    internal val DEBUT_NU = Regex("""^\s*(?:j ai |on a |nous avons |il y a )?(?:un |une |le |la |l )?($MOTS)\b""")
    private val NOM_AU_DEBUT = Regex("""^(?:un |une |le |la |l )?(?:$MOTS)\b""")
    private val GENERIQUES = setOf("rendez vous", "rdv", "reunion", "rencontre", "evenement", "visite", "entretien")
    private val INFINITIF = Regex("""^[a-z]+(?:er|ir|re)$""")
    private val ARTICLE = Regex("""^(?:un|une|le|la|l)['’ ]\s*""", RegexOption.IGNORE_CASE)

    /**
     * Un rendez-vous exige une heure dite et, soit un nom d'événement en tête (« conseil de classe »), soit un jour ou
     * une date précise sans verbe d'action en tête (« appeler Moussa à 16 h » reste une tâche).
     */
    internal fun depuisAjout(l: Lecture): Commande.AjouterEvenement? {
        val heure = l.heure ?: return null
        val titre = AnalyseurCommande.normaliser(l.titre)
        val nomEvenement = NOM_AU_DEBUT.containsMatchIn(titre)
        val datee = l.echeance != EcheanceDite.AUCUNE || l.date != null || l.repetition != null
        val infinitif = INFINITIF.matches(titre.substringBefore(' '))
        if (!nomEvenement && (!datee || infinitif)) return null
        val net =
            l.titre
                .replace(ARTICLE, "")
                .trim()
                .replaceFirstChar { it.uppercase() }
        // « Rendez-vous » seul ne dit rien dans l'agenda : on y joint la personne (« Rendez-vous chez le notaire »).
        val generique = AnalyseurCommande.normaliser(net) in GENERIQUES && l.lieu?.startsWith("chez ") == true
        return Commande.AjouterEvenement(
            if (generique) "$net ${l.lieu}" else net,
            l.echeance,
            heure,
            l.dureeMinutes,
            l.lieu,
            l.rappelMinutes,
            dateDite = l.date,
            repetition = l.repetition,
        )
    }

    /** Une note du calendrier qui contient une heure devient un rendez-vous de son jour, même sans nom précis. */
    fun depuisNote(
        texte: String,
        jour: LocalDate,
    ): Commande.AjouterEvenement? {
        val brut = Nombres.enChiffres(texte.trim())
        val plat = AnalyseurCommande.aplatir(brut)
        val l = Details.lire(brut, plat, brut.indices)
        val heure = l.heure ?: return null
        if (l.titre.length < 2) return null
        val precise = l.date?.resoudre(jour)
        val date = precise ?: l.echeance.date(jour)?.takeIf { l.echeance.estJourDeSemaine || it != jour } ?: jour
        val titre = l.titre.replaceFirstChar { it.uppercase() }
        return Commande.AjouterEvenement(
            titre,
            EcheanceDite.AUCUNE,
            heure,
            l.dureeMinutes,
            l.lieu,
            l.rappelMinutes,
            date,
            repetition = l.repetition,
        )
    }
}
