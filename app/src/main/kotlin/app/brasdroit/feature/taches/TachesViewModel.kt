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
import javax.inject.Inject

private const val DELAI_ARRET_MS = 5_000L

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

        fun reporterADemain(id: Long) {
            viewModelScope.launch { depot.reporterADemain(id, Instant.now(), zone) }
        }
    }
