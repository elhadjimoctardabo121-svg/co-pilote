package app.brasdroit.domain.voix

import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Ferie
import app.brasdroit.domain.planning.JoursFeries
import app.brasdroit.domain.planning.Phrases
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Questions sur l'agenda auxquelles les règles répondent seules : disponibilité, fêtes, événement incomplet. */
internal object QuestionsAgenda {
    private val LIBRE =
        Regex(
            """^(?:est ce que )?(?:suis je|je suis|serai je|je serai|ai je quelque chose|j ai quelque chose|""" +
                """est ce que j ai quelque chose|ai je un creneau)\b(?: (?:libre|disponible|dispo|de prevu|prevu))?""",
        )
    private val FERIES_PROCHAINS =
        Regex(
            """\b(?:prochain(?:e)?s? (?:jour(?:s)? ferie(?:s)?|fete(?:s)?|conge(?:s)?)|jours feries|fetes a venir)\b""",
        )
    private val QUAND = Regex("""^(?:c est |et |dis moi )?quand\b""")
    private val SANS_HEURE = Regex("""^(?:ajoute |ajouter |note |cree |prevois |programme )?(?:un |une )?evenement\b""")

    /** `null` si la phrase n'est pas une de ces questions. */
    fun lire(texte: String): Commande? =
        when {
            LIBRE.containsMatchIn(texte) -> disponible(texte)
            FERIES_PROCHAINS.containsMatchIn(texte) -> Commande.Fete(null)
            QUAND.containsMatchIn(texte) -> fete(texte)
            SANS_HEURE.containsMatchIn(texte) && Horaires.heure(texte, 0) == null ->
                Commande.Incomplet(ReponsesAgenda.HEURE_MANQUANTE)
            else -> null
        }

    private fun disponible(texte: String): Commande.Disponible =
        Commande.Disponible(
            jour = Details.jourDit(texte) ?: EcheanceDite.AUCUNE,
            date = DatesDites.trouver(texte, 0)?.date,
            heure = Horaires.heure(texte, 0)?.first,
        )

    /** « Quand est la Tabaski ? » : seulement si le nom d'une fête connue est dit. */
    private fun fete(texte: String): Commande.Fete? {
        val connue =
            JoursFeries.pour(LocalDate.now().year).firstOrNull { f ->
                f.motsCles.any { Regex("""\b$it\b""").containsMatchIn(texte) }
            }
        return connue?.let { Commande.Fete(it.motsCles.first()) }
    }
}

/** Les réponses à ces questions : tout vient de l'agenda et du calendrier des fêtes, rien n'est inventé. */
object ReponsesAgenda {
    const val HEURE_MANQUANTE =
        "Il me manque l'heure de cet événement. Redites-le avec l'heure, par exemple : réunion le 22 à 10 heures."
    private const val UNE_HEURE = 60L
    private val JOUR = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)
    private val JOUR_ANNEE = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH)

    fun jourDit(date: LocalDate): String = date.format(JOUR)

    /**
     * « Suis-je libre jeudi à 14 h ? » : une heure dite vérifie l'heure qui suit ; sans heure, on lit la journée.
     * [evenements] sont ceux de la journée [date].
     */
    fun disponible(
        date: LocalDate,
        heure: LocalTime?,
        evenements: List<Evenement>,
        zone: ZoneId,
    ): String {
        val horaires = evenements.filter { !it.toutLaJournee }.sortedBy { it.debut }
        val fete =
            JoursFeries
                .du(date)
                .firstOrNull { it.ferie }
                ?.let { " C'est ${it.nom}, jour férié." }
                .orEmpty()
        val jour = jourDit(date)
        if (heure == null) {
            if (horaires.isEmpty()) return "Rien dans l'agenda $jour : vous êtes libre.$fete"
            val dits = horaires.joinToString(", ") { "${Phrases.heure(it.debut, zone)} ${it.titre}" }
            return "$jour, ${horaires.size} rendez-vous : $dits. Libre en dehors.$fete".replaceFirstChar {
                it
                    .uppercase()
            }
        }
        val debut = date.atTime(heure).atZone(zone).toInstant()
        val fin = debut.plus(Duration.ofMinutes(UNE_HEURE))
        val pris = horaires.filter { it.debut < fin && it.fin > debut }
        val moment = "$jour à ${Confirmation.heureDite(heure)}"
        if (pris.isEmpty()) {
            val suivant = horaires.firstOrNull { it.debut >= fin }
            val ensuite = suivant?.let { " Ensuite : ${it.titre} à ${Phrases.heure(it.debut, zone)}." }.orEmpty()
            return "Oui, vous êtes libre $moment.$ensuite$fete"
        }
        val occupe =
            pris.joinToString(", ") { "${it.titre} (${Phrases.heure(it.debut, zone)}-${Phrases.heure(it.fin, zone)})" }
        return "Non, $moment vous avez : $occupe.$fete"
    }

    /** « Quand est la Tabaski ? » ou, sans nom, les prochains jours fériés. */
    fun fete(
        motCle: String?,
        aujourdhui: LocalDate,
    ): String {
        val aVenir =
            (JoursFeries.pour(aujourdhui.year) + JoursFeries.pour(aujourdhui.year + 1)).filter { it.date >= aujourdhui }
        if (motCle == null) {
            val prochains = aVenir.filter { it.ferie }.take(3)
            if (prochains.isEmpty()) return "Je ne trouve pas de jour férié à venir."
            return "Prochains jours fériés : ${prochains.joinToString(", ") { dite(it, aujourdhui) }}."
        }
        val f = aVenir.firstOrNull { motCle in it.motsCles } ?: return "Je ne trouve pas cette fête dans le calendrier."
        val prevue = if (f.prevue) " Date prévue par le calcul : elle peut changer d'un jour selon la lune." else ""
        return "${dite(f, aujourdhui).replaceFirstChar { it.uppercase() }}.$prevue"
    }

    private fun dite(
        f: Ferie,
        aujourdhui: LocalDate,
    ): String {
        val dans = ChronoUnit.DAYS.between(aujourdhui, f.date)
        val quand =
            when (dans) {
                0L -> "aujourd'hui"
                1L -> "demain"
                else -> "dans $dans jours"
            }
        val ferie = if (f.ferie) ", férié" else ""
        return "${f.nom} le ${f.date.format(JOUR_ANNEE)} ($quand$ferie)"
    }

    /** Ajouté à la confirmation d'un rendez-vous qui tombe un jour férié. */
    fun alerteFerie(date: LocalDate): String =
        JoursFeries
            .du(date)
            .firstOrNull { it.ferie }
            ?.let { " Attention : c'est ${it.nom}, jour férié." }
            .orEmpty()
}
