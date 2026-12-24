package app.brasdroit.feature.calendrier

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.data.agenda.AgendaModification
import app.brasdroit.data.agenda.AgendaRepository
import app.brasdroit.domain.planning.Evenement
import app.brasdroit.feature.commun.Annulable
import app.brasdroit.rappels.PlanDuJour
import app.brasdroit.rappels.Programmateur
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

/** Le rendez-vous ouvert : modifiable ou non (et pourquoi), répété ou non. */
data class EnEdition(
    val ev: Evenement,
    val local: Boolean,
    val repetitif: Boolean,
    /** Pourquoi il ne se modifie pas (agenda en lecture seule, jour férié…). */
    val refus: String? = null,
    /** Dernière tentative refusée (heure de fin avant le début, écriture impossible). */
    val erreur: String? = null,
)

/** Ce que l'utilisateur a saisi. */
data class Saisie(
    val titre: String,
    val date: LocalDate,
    val debut: LocalTime?,
    val fin: LocalTime?,
)

/**
 * Modifier, déplacer ou supprimer n'importe quel rendez-vous du Calendrier. Chaque changement reprogramme les rappels
 * et peut être annulé. Une série répétée demande « cet événement » ou « tous ».
 */
@HiltViewModel
class EditionEvenementViewModel
    @Inject
    constructor(
        private val modification: AgendaModification,
        private val op: OperationsEvenement,
        private val programmateur: Programmateur,
        private val agenda: AgendaRepository,
        plans: PlanDuJour,
    ) : ViewModel() {
        val zone = plans.parametres.zone
        private val calcul = CalculsEdition(zone)
        private val _ouvert = MutableStateFlow<EnEdition?>(null)
        val ouvert: StateFlow<EnEdition?> = _ouvert
        private val _annulable = MutableStateFlow<Annulable?>(null)
        val annulable: StateFlow<Annulable?> = _annulable

        fun ouvrir(ev: Evenement) {
            viewModelScope.launch {
                val serie = ev.serieId
                _ouvert.value =
                    when {
                        serie == null && ev.id <= -ID_FERIES -> EnEdition(ev, false, false, CalculsEdition.FERIE)
                        serie == null -> EnEdition(ev, local = true, repetitif = false)
                        else -> calcul.telephone(ev, withContext(Dispatchers.IO) { modification.etat(serie) })
                    }
            }
        }

        fun fermer() {
            _ouvert.value = null
        }

        fun enregistrer(
            s: Saisie,
            tous: Boolean,
        ) {
            val e = _ouvert.value ?: return
            val (debut, fin) =
                calcul.bornes(e.ev, s)
                    ?: return refuser(e, "L'heure de fin doit suivre l'heure de début.")
            agir(e, "« ${s.titre} » modifié.") {
                when {
                    e.local -> op.modifierLocal(e.ev, s.titre, debut, fin)
                    e.repetitif && !tous -> op.occurrence(e.ev, s.titre, debut, fin, calcul.origine(e.ev))
                    else -> op.serie(e.ev, s.titre, debut, fin, calcul.depart(e.ev))
                }
            }
        }

        fun supprimer(tous: Boolean) {
            val e = _ouvert.value ?: return
            agir(e, "« ${e.ev.titre} » supprimé" + if (e.local) "." else ", Google Agenda se met à jour.") {
                when {
                    e.local -> op.supprimerLocal(e.ev)
                    e.repetitif && !tous -> op.supprimerOccurrence(e.ev, calcul.origine(e.ev))
                    else -> op.supprimerSerie(e.ev)
                }
            }
        }

        fun annuler() {
            val a = _annulable.value ?: return
            _annulable.value = null
            viewModelScope.launch {
                a.defaire()
                programmateur.reprogrammer()
            }
        }

        fun oublier() {
            _annulable.value = null
        }

        /** Applique, reprogramme les rappels de l'événement, propose « Annuler » ; sinon dit que rien n'a changé. */
        private fun agir(
            e: EnEdition,
            texte: String,
            action: suspend () -> Defaire,
        ) {
            viewModelScope.launch {
                val defaire = action() ?: return@launch refuser(e, ECHEC)
                agenda.synchroniser()
                programmateur.reprogrammer()
                _ouvert.value = null
                _annulable.value = Annulable(texte) { defaire() }
            }
        }

        private fun refuser(
            e: EnEdition,
            raison: String,
        ) {
            _ouvert.value = e.copy(erreur = raison)
        }

        private companion object {
            const val ID_FERIES = 1_000_000_000L
            const val ECHEC = "Le changement n'a pas pu être enregistré. Rien n'a été modifié."
        }
    }
