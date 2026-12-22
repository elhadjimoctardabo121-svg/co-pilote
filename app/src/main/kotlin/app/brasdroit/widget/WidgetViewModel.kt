package app.brasdroit.widget

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** Donne à l'écran la demande du widget, puis l'efface une fois traitée. */
@HiltViewModel
class WidgetViewModel
    @Inject
    constructor(
        private val demandes: DemandesWidget,
    ) : ViewModel() {
        val demande: StateFlow<String?> = demandes.demande

        fun traitee() = demandes.traitee()
    }
