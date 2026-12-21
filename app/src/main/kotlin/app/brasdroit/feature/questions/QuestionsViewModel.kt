package app.brasdroit.feature.questions

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.domain.banque.BanqueQuestions
import app.brasdroit.domain.banque.QuestionBanque
import app.brasdroit.reglages.ReglagesDepot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class QuestionsViewModel
    @Inject
    constructor(
        private val depot: SecteurDepot,
        private val reglages: ReglagesDepot,
    ) : ViewModel() {
        val secteur: StateFlow<String?> = depot.secteur

        /** La banque est lue une fois, hors du fil de l'écran. */
        val secteurs: StateFlow<List<String>> =
            flow { emit(BanqueQuestions.secteurs) }
                .flowOn(Dispatchers.Default)
                .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

        val duJour: StateFlow<List<QuestionBanque>> =
            depot.secteur
                .map { s ->
                    s?.let { BanqueQuestions.duJour(it, LocalDate.now(reglages.actuels.parametres().zone)) }.orEmpty()
                }.flowOn(Dispatchers.Default)
                .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

        fun choisir(secteur: String) = depot.choisir(secteur)
    }
