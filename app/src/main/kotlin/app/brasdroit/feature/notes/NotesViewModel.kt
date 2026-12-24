package app.brasdroit.feature.notes

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.data.agenda.AgendaEcriture
import app.brasdroit.data.agenda.Destination
import app.brasdroit.data.notes.NoteRepository
import app.brasdroit.domain.notes.Note
import app.brasdroit.domain.voix.Commande
import app.brasdroit.domain.voix.Confirmation
import app.brasdroit.feature.calendrier.NouvelleNote
import app.brasdroit.rappels.PlanDuJour
import app.brasdroit.rappels.Programmateur
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

/** Onglet Notes : toutes les notes (90 jours passés, un an à venir), création, suppression, note → rendez-vous. */
@HiltViewModel
class NotesViewModel
    @Inject
    constructor(
        private val notes: NoteRepository,
        private val ecriture: AgendaEcriture,
        private val programmateur: Programmateur,
        plans: PlanDuJour,
    ) : ViewModel() {
        val zone: ZoneId = plans.parametres.zone
        val aujourdhui: LocalDate = LocalDate.now(zone)

        val liste: StateFlow<List<Note>?> =
            notes
                .entre(aujourdhui.minusDays(JOURS_PASSES), aujourdhui.plusDays(JOURS_A_VENIR))
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(ARRET_MS), null)

        private val _message = MutableStateFlow<String?>(null)
        val message: StateFlow<String?> = _message

        /** Note saisie dans la fiche « Nouvelle note » : rappelée une seule fois, à l'heure choisie. */
        fun ajouter(n: NouvelleNote) {
            viewModelScope.launch {
                notes.ajouter(n.texte.trim(), n.jour, Instant.now(), n.rappel, n.importante)
                programmateur.reprogrammer()
                _message.value = "Note ajoutée."
            }
        }

        fun supprimer(id: Long) {
            viewModelScope.launch {
                notes.supprimer(id)
                programmateur.reprogrammer()
            }
        }

        /** Fait d'une note qui contient une heure un rendez-vous de son jour (après le geste de l'utilisateur). */
        fun creerEvenement(
            c: Commande.AjouterEvenement,
            jour: LocalDate,
        ) {
            val jourVise = c.date ?: jour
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

        private companion object {
            const val JOURS_PASSES = 90L
            const val JOURS_A_VENIR = 365L
            const val ARRET_MS = 5_000L
            const val DUREE_DEFAUT = 60
            const val SECONDES_PAR_MINUTE = 60L
        }
    }
