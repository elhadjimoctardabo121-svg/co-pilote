package app.brasdroit.domain.voix

import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Phrases
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Un moment dit : un jour, une date précise et/ou une heure (« jeudi », « le 22 », « à 14 h »). */
data class Moment(
    val jour: EcheanceDite = EcheanceDite.AUCUNE,
    val date: DateDite? = null,
    val heure: LocalTime? = null,
) {
    val vide: Boolean get() = jour == EcheanceDite.AUCUNE && date == null && heure == null

    /** Le jour visé, ou `null` si aucun jour n'est dit. */
    fun jourVise(aujourdhui: LocalDate): LocalDate? = date?.resoudre(aujourdhui) ?: jour.date(aujourdhui)
}

/** Le rendez-vous désigné : des mots de son titre et, si dit, quand il a lieu (« la réunion de jeudi »). */
data class Cible(
    val mots: String,
    val quand: Moment,
)

/**
 * Annuler ou déplacer un rendez-vous de l'agenda. La phrase est lue ici ; le rendez-vous est ensuite cherché dans
 * l'agenda, puis le changement est toujours confirmé avant d'être appliqué.
 */
object ChangementsAgenda {
    private val JOKERS = setOf("rendez", "vous", "rdv", "evenement", "truc", "chose")
    private const val PREFIXE_MIN = 5

    /** Le rendez-vous désigné par des mots (« la réunion de jeudi »). */
    fun cible(texte: String): Cible = LectureChangement.cibler(texte)

    /** `null` si la phrase n'est ni une annulation ni un déplacement de rendez-vous. */
    fun lire(texte: String): Commande? = LectureChangement.annulation(texte) ?: LectureChangement.deplacement(texte)

    /**
     * Les rendez-vous qui répondent à [cible] : chaque mot dit doit se retrouver dans le titre (début de mot suffit),
     * et le jour ou l'heure dits doivent correspondre. Sans jour dit, seuls ceux qui ne sont pas encore finis.
     */
    fun trouver(
        cible: Cible,
        evenements: List<Evenement>,
        maintenant: Instant,
        zone: ZoneId,
    ): List<Evenement> {
        val aujourdhui = maintenant.atZone(zone).toLocalDate()
        val jour = cible.quand.jourVise(aujourdhui)
        val mots = cible.mots.split(' ').filter { it.isNotBlank() && it !in JOKERS }
        return evenements
            .asSequence()
            .filter { jour != null || it.fin.isAfter(maintenant) }
            .filter { jour == null || it.debut.atZone(zone).toLocalDate() == jour }
            .filter { e -> cible.quand.heure?.let { e.debut.atZone(zone).toLocalTime() == it } ?: true }
            .filter { e -> correspond(mots, e.titre) }
            .sortedBy { it.debut }
            .toList()
    }

    private fun correspond(
        mots: List<String>,
        titre: String,
    ): Boolean {
        val dansTitre = AnalyseurCommande.normaliser(titre).split(' ')
        return mots.all { mot ->
            dansTitre.any {
                it == mot ||
                    (mot.length >= PREFIXE_MIN && it.startsWith(mot.take(PREFIXE_MIN)))
            }
        }
    }

    /** Le nouveau début : jour et heure dits remplacent ceux du rendez-vous ; `null` si rien ne change. */
    fun nouveauDebut(
        e: Evenement,
        vers: Moment,
        aujourdhui: LocalDate,
        zone: ZoneId,
    ): Instant? {
        val actuel = e.debut.atZone(zone)
        val jour = vers.jourVise(aujourdhui) ?: actuel.toLocalDate()
        val heure = vers.heure ?: actuel.toLocalTime()
        return jour
            .atTime(heure)
            .atZone(zone)
            .toInstant()
            .takeIf { it != e.debut }
    }

    /** « jeudi 24 décembre à 14 h » */
    fun quandDit(
        instant: Instant,
        zone: ZoneId,
    ): String {
        val local = instant.atZone(zone)
        return "${ReponsesAgenda.jourDit(local.toLocalDate())} à ${Confirmation.heureDite(local.toLocalTime())}"
    }

    fun questionSuppression(
        e: Evenement,
        zone: ZoneId,
    ): String = "Je supprime de l'agenda « ${e.titre} » du ${quandDit(e.debut, zone)}. Confirmez-vous ?"

    /** [genes] : les autres rendez-vous qui chevauchent le nouveau créneau. */
    fun questionDeplacement(
        e: Evenement,
        nouveau: Instant,
        genes: List<Evenement>,
        zone: ZoneId,
    ): String {
        val conflit =
            genes
                .takeIf { it.isNotEmpty() }
                ?.joinToString(
                    ", ",
                    prefix = " Attention, ce créneau est déjà pris par : ",
                ) {
                    "${it.titre} (${Phrases.heure(it.debut, zone)}-${Phrases.heure(it.fin, zone)})"
                }?.plus(".")
                .orEmpty()
        val ferie = ReponsesAgenda.alerteFerie(nouveau.atZone(zone).toLocalDate())
        return "Je déplace « ${e.titre} » du ${quandDit(e.debut, zone)} au ${quandDit(nouveau, zone)}.$conflit$ferie " +
            "Confirmez-vous ?"
    }

    /** Les rendez-vous (sauf [e]) qui chevauchent [e] placé à [debut]. */
    fun genes(
        e: Evenement,
        debut: Instant,
        autres: List<Evenement>,
    ): List<Evenement> {
        val fin = debut.plus(Duration.between(e.debut, e.fin))
        return autres.filter { it.serieId != e.serieId && !it.toutLaJournee && it.debut < fin && it.fin > debut }
    }

    /** Plusieurs rendez-vous répondent : on les cite et on demande de préciser, sans choisir à la place. */
    fun lequel(
        trouves: List<Evenement>,
        zone: ZoneId,
    ): String {
        val cites = trouves.take(3).joinToString(" ; ") { "${it.titre}, ${quandDit(it.debut, zone)}" }
        return "J'en trouve ${trouves.size} : $cites. Précisez le jour ou l'heure, " +
            "par exemple : annule la réunion de mardi."
    }
}

/** Lecture des phrases « annule… » et « déplace… à… ». */
private object LectureChangement {
    private const val VERBES_ANNULER = "annule|annuler|supprime|supprimer|efface|effacer|retire|retirer|enleve|enlever"
    private const val VERBES_DEPLACER =
        "deplace|deplacer|decale|decaler|repousse|repousser|avance|avancer|recule|reculer|reporte|reporter|" +
            "bouge|bouger|change|changer"
    private val ANNULER = Regex("""^(?:$VERBES_ANNULER)\s+(.+)$""")
    private val DEPLACER =
        Regex("""^($VERBES_DEPLACER)\s+(.+?)\s+(?:a la|a l|a|au|aux|pour|vers|en|jusqu a)\s+(.+)$""")
    private val ARTICLE = Regex("""^(?:le|la|les|l|mon|ma|mes|un|une|ce|cette|notre)\s+""")
    private val CHIFFRE_SEUL = Regex("""^\d{1,2}\b""")
    private val NOMBRE = Regex("""^\d+(?:h\d*)?$""")
    private val HEURE_SIMPLE = Regex("""\b(\d{1,2}) ?h(?:eures?)? ?(\d{2})?\b""")
    private const val HEURE_MAX = 23
    private const val MINUTE_MAX = 59
    private val VIDES =
        (
            "de du des d le la les l a au aux ce cette prochain prochaine matin soir midi apres aujourd hui demain " +
                "h heure heures et avec mon ma lundi mardi mercredi jeudi vendredi samedi dimanche janvier fevrier " +
                "mars avril mai juin juillet aout septembre octobre novembre decembre"
        ).split(' ').toSet()

    fun annulation(texte: String): Commande? {
        val cible = ANNULER.find(texte)?.groupValues?.get(1) ?: return null
        return if (cible.contains("tache") || cible.contains("note")) null else Commande.AnnulerEvenement(cibler(cible))
    }

    fun deplacement(texte: String): Commande? {
        val m = DEPLACER.find(texte) ?: return null
        val cible = m.groupValues[2].replace(ARTICLE, "")
        val vers = moment(m.groupValues[3].let { if (CHIFFRE_SEUL.containsMatchIn(it)) "le $it" else it })
        // « Reporte appeler le maçon à demain » reste un report de tâche : seul un nom de rendez-vous le déplace.
        val reporte = m.groupValues[1].startsWith("report")
        val refuse = vers.vide || cible.contains("tache") || (reporte && !Evenements.DEBUT_NU.containsMatchIn(cible))
        return if (refuse) null else Commande.DeplacerEvenement(cibler(cible), vers, reporte)
    }

    fun cibler(brut: String): Cible {
        val texte = brut.replace(ARTICLE, "")
        val mots = texte.split(' ').filter { it.isNotBlank() && it !in VIDES && !NOMBRE.matches(it) }
        return Cible(mots.joinToString(" "), moment(texte))
    }

    private fun moment(texte: String) =
        Moment(
            jour = Details.jourDit(texte) ?: EcheanceDite.AUCUNE,
            date = DatesDites.trouver(texte, 0)?.date,
            heure = Horaires.heure(texte, 0)?.first ?: heureSimple(texte),
        )

    /** « la réunion de 10h » : une heure collée à « h », sans « à » devant. */
    private fun heureSimple(texte: String): LocalTime? =
        HEURE_SIMPLE.find(texte)?.let { m ->
            val h = m.groupValues[1].toInt()
            val min = m.groupValues[2].toIntOrNull() ?: 0
            if (h in 0..HEURE_MAX && min in 0..MINUTE_MAX) LocalTime.of(h, min) else null
        }
}
