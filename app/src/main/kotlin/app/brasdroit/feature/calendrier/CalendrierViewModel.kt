package app.brasdroit.feature.calendrier

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.data.agenda.AgendaEcriture
import app.brasdroit.data.agenda.AgendaRepository
import app.brasdroit.data.agenda.Destination
import app.brasdroit.data.notes.NoteRepository
import app.brasdroit.data.taches.TacheRepository
import app.brasdroit.domain.notes.Note
import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Tache
import app.brasdroit.domain.voix.Commande
import app.brasdroit.domain.voix.Confirmation
import app.brasdroit.rappels.PlanDuJour
import app.brasdroit.rappels.Programmateur
import app.brasdroit.voix.ContexteVocal
import app.brasdroit.voix.Ecoute
import app.brasdroit.voix.EtatEcoute
import app.brasdroit.voix.EtatModele
import app.brasdroit.voix.ExecuteurCommande
import app.brasdroit.voix.ModeleVosk
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

/** Ce que l'onglet Calendrier affiche : un mois, un jour choisi et tout ce qui s'y rattache. */
data class EtatCalendrier(
    val mois: YearMonth,
    val jour: LocalDate,
    val aujourdhui: LocalDate,
    /** Jours du mois ayant un événement, une tâche à échéance ou une note. */
    val marques: Set<LocalDate>,
    val evenements: List<Evenement>,
    val taches: List<Tache>,
    val notes: List<Note>,
    val agendaAutorise: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CalendrierViewModel
    @Inject
    constructor(
        private val agenda: AgendaRepository,
        private val ecriture: AgendaEcriture,
        taches: TacheRepository,
        private val notes: NoteRepository,
        private val ecoute: Ecoute,
        private val modele: ModeleVosk,
        private val plans: PlanDuJour,
        private val executeur: ExecuteurCommande,
        private val programmateur: Programmateur,
    ) : ViewModel() {
        private val zone: ZoneId = plans.parametres.zone
        private val aujourdhui: LocalDate = LocalDate.now(zone)
        private val mois = MutableStateFlow(YearMonth.from(aujourdhui))
        private val jour = MutableStateFlow(aujourdhui)
        private val _message = MutableStateFlow<String?>(null)

        // L'abonnement à l'agenda du téléphone attend l'autorisation : on se réabonne dès qu'elle est donnée.
        private val autorisation = MutableStateFlow(agenda.autorise())

        /** Après la fenêtre d'autorisation : relit l'agenda et lance une synchronisation. */
        fun autorisationChangee() {
            autorisation.value = agenda.autorise()
            agenda.synchroniser()
        }

        private val _journee = MutableStateFlow<String?>(null)

        /** Réponse du bouton « Ma journée » (déplacé ici depuis l'écran Aujourd'hui). */
        val journee: StateFlow<String?> = _journee

        /** Lit la journée à voix haute et l'affiche : même réponse que la commande « ma journée ». */
        fun maJournee() {
            viewModelScope.launch {
                val maintenant = Instant.now()
                val j = plans.calculer(maintenant)
                _journee.value =
                    executeur.executer(Commande.MaJournee, ContexteVocal(j.plan, j.taches, maintenant, zone))
            }
        }

        /** Retour de la dictée (note ajoutée, ou ce qu'il faut faire d'abord). */
        val message: StateFlow<String?> = _message
        val etatEcoute: StateFlow<EtatEcoute> = ecoute.etat
        val partiel: StateFlow<String> = ecoute.partiel

        val etat: StateFlow<EtatCalendrier?> =
            combine(
                mois,
                jour,
                taches.actives(),
                mois.flatMapLatest { notes.entre(it.atDay(1), it.atEndOfMonth()) },
                autorisation.flatMapLatest { agenda.changements().onStart { emit(Unit) } },
            ) { m, j, actives, notesDuMois, _ ->
                val echeances =
                    actives.mapNotNull { t ->
                        t.echeance
                            ?.atZone(zone)
                            ?.toLocalDate()
                            ?.let { it to t }
                    }
                val evenements = withContext(Dispatchers.IO) { agenda.evenements(j, zone) }
                val joursAgenda = withContext(Dispatchers.IO) { agenda.joursOccupes(m, zone) }
                val debutDuJour = j.atStartOfDay(zone).toInstant()
                val finDuJour = j.plusDays(1).atStartOfDay(zone).toInstant()
                EtatCalendrier(
                    mois = m,
                    jour = j,
                    aujourdhui = aujourdhui,
                    marques =
                        (echeances.map { it.first } + notesDuMois.map { it.jour } + joursAgenda)
                            .filter {
                                YearMonth.from(it) ==
                                    m
                            }.toSet(),
                    evenements =
                        evenements
                            .filter { it.debut < finDuJour && it.fin > debutDuJour }
                            .sortedBy { it.debut },
                    taches = echeances.filter { it.first == j }.map { it.second },
                    notes = notesDuMois.filter { it.jour == j },
                    agendaAutorise = agenda.autorise(),
                )
            }.map<EtatCalendrier, EtatCalendrier?> { it }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

        fun choisir(date: LocalDate) {
            jour.value = date
            mois.value = YearMonth.from(date)
        }

        /** Change de mois en gardant le même quantième quand il existe. */
        fun changerMois(delta: Long) {
            val nouveau = mois.value.plusMonths(delta)
            mois.value = nouveau
            jour.value = nouveau.atDay(minOf(jour.value.dayOfMonth, nouveau.lengthOfMonth()))
        }

        /** Fait d'une note qui contient une heure un rendez-vous de son jour (après le oui de l'utilisateur). */
        fun creerEvenement(c: Commande.AjouterEvenement) {
            val jourVise = c.date ?: jour.value
            val debut = jourVise.atTime(c.heure).atZone(zone).toInstant()
            val fin = debut.plusSeconds((c.dureeMinutes ?: DUREE_DEFAUT) * SECONDES_PAR_MINUTE)
            viewModelScope.launch {
                val ou = ecriture.creer(c.titre, debut, fin, c.lieu, c.rappelMinutes, zone, Instant.now())
                val dans =
                    when (ou) {
                        Destination.GOOGLE_AGENDA -> " (dans Google Agenda)"
                        Destination.AGENDA_TELEPHONE -> " (dans l'agenda du téléphone)"
                        Destination.CO_PILOTE -> " (dans CO-PILOTE seulement : autorisez l'écriture de l'agenda)"
                    }
                _message.value = "Événement créé : ${c.titre}, le $jourVise à ${Confirmation.heureDite(c.heure)}$dans."
            }
        }

        fun supprimer(id: Long) {
            viewModelScope.launch { notes.supprimer(id) }
        }

        /** Note saisie dans la fiche « Nouvelle note » : rappelée une seule fois, à l'heure choisie. */
        fun ajouterNote(n: NouvelleNote) {
            viewModelScope.launch {
                notes.ajouter(n.texte.trim(), n.jour, Instant.now(), n.rappel, n.importante)
                programmateur.reprogrammer()
                _message.value = "Note ajoutée."
            }
        }

        /** Une phrase dictée devient une note du jour choisi ; rien n'est enregistré si la voix n'est pas prête. */
        fun dicter() {
            if (modele.etat.value != EtatModele.PRET) {
                _message.value = "La voix n'est pas activée : importez d'abord le modèle vocal (écran Aujourd'hui)."
                return
            }
            if (ecoute.etat.value != EtatEcoute.INACTIVE && ecoute.etat.value != EtatEcoute.ERREUR) {
                ecoute.terminer()
                return
            }
            val cible = jour.value
            _message.value = null
            ecoute.demarrer { texte ->
                viewModelScope.launch {
                    val propre = texte.trim().replaceFirstChar { it.uppercase() }
                    if (propre.isNotEmpty()) {
                        notes.ajouter(propre, cible, Instant.now())
                        _message.value = "Note ajoutée : $propre"
                    }
                }
            }
        }

        private companion object {
            const val STOP_MS = 5_000L
            const val DUREE_DEFAUT = 60
            const val SECONDES_PAR_MINUTE = 60L
        }
    }
