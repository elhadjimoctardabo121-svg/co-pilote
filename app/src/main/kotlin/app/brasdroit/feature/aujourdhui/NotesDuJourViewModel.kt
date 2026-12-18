package app.brasdroit.feature.aujourdhui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.data.notes.NoteRepository
import app.brasdroit.domain.notes.Note
import app.brasdroit.rappels.PlanDuJour
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class NotesDuJourViewModel
    @Inject
    constructor(
        notes: NoteRepository,
        plans: PlanDuJour,
    ) : ViewModel() {
        val notes: StateFlow<List<Note>> =
            LocalDate.now(plans.parametres.zone).let { jour ->
                notes.entre(jour, jour).stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), emptyList())
            }

        private companion object {
            const val STOP_MS = 5_000L
        }
    }
