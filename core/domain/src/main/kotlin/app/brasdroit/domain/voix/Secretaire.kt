package app.brasdroit.domain.voix

import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Tache
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** « Que dois-je préparer pour demain » : les rendez-vous du jour et ce qu'ils demandent d'apporter. */
data class Preparer(
    val jour: EcheanceDite,
) : Commande.QuestionPlus

/** « Par quoi je commence » : les trois tâches à faire d'abord, avec la raison. */
data object Prioriser : Commande.QuestionPlus

/** Les gestes de secrétariat : ils écrivent une note, ouvrent un partage ou déplacent des tâches. */
sealed interface Secretariat : Commande

/** « Compte rendu : … » : gardé en note du jour ; les actions qu'il contient sont relevées, pas créées d'office. */
data class CompteRendu(
    val texte: String,
) : Secretariat

/** « Prépare un message pour la réunion de jeudi » : un brouillon à envoyer soi-même (rien ne part seul). */
data class Message(
    val cible: Cible,
) : Secretariat

/** « Reporte tout à demain » : les tâches dues aujourd'hui passent à demain, après confirmation. */
data object ReporterTout : Secretariat

/** Lecture des phrases de secrétariat. Chacune commence par un verbe ou une question qui lui est propre. */
internal object CommandesSecretaire {
    private val PREPARER =
        Regex(
            """^(?:que dois je preparer|qu est ce que je dois preparer|quoi preparer|qu ai je a preparer|""" +
                """aide moi a preparer|que faut il preparer)\b""",
        )
    private val PRIORISER =
        Regex(
            """^(?:par quoi (?:je )?commence|par quoi commencer|par quoi dois je commencer|aide moi a prioriser|""" +
                """quelles sont mes priorites|mes priorites|qu est ce qui est le plus important)\b""",
        )
    private val COMPTE_RENDU =
        Regex("""^(?:compte rendu|proces verbal|resume de (?:la )?reunion)\b\s*(?:de |du |d )?""")
    private val MESSAGE =
        Regex(
            """^(?:prepare|redige|ecris|fais)(?: moi)? un (?:message|mail|courriel|sms|texte|mot)\s+""" +
                """(?:pour |d |de )?(?:annoncer |rappeler |prevenir de |pour )?(.+)$""",
        )
    private val TOUT_A_DEMAIN =
        Regex(
            """^(?:reporte|decale|repousse|remets|deplace) (?:tout|toutes mes taches|mes taches|les taches)""" +
                """(?: d aujourd hui| du jour)? (?:a|au|pour) demain\b""",
        )

    fun lire(
        texte: String,
        brut: String,
        plat: String,
    ): Commande? =
        when {
            PREPARER.containsMatchIn(texte) -> Preparer(Details.jourDit(texte) ?: EcheanceDite.DEMAIN)
            PRIORISER.containsMatchIn(texte) -> Prioriser
            TOUT_A_DEMAIN.containsMatchIn(texte) -> ReporterTout
            else ->
                compteRendu(brut, plat)
                    ?: MESSAGE.find(texte)?.let { Message(ChangementsAgenda.cible(it.groupValues[1])) }
        }

    /** Le texte du compte rendu est gardé tel que dit (avec ses accents), après le mot « compte rendu ». */
    private fun compteRendu(
        brut: String,
        plat: String,
    ): Commande? {
        val debut = plat.indexOfFirst { !it.isWhitespace() }.coerceAtLeast(0)
        val m = COMPTE_RENDU.find(plat.substring(debut)) ?: return null
        val texte = brut.substring((debut + m.range.last + 1).coerceAtMost(brut.length)).trim(' ', ':', ',', '.')
        return if (texte.isBlank()) null else CompteRendu(texte.replaceFirstChar { it.uppercase() })
    }
}

/** Ce qu'une secrétaire expérimentée dirait : préparation, priorités, actions d'un compte rendu, brouillon. */
object Secretaire {
    private const val MAX_PRIORITES = 3
    private const val URGENCE = 4
    private const val HEURES_CHARGEES = 6L
    private val TOT = LocalTime.of(8, 0)

    /** Ce qu'il faut préparer selon le type de rendez-vous ; le premier mot reconnu l'emporte. */
    private val PREPARATIONS: List<Pair<List<String>, String>> =
        listOf(
            listOf("conseil de classe") to "les bulletins et les moyennes",
            listOf("examen", "surveillance", "controle", "epreuve", "jury", "deliberation") to
                "les sujets, les copies et les listes",
            listOf("cours", "td", "tp", "seance", "legislation", "economie", "geographie", "histoire") to
                "le support de cours",
            listOf("reunion", "conseil", "comite", "assemblee", "commission", "briefing") to
                "l'ordre du jour et les documents",
            listOf("vol", "voyage", "deplacement", "mission") to "les billets, les papiers et le trajet",
            listOf("conference", "seminaire", "colloque", "formation", "atelier", "soutenance", "webinaire") to
                "la présentation et vos notes",
            listOf("rendez vous", "consultation", "entretien", "audience", "notaire", "visite") to
                "les pièces à apporter et vos questions",
            listOf("mariage", "bapteme", "anniversaire", "ceremonie") to "la tenue et le présent",
        )
    private val ACTION =
        Regex(
            """\b(?:il faut|faut|doit|doivent|devons|devez|a faire|decide|decision|prochaine etape|charge de|""" +
                """s occupe|envoyer|preparer|appeler|relancer|organiser|rediger|verifier|transmettre)\b""",
        )
    private val PHRASES = Regex("""[.;!?\n]+|\s(?:puis|ensuite)\s""")

    fun preparation(titre: String): String? {
        val t = AnalyseurCommande.normaliser(titre)
        return PREPARATIONS.firstOrNull { (mots, _) -> mots.any { Regex("""\b$it""").containsMatchIn(t) } }?.second
    }

    /** « Pour demain : 9 h Réunion RH, préparez l'ordre du jour… Tâches à échéance : … » */
    fun preparer(
        libelle: String,
        evenements: List<Evenement>,
        taches: List<Tache>,
        zone: ZoneId,
    ): String {
        val rdv = evenements.filter { !it.toutLaJournee }.sortedBy { it.debut }
        if (rdv.isEmpty() && taches.isEmpty()) return "Rien de prévu $libelle : rien à préparer."
        val parties = mutableListOf<String>()
        if (rdv.isNotEmpty()) {
            parties +=
                rdv.joinToString(" ; ") { e ->
                    val heure = Confirmation.heureDite(e.debut.atZone(zone).toLocalTime())
                    "$heure ${e.titre}" + (preparation(e.titre)?.let { ", préparez $it" } ?: "")
                }
        }
        if (taches.isNotEmpty()) parties += "tâches à échéance : ${taches.joinToString(", ") { it.titre }}"
        return "${libelle.replaceFirstChar { it.uppercase() }} : ${parties.joinToString(". ")}."
    }

    /** Les trois tâches à faire d'abord : en retard, puis dues aujourd'hui, puis les plus urgentes. */
    fun prioriser(
        taches: List<Tache>,
        maintenant: Instant,
        zone: ZoneId,
    ): String {
        if (taches.isEmpty()) return "Aucune tâche en attente : vous êtes à jour."
        val aujourdhui = maintenant.atZone(zone).toLocalDate()

        fun raison(t: Tache): Pair<Int, String> {
            val date = t.echeance?.atZone(zone)?.toLocalDate()
            return when {
                t.echeance?.isBefore(maintenant) == true -> 0 to "en retard"
                date == aujourdhui -> 1 to "pour aujourd'hui"
                t.importance >= URGENCE -> 2 to "urgence ${t.importance}/5"
                date == aujourdhui.plusDays(1) -> 3 to "pour demain"
                else -> 4 to "urgence ${t.importance}/5"
            }
        }
        val ordre =
            taches.sortedWith(
                compareBy<Tache> { raison(it).first }
                    .thenByDescending { it.importance }
                    .thenBy { it.echeance ?: Instant.MAX },
            )
        val dites =
            ordre
                .take(MAX_PRIORITES)
                .mapIndexed {
                    i,
                    t,
                    ->
                    "${i + 1}, ${t.titre} (${raison(t).second})"
                }.joinToString(" ; ")
        return "Commencez par : $dites."
    }

    /** Les phrases d'un compte rendu qui ressemblent à une action ou une décision. */
    fun actions(texte: String): List<String> =
        texte
            .split(PHRASES)
            .map { it.trim() }
            .filter { it.isNotBlank() && ACTION.containsMatchIn(AnalyseurCommande.normaliser(it)) }

    /** Un brouillon de message à partager ; l'utilisateur choisit à qui et l'envoie lui-même. */
    fun message(
        e: Evenement,
        zone: ZoneId,
    ): String =
        listOf(
            "Bonjour,",
            "Je vous rappelle « ${e.titre} », le ${ChangementsAgenda.quandDit(e.debut, zone)}.",
            "Merci de votre présence.",
            "Cordialement.",
        ).joinToString("\n\n")

    /** Ajouté au bilan du soir : demain chargé ou commençant tôt. Vide si demain est calme. */
    fun alerteDemain(
        evenementsDemain: List<Evenement>,
        zone: ZoneId,
    ): String {
        val rdv = evenementsDemain.filter { !it.toutLaJournee }.sortedBy { it.debut }
        if (rdv.isEmpty()) return ""
        val heures = rdv.sumOf { Duration.between(it.debut, it.fin).toMinutes() } / MINUTES_PAR_HEURE
        val premier =
            rdv
                .first()
                .debut
                .atZone(zone)
                .toLocalTime()
        val tot = premier.isBefore(TOT)
        if (heures < HEURES_CHARGEES && !tot) return ""
        val debut = " Demain, ${rdv.size} rendez-vous, le premier à ${Confirmation.heureDite(premier)}"
        val charge = if (heures >= HEURES_CHARGEES) ", journée chargée ($heures heures)" else ""
        return "$debut$charge. Préparez ce soir ce qui peut l'être."
    }

    private const val MINUTES_PAR_HEURE = 60L

    /** Le texte de la notification fixe : le prochain rendez-vous et les tâches qui restent aujourd'hui. */
    fun resume(
        evenements: List<Evenement>,
        taches: List<Tache>,
        maintenant: Instant,
        zone: ZoneId,
    ): String {
        val aujourdhui = maintenant.atZone(zone).toLocalDate()
        val prochain = evenements.filter { !it.toutLaJournee && it.fin.isAfter(maintenant) }.minByOrNull { it.debut }
        val rdv =
            when {
                prochain == null -> "Plus de rendez-vous prévu"
                !prochain.debut.isAfter(maintenant) -> "En cours : ${prochain.titre}"
                else -> {
                    val jour = prochain.debut.atZone(zone).toLocalDate()
                    val quand =
                        if (jour ==
                            aujourdhui
                        ) {
                            ""
                        } else if (jour ==
                            aujourdhui.plusDays(1)
                        ) {
                            "demain "
                        } else {
                            "${ReponsesAgenda.jourDit(jour)} "
                        }
                    "Prochain : ${prochain.titre}, ${quand}à ${Confirmation.heureDite(
                        prochain.debut.atZone(zone).toLocalTime(),
                    )}"
                }
            }
        val restantes =
            taches.count {
                it.echeance
                    ?.atZone(zone)
                    ?.toLocalDate()
                    ?.let { d -> !d.isAfter(aujourdhui) } ==
                    true
            }
        val suite =
            if (restantes ==
                0
            ) {
                "aucune tâche due aujourd'hui"
            } else if (restantes ==
                1
            ) {
                "1 tâche due aujourd'hui"
            } else {
                "$restantes tâches dues aujourd'hui"
            }
        return "$rdv · $suite"
    }
}
