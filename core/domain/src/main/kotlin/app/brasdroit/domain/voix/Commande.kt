package app.brasdroit.domain.voix

import app.brasdroit.domain.rappels.Rappels
import java.text.Normalizer
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters

/** Ce que l'utilisateur demande à voix haute. Analyse par règles : aucune IA, résultat toujours explicable. */
sealed interface Commande {
    /** Une question sur l'agenda, les tâches ou les notes : elle se contente de lire et ne modifie rien. */
    sealed interface Question : Commande

    /** Questions de la phase C (périodes, créneaux, charge, recherche, tâches choisies, dates) : voir QuestionsPlus. */
    sealed interface QuestionPlus : Question

    data object QuoiMaintenant : Commande

    data object MaJournee : Commande

    data object Bilan : Commande

    data object Repeter : Commande

    data object Silence : Commande

    /** [titre] vide : la tâche en cours. */
    data class Fait(
        val titre: String,
    ) : Commande

    data class Reporter(
        val titre: String,
    ) : Commande

    data class AjouterTache(
        val titre: String,
        val echeance: EcheanceDite,
        val dureeMinutes: Int?,
        /** De 1 à 5, si l'utilisateur a dit « urgent », « important »… ; `null` : importance par défaut. */
        val importance: Int? = null,
        /** L'heure dite (« à 14 h 30 ») ; `null` : fin de journée. */
        val heure: LocalTime? = null,
        /** Catégorie dite explicitement (« catégorie hôpital ») ; `null` : suggérée d'après les mots du titre. */
        val categorie: String? = null,
        /** Minutes avant l'échéance pour un rappel en plus de celui des horaires ; 0 : à l'heure juste. */
        val rappelMinutes: Int? = null,
        /** Une date précise dite (« le 12 janvier ») ; elle prime sur [echeance]. */
        val date: DateDite? = null,
        /** Un délai dit (« dans 2 heures ») : l'échéance est alors maintenant plus ce délai. */
        val dansMinutes: Int? = null,
    ) : Commande {
        /** Rappel demandé ; sinon 1 h avant l'heure dite (2 h si importante) ; « dans 20 min » : à l'heure. */
        val rappelRetenu: Int?
            get() =
                when {
                    rappelMinutes != null -> rappelMinutes
                    dansMinutes != null -> 0
                    heure != null -> Rappels.avanceParDefaut(importance ?: 0)
                    else -> null
                }
    }

    /** « Annule la réunion de jeudi » : le rendez-vous est cherché dans l'agenda avant toute confirmation. */
    data class AnnulerEvenement(
        val cible: Cible,
    ) : Commande

    /** « Déplace la réunion de jeudi à vendredi 10 h ». [reporte] : dit avec « reporte » (repli sur une tâche). */
    data class DeplacerEvenement(
        val cible: Cible,
        val vers: Moment,
        val reporte: Boolean = false,
    ) : Commande

    /**
     * Changement trouvé dans l'agenda, prêt à confirmer : [nouveauDebut] `null` veut dire suppression. [question] est
     * la phrase de confirmation, déjà composée avec les dates exactes.
     */
    data class ChangerEvenement(
        val serieId: Long,
        val titre: String,
        val debut: Instant,
        val fin: Instant,
        val nouveauDebut: Instant?,
        val question: String,
    ) : Commande

    /** Un rendez-vous daté, avec ses précisions. [date] prime sur [jour] quand elle est connue (note du calendrier). */
    data class AjouterEvenement(
        val titre: String,
        val jour: EcheanceDite,
        val heure: LocalTime,
        val dureeMinutes: Int? = null,
        val lieu: String? = null,
        /** Minutes avant le début pour le rappel ; `null` : rappels habituels des réglages. */
        val rappelMinutes: Int? = null,
        val date: LocalDate? = null,
        /** Une date précise dite (« le 12 janvier ») : calculée avec l'horloge au moment d'agir. */
        val dateDite: DateDite? = null,
        /** « Tous les mardis jusqu'au 30 juin » ; `null` : un seul rendez-vous. */
        val repetition: Repetition? = null,
    ) : Commande

    /** « Qu'est-ce que j'ai demain ? » : l'agenda d'un autre jour que le jour même. */
    data class AgendaDe(
        val jour: EcheanceDite,
    ) : Question

    data object Prochain : Question

    data object TempsLibre : Question

    data object MesTaches : Question

    data object TachesEnRetard : Question

    /** [jour] AUCUNE veut dire aujourd'hui. */
    data class LireNotes(
        val jour: EcheanceDite,
    ) : Question

    data object Aide : Question

    /** « Suis-je libre jeudi à 14 h ? » */
    data class Disponible(
        val jour: EcheanceDite,
        val date: DateDite?,
        val heure: LocalTime?,
    ) : Question

    /** « Quand est la Tabaski ? » ([motCle]) ou « prochains jours fériés » (`null`). */
    data class Fete(
        val motCle: String?,
    ) : Question

    /** Une demande à laquelle il manque un élément : on dit lequel au lieu de deviner. */
    data class Incomplet(
        val phrase: String,
    ) : Question

    /** « Combien de réunions cette semaine ? » : un calcul sur l'agenda, sans modèle de langage. */
    data class Compter(
        val nom: String,
        val periode: Periode,
    ) : Question

    /** Une question libre sur les données de l'utilisateur, confiée au modèle de langage ; elle ne modifie rien. */
    data class Libre(
        val question: String,
    ) : Question

    /** Note vocale rattachée à un jour : [jour] AUCUNE veut dire aujourd'hui. */
    data class Noter(
        val texte: String,
        val jour: EcheanceDite,
    ) : Commande

    data class Inconnue(
        val texte: String,
    ) : Commande
}

/** La période d'une question de comptage ; une semaine va du lundi au dimanche. */
enum class Periode(
    val libelle: String,
) {
    AUJOURDHUI("aujourd'hui"),
    DEMAIN("demain"),
    SEMAINE("cette semaine"),
    SEMAINE_PROCHAINE("la semaine prochaine"),
    MOIS("ce mois-ci"),
    HIER("hier"),
    SEMAINE_DERNIERE("la semaine dernière"),
    MOIS_PROCHAIN("le mois prochain"),
    ;

    /** Premier jour compris et premier jour exclu. */
    fun bornes(aujourdhui: LocalDate): Pair<LocalDate, LocalDate> {
        val lundi = aujourdhui.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        return when (this) {
            AUJOURDHUI -> aujourdhui to aujourdhui.plusDays(1)
            DEMAIN -> aujourdhui.plusDays(1) to aujourdhui.plusDays(2)
            SEMAINE -> lundi to lundi.plusDays(JOURS_PAR_SEMAINE)
            SEMAINE_PROCHAINE -> lundi.plusDays(JOURS_PAR_SEMAINE) to lundi.plusDays(2 * JOURS_PAR_SEMAINE)
            MOIS -> aujourdhui.withDayOfMonth(1) to aujourdhui.withDayOfMonth(1).plusMonths(1)
            HIER -> aujourdhui.minusDays(1) to aujourdhui
            SEMAINE_DERNIERE -> lundi.minusDays(JOURS_PAR_SEMAINE) to lundi
            MOIS_PROCHAIN -> aujourdhui.withDayOfMonth(1).plusMonths(1) to aujourdhui.withDayOfMonth(1).plusMonths(2)
        }
    }

    companion object {
        private const val JOURS_PAR_SEMAINE = 7L

        /** La période dite dans une phrase déjà aplatie ; « cette semaine » par défaut. */
        fun lire(texte: String): Periode =
            when {
                texte.contains("semaine prochaine") -> SEMAINE_PROCHAINE
                texte.contains("demain") -> DEMAIN
                texte.contains("aujourd hui") -> AUJOURDHUI
                texte.contains("mois") -> MOIS
                else -> SEMAINE
            }
    }
}

/** Quand la chose dite est attendue. Un jour de semaine veut dire sa prochaine occurrence, jamais aujourd'hui. */
enum class EcheanceDite(
    val libelle: String,
    private val semaine: DayOfWeek? = null,
) {
    AUCUNE(""),
    AUJOURDHUI("aujourd'hui"),
    DEMAIN("demain"),
    APRES_DEMAIN("après-demain"),
    LUNDI("lundi", DayOfWeek.MONDAY),
    MARDI("mardi", DayOfWeek.TUESDAY),
    MERCREDI("mercredi", DayOfWeek.WEDNESDAY),
    JEUDI("jeudi", DayOfWeek.THURSDAY),
    VENDREDI("vendredi", DayOfWeek.FRIDAY),
    SAMEDI("samedi", DayOfWeek.SATURDAY),
    DIMANCHE("dimanche", DayOfWeek.SUNDAY),
    ;

    val estJourDeSemaine: Boolean get() = semaine != null

    /** La date visée, ou null si aucune échéance n'a été dite. */
    fun date(aujourdhui: LocalDate): LocalDate? =
        when {
            this == AUCUNE -> null
            this == AUJOURDHUI -> aujourdhui
            this == DEMAIN -> aujourdhui.plusDays(1)
            this == APRES_DEMAIN -> aujourdhui.plusDays(2)
            else -> aujourdhui.with(TemporalAdjusters.next(semaine))
        }
}

object AnalyseurCommande {
    private val QUOI =
        listOf(
            "quoi maintenant",
            "que dois je faire",
            "qu est ce que je fais",
            "qu est ce que je dois faire",
            "je fais quoi",
            "prochaine tache",
            "et maintenant",
            "c est quoi la suite",
            "quelle est la suite",
        )
    private val JOURNEE =
        listOf(
            "ma journee",
            "mon planning",
            "mon programme",
            "brief",
            "resume de la journee",
            "mon agenda",
            "programme du jour",
            "planning du jour",
            "qu est ce que j ai aujourd hui",
            "qu est ce qu il y a aujourd hui",
        )
    private val BILAN = listOf("bilan", "comment s est passee ma journee", "ou j en suis")
    private val REPETER = listOf("repete", "redis")
    private val SILENCE = listOf("stop", "tais toi", "silence", "arrete")
    private const val DEBUTS_AJOUT =
        "ajoute|ajouter|note|cree|creer|mets|mettre|planifie|prevois|rappelle moi(?: de| d)?|" +
            "n oublie pas(?: de| d)?|pense a|penser a|il faut que je|il faut|je dois|(?:une |nouvelle )?tache"
    private val AJOUT = Regex("""^\s*(?:$DEBUTS_AJOUT)\s+(?:une tache\s+)?(?:a ma liste\s+)?(.+)$""")

    /** Un ordre d'ajout net : les mots « ma journée », « quoi maintenant »… qui suivent font alors partie du titre. */
    private val AJOUT_EXPLICITE =
        Regex(
            "^(?:ajoute|ajouter|cree|creer|planifie|prevois|rappelle moi|n oublie pas|pense a|penser a|" +
                "note|prends note)\\b",
        )
    private val NOTE =
        Regex(
            """^\s*(?:prends? (?:une )?note(?: vocale)?(?: que| de)?|note vocale|note que|memo|retiens que)\s+(.+)$""",
        )
    private val FAIT =
        Regex("""^\s*(?:j ai (?:fini|termine|fait)|c est (?:fait|termine)|termine|fini|fait|valide)\b\s*(.*)$""")
    private val REPORT = Regex("""^\s*(?:reporter|reporte|repousse|decale)\b\s*(.*?)\s*(?:a demain)?$""")
    private const val POLITESSE = "(?:dis moi |donne moi |peux tu me dire |lis moi |montre moi |quel est |quelle est )?"
    private val AGENDA_DE =
        Regex(
            "^$POLITESSE(?:qu est ce que j ai|qu est ce qu il y a|j ai quoi|c est quoi le programme|" +
                "mon agenda|mon planning|mon programme|ma journee|mes cours|mes reunions|mes rendez vous|mes rdv|" +
                "mes evenements)\\b",
        )
    private val MES_EVENEMENTS =
        Regex("^$POLITESSE(?:mes cours|mes reunions|mes rendez vous|mes rdv|mes evenements)\\b")
    private val PROCHAIN =
        Regex(
            "^$POLITESSE(?:c est quand |quand est )?(?:mon|le|ma|la) prochain(?:e)? " +
                """(?:rendez vous|evenement|reunion|cours|rdv)\b""",
        )
    private val TEMPS_LIBRE =
        listOf("temps libre", "suis je libre", "ai je du temps", "combien de temps me reste", "creneaux libres")
    private val COMPTER =
        Regex(
            "^$POLITESSE(?:combien (?:de |d )|ai je (?:des |de |d )?|y a t il (?:des |de |d )?)" +
                """(reunions?|rendez vous|rdv|evenements?|cours|seances?)\b""",
        )
    private val EN_RETARD = listOf("taches en retard", "en retard")
    private val MES_TACHES =
        listOf("mes taches", "liste des taches", "liste de mes taches", "combien de taches", "taches du jour")
    private val NOTES_LUES =
        Regex(
            """^$POLITESSE(?:lis|lire|relis|donne|montre|quelles sont|c est quoi)?\s*(?:moi\s+)?(?:mes|les) notes\b""",
        )
    private val AIDE =
        listOf("aide", "que sais tu faire", "que peux tu faire", "liste des commandes", "quelles sont les commandes")
    private val ARTICLES = Regex("""^(?:le|la|les|l|mon|ma|mes|un|une|de|d|du)\s+""")
    private val ESPACES = Regex("""\s+""")

    fun analyser(dit: String): Commande {
        val brut = Nombres.enChiffres(dit)
        val plat = aplatir(brut)
        val texte = plat.replace(ESPACES, " ").trim()
        if (texte.isEmpty() || texte == "note vocale") return Commande.Inconnue(dit)
        return QuestionsPlus.lire(texte)
            ?: CommandesSecretaire.lire(texte, brut, plat)
            ?: agendaDe(texte)
            ?: QuestionsAgenda.lire(texte)
            ?: ChangementsAgenda.lire(texte)
            ?: exacte(texte).takeUnless { AJOUT_EXPLICITE.containsMatchIn(texte) }
            ?: ordres(brut, plat)
            ?: questions(texte)
            ?: Commande.Inconnue(dit)
    }

    /** Les ordres qui modifient des données : note, ajout, tâche faite, report, rendez-vous nommé et daté. */
    private fun ordres(
        brut: String,
        plat: String,
    ): Commande? =
        NOTE.find(plat)?.let { note(brut, plat, it.groups[1]!!.range) }
            ?: AJOUT.find(plat)?.let { ajout(brut, plat, it.groups[1]!!.range) }
            ?: FAIT.find(plat)?.let { Commande.Fait(extraire(brut, plat, it.groups[1]!!.range)) }
            ?: REPORT.find(plat)?.let { Commande.Reporter(extraire(brut, plat, it.groups[1]!!.range)) }
            ?: evenementNu(brut, plat)

    /** « Qu'est-ce que j'ai demain » : seulement si la phrase commence ainsi, pour ne pas voler un « ajoute… ». */
    private fun agendaDe(texte: String): Commande? {
        if (!AGENDA_DE.containsMatchIn(texte)) return null
        val jour = Details.jourDit(texte)
        return when {
            jour != null && jour != EcheanceDite.AUJOURDHUI -> Commande.AgendaDe(jour)
            MES_EVENEMENTS.containsMatchIn(texte) -> Commande.MaJournee
            else -> null
        }
    }

    /** Les questions sur la journée, les tâches et les notes ; essayées après les ordres qui modifient des données. */
    private fun questions(texte: String): Commande? =
        COMPTER.find(texte)?.let { Commande.Compter(it.groupValues[1], Periode.lire(texte)) } ?: when {
            PROCHAIN.containsMatchIn(texte) -> Commande.Prochain
            TEMPS_LIBRE.any { texte.contains(it) } -> Commande.TempsLibre
            EN_RETARD.any { texte.contains(it) } && texte.contains("tache") -> Commande.TachesEnRetard
            MES_TACHES.any { texte.contains(it) } -> Commande.MesTaches
            NOTES_LUES.containsMatchIn(texte) -> Commande.LireNotes(Details.jourDit(texte) ?: EcheanceDite.AUCUNE)
            AIDE.any { texte == it || (it != "aide" && texte.contains(it)) } -> Commande.Aide
            else -> null
        }

    private fun exacte(texte: String): Commande? =
        when {
            SILENCE.any { texte == it } -> Commande.Silence
            REPETER.any { texte.startsWith(it) } -> Commande.Repeter
            QUOI.any { texte.contains(it) } -> Commande.QuoiMaintenant
            BILAN.any { texte.contains(it) } -> Commande.Bilan
            JOURNEE.any { texte.contains(it) } -> Commande.MaJournee
            else -> null
        }

    /** Le titre garde les accents et la casse dits ; seul le repérage se fait sur le texte aplati. */
    private fun ajout(
        brut: String,
        plat: String,
        plage: IntRange,
    ): Commande {
        val l = Details.lire(brut, plat, plage)
        if (l.titre.isEmpty()) return Commande.Inconnue(brut)
        return Evenements.depuisAjout(l) ?: Commande.AjouterTache(
            l.titre,
            l.echeance,
            l.dureeMinutes,
            l.importance,
            l.heure,
            l.categorie,
            l.rappelMinutes,
            l.date,
            l.dansMinutes,
        )
    }

    /** « Réunion demain à 10 h » sans verbe d'ajout : un rendez-vous nommé et daté se comprend seul. */
    private fun evenementNu(
        brut: String,
        plat: String,
    ): Commande? {
        val debut = Evenements.DEBUT_NU.find(plat) ?: return null
        val l = Details.lire(brut, plat, debut.range.last + 1..plat.lastIndex)
        return Evenements.depuisAjout(l.copy(titre = "${brut.substring(debut.groups[1]!!.range)} ${l.titre}".trim()))
    }

    /** Même repérage de la date que pour une tâche ; « pour demain » ne laisse pas de « pour » dans le texte. */
    private fun note(
        brut: String,
        plat: String,
        plage: IntRange,
    ): Commande {
        val l = Details.lire(brut, plat, plage)
        return if (l.titre.isEmpty()) Commande.Inconnue(brut) else Commande.Noter(l.titre, l.echeance)
    }

    private fun extraire(
        brut: String,
        plat: String,
        plage: IntRange,
    ): String {
        val platMorceau = plat.substring(plage)
        val debut = platMorceau.length - platMorceau.trimStart().length
        val article = ARTICLES.find(platMorceau.substring(debut))
        val coupe = debut + (article?.value?.length ?: 0)
        return brut.substring(plage).substring(coupe).trim()
    }

    /** Une lettre ou un chiffre de base en minuscule, sinon une espace : la longueur ne change jamais. */
    internal fun aplatir(texte: String): String =
        buildString(texte.length) {
            texte.forEachIndexed { i, c ->
                val base = Normalizer.normalize(c.toString(), Normalizer.Form.NFD).first().lowercaseChar()
                // « 10:00 » (écrit ainsi par la reconnaissance d'Android) devient « 10h00 », même longueur.
                val heure =
                    c == ':' && texte.getOrNull(i - 1)?.isDigit() == true && texte.getOrNull(i + 1)?.isDigit() == true
                append(
                    if (heure) {
                        'h'
                    } else if (base in 'a'..'z' || base in '0'..'9') {
                        base
                    } else {
                        ' '
                    },
                )
            }
        }

    /** Minuscules, sans accents ni ponctuation : « Qu'est-ce que… » devient « qu est ce que… ». */
    fun normaliser(texte: String): String = aplatir(texte).replace(ESPACES, " ").trim()
}
