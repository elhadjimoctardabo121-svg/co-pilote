package app.brasdroit.feature.taches

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.data.db.CategorieEntite
import app.brasdroit.data.taches.NouvelleTache
import app.brasdroit.data.taches.TacheRepository
import app.brasdroit.domain.planning.Parametres
import app.brasdroit.domain.planning.Tache
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import javax.inject.Inject

private const val DELAI_ARRET_MS = 5_000L
private const val HEURE_FIN_DE_JOURNEE = 18

@HiltViewModel
class TachesViewModel
    @Inject
    constructor(
        private val depot: TacheRepository,
    ) : ViewModel() {
        val zone = Parametres().zone

        val taches: StateFlow<List<Tache>?> =
            depot.actives().stateIn(viewModelScope, SharingStarted.WhileSubscribed(DELAI_ARRET_MS), null)

        val categories: StateFlow<List<CategorieEntite>> =
            depot.categories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(DELAI_ARRET_MS), emptyList())

        fun ajouter(nouvelle: NouvelleTache) {
            viewModelScope.launch { depot.ajouter(nouvelle, Instant.now()) }
        }

        fun terminer(id: Long) {
            viewModelScope.launch { depot.terminer(id, Instant.now()) }
        }

        /** Date et heure choisies à la main ; sans heure, l'échéance est en fin de journée (18 h). */
        fun planifier(
            id: Long,
            date: LocalDate,
            heure: LocalTime?,
        ) {
            val echeance = date.atTime(heure ?: LocalTime.of(HEURE_FIN_DE_JOURNEE, 0)).atZone(zone).toInstant()
            viewModelScope.launch { depot.planifier(id, echeance) }
        }

        fun reporterADemain(id: Long) {
            viewModelScope.launch { depot.reporterADemain(id, Instant.now(), zone) }
        }
    }
