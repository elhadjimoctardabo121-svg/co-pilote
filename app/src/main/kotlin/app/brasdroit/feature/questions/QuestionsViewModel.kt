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
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

private const val PAR_JOUR = 12

/** Les questions du jour, prises dans toute la banque : aucun choix de métier à faire. */
@HiltViewModel
class QuestionsViewModel
    @Inject
    constructor(
        reglages: ReglagesDepot,
    ) : ViewModel() {
        /** La banque est lue une fois, hors du fil de l'écran. */
        val duJour: StateFlow<List<QuestionBanque>> =
            flow { emit(BanqueQuestions.duJour(LocalDate.now(reglages.actuels.parametres().zone), PAR_JOUR)) }
                .flowOn(Dispatchers.Default)
                .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    }
