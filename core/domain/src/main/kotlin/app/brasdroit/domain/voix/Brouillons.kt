package app.brasdroit.domain.voix

import java.time.LocalDate
import java.time.LocalTime

enum class TypeActivite { RENDEZ_VOUS, TACHE }

/**
 * Une activité en cours de saisie dans le formulaire du calendrier : la voix la pré-remplit, l'utilisateur la
 * corrige et la valide. Rien n'est enregistré tant qu'il n'a pas touché « Enregistrer ».
 */
data class Brouillon(
    val type: TypeActivite = TypeActivite.RENDEZ_VOUS,
    val titre: String = "",
    val date: LocalDate,
    val heure: LocalTime? = null,
    val dureeMinutes: Int? = null,
    val lieu: String? = null,
    /** Minutes avant le début ; 0 : à l'heure ; `null` : aucun rappel en plus des rappels habituels. */
    val rappelMinutes: Int? = null,
    val repetition: Repetition? = null,
    /** De 1 à 5 ; `null` : normale. */
    val importance: Int? = null,
    val categorie: String? = null,
    /** Agenda nommé à la voix (« dans l'agenda travail ») ; `null` : l'agenda par défaut. */
    val agenda: String? = null,
    /** Faux si aucun jour n'a été dit (le jour choisi par défaut est alors à confirmer). */
    val jourDit: Boolean = true,
) {
    /** Un rendez-vous doit avoir une heure ; une tâche peut s'en passer (fin de journée). */
    val complet: Boolean get() = titre.isNotBlank() && (type == TypeActivite.TACHE || heure != null)
}

object Brouillons {
    private val VERBE_AJOUT = Regex("""^\s*(?:ajoute|ajouter|note|cree|creer|prevois|programme|planifie)\b""")

    /**
     * Ce qui a été dicté, lu par les mêmes règles que les commandes vocales. Un jour dit (« le 12 », « demain »)
     * remplace [jourChoisi] ; sinon l'activité est placée le jour touché dans le calendrier.
     */
    fun dicte(
        dit: String,
        jourChoisi: LocalDate,
        aujourdhui: LocalDate,
    ): Brouillon {
        val phrase = if (VERBE_AJOUT.containsMatchIn(AnalyseurCommande.normaliser(dit))) dit else "ajoute $dit"
        return when (val c = AnalyseurCommande.analyser(phrase)) {
            is Commande.AjouterEvenement ->
                Brouillon(
                    jourDit = c.date != null || c.dateDite != null || c.jour != EcheanceDite.AUCUNE,
                    type = TypeActivite.RENDEZ_VOUS,
                    titre = c.titre,
                    date = c.date ?: c.dateDite?.resoudre(aujourdhui) ?: c.jour.date(aujourdhui) ?: jourChoisi,
                    heure = c.heure,
                    dureeMinutes = c.dureeMinutes,
                    lieu = c.lieu,
                    rappelMinutes = c.rappelMinutes,
                    repetition = c.repetition,
                )
            is Commande.AjouterTache ->
                Brouillon(
                    jourDit = c.date != null || c.echeance != EcheanceDite.AUCUNE,
                    type = TypeActivite.TACHE,
                    titre = c.titre.replaceFirstChar { it.uppercase() },
                    date = c.date?.resoudre(aujourdhui) ?: c.echeance.date(aujourdhui) ?: jourChoisi,
                    heure = c.heure,
                    dureeMinutes = c.dureeMinutes,
                    rappelMinutes = c.rappelMinutes,
                    importance = c.importance,
                    categorie = c.categorie ?: Domaines.categorieDe(c.titre),
                )
            else ->
                Brouillon(
                    jourDit = false,
                    type = TypeActivite.TACHE,
                    titre = dit.trim().replaceFirstChar { it.uppercase() },
                    date = jourChoisi,
                )
        }
    }

    private val DANS_AGENDA =
        Regex("""(?i)\s*\b(?:dans|sur)\s+(?:l['’]\s*|le\s+|mon\s+)?agenda\s+(?:de\s+|du\s+)?([\p{L}\d-]+)""")

    /**
     * L'enregistreur d'événements : tout ce qui est dicté devient un rendez-vous (une tâche dictée y compris), et
     * « dans l'agenda travail » choisit l'agenda.
     */
    fun pourAgenda(
        dit: String,
        jourChoisi: LocalDate,
        aujourdhui: LocalDate,
    ): Brouillon {
        val trouve = DANS_AGENDA.find(dit)
        val reste = trouve?.let { dit.removeRange(it.range) } ?: dit
        val b = dicte(reste, jourChoisi, aujourdhui)
        return b.copy(type = TypeActivite.RENDEZ_VOUS, categorie = null, agenda = trouve?.groupValues?.get(1))
    }

    /** « Jusqu'au » choisi dans le calendrier, dans la forme que comprend une [Repetition]. */
    fun jusqua(date: LocalDate?): DateDite? =
        date?.let { DateDite(jour = it.dayOfMonth, mois = it.monthValue, annee = it.year) }

    /** La répétition choisie dans la liste, ancrée sur le jour de l'activité. */
    fun repetition(
        frequence: Frequence?,
        date: LocalDate,
        fin: LocalDate?,
    ): Repetition? =
        frequence?.let {
            Repetition(it, if (it == Frequence.SEMAINE) setOf(date.dayOfWeek) else emptySet(), jusqua(fin))
        }

    /** Ce qu'il faut encore demander avant de créer l'événement : le titre, le jour, l'heure. */
    fun manques(b: Brouillon): List<Manque> =
        buildList {
            if (b.titre.isBlank()) add(Manque.TITRE)
            if (!b.jourDit) add(Manque.JOUR)
            if (b.heure == null) add(Manque.HEURE)
        }

    /** Complète le brouillon avec la réponse à une question (« demain », « à 15 h », « réunion RH »). */
    fun completer(
        b: Brouillon,
        manque: Manque,
        reponse: String,
        aujourdhui: LocalDate,
    ): Brouillon {
        val lu = pourAgenda("rendez-vous $reponse", b.date, aujourdhui)
        return when (manque) {
            Manque.TITRE -> b.copy(titre = reponse.trim().replaceFirstChar { it.uppercase() })
            Manque.JOUR -> if (lu.jourDit) b.copy(date = lu.date, jourDit = true, heure = b.heure ?: lu.heure) else b
            Manque.HEURE -> lu.heure?.let { b.copy(heure = it) } ?: b
        }
    }
}

/** Une information qui manque pour créer l'événement, et la question à poser. */
enum class Manque(
    val question: String,
) {
    TITRE("Quel est l'objet de l'événement ?"),
    JOUR("Quel jour ? (aujourd'hui, demain, jeudi, le 12 janvier…)"),
    HEURE("À quelle heure ?"),
}
