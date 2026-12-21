package app.brasdroit.feature.taches

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.data.db.TacheEntite
import app.brasdroit.data.taches.ChangementTache
import app.brasdroit.data.taches.NouvelleTache
import app.brasdroit.data.taches.TacheEdition
import app.brasdroit.data.taches.TacheRepository
import app.brasdroit.domain.planning.Parametres
import app.brasdroit.domain.planning.Tache
import app.brasdroit.feature.commun.Annulable
import app.brasdroit.rappels.Programmateur
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

private const val DELAI_ARRET_MS = 5_000L
private const val HEURE_FIN_DE_JOURNEE = 18
private const val DUREE_PAR_DEFAUT = 30

@HiltViewModel
class TachesViewModel
    @Inject
    constructor(
        private val depot: TacheRepository,
        private val edition: TacheEdition,
        private val programmateur: Programmateur,
    ) : ViewModel() {
        val zone = Parametres().zone

        val taches: StateFlow<List<Tache>?> =
            depot.actives().stateIn(viewModelScope, SharingStarted.WhileSubscribed(DELAI_ARRET_MS), null)

        private val _annulable = MutableStateFlow<Annulable?>(null)

        /** La dernière action, que le bouton « Annuler » peut défaire. */
        val annulable: StateFlow<Annulable?> = _annulable

        /** Tâches terminées aujourd'hui (le quatrième chiffre). */
        val faitesAujourdhui: StateFlow<Int> =
            depot
                .actives()
                .map { depot.termineesAujourdhui(Instant.now(), zone) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(DELAI_ARRET_MS), 0)

        /** Nouvelle tâche saisie dans la fiche : aucune catégorie (application neutre). */
        fun creer(c: ChangementTache) {
            viewModelScope.launch {
                depot.ajouter(
                    NouvelleTache(
                        c.titre,
                        null,
                        c.echeance,
                        c.dureeMinutes ?: DUREE_PAR_DEFAUT,
                        c.importance,
                        c.energie,
                        c.rappelMinutes,
                    ),
                    Instant.now(),
                )
                programmateur.reprogrammer()
            }
        }

        fun terminer(id: Long) = changer("Tâche terminée.", id) { depot.terminer(id, Instant.now()) }

        /** Date et heure choisies à la main ; sans heure, l'échéance est en fin de journée (18 h). */
        fun planifier(
            id: Long,
            date: LocalDate,
            heure: LocalTime?,
        ) {
            val echeance = date.atTime(heure ?: LocalTime.of(HEURE_FIN_DE_JOURNEE, 0)).atZone(zone).toInstant()
            changer("Tâche planifiée.", id) { depot.planifier(id, echeance) }
        }

        fun reporterADemain(id: Long) =
            changer("Tâche reportée à demain.", id) {
                depot.reporterADemain(id, Instant.now(), zone)
            }

        fun modifier(
            id: Long,
            c: ChangementTache,
        ) = changer("Tâche modifiée.", id) { edition.modifier(id, c) }

        /** Glisser-déposer : l'ordre affiché devient l'ordre enregistré. */
        fun ordonner(ids: List<Long>) {
            viewModelScope.launch { edition.ordonner(ids) }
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

        /** Garde la tâche d'avant, applique, reprogramme ses rappels, puis propose « Annuler ». */
        private fun changer(
            texte: String,
            id: Long,
            action: suspend () -> Unit,
        ) {
            viewModelScope.launch {
                val avant: TacheEntite = edition.avant(id) ?: return@launch
                action()
                programmateur.reprogrammer()
                _annulable.value = Annulable(texte) { edition.restaurer(avant) }
            }
        }
    }
