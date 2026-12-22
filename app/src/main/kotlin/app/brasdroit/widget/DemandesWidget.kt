package app.brasdroit.widget

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Ce que le widget demande en ouvrant l'application : parler tout de suite, ou ajouter un événement. */
@Singleton
class DemandesWidget
    @Inject
    constructor() {
        private val _demande = MutableStateFlow<String?>(null)
        val demande: StateFlow<String?> = _demande

        fun recevoir(demande: String?) {
            if (demande != null) _demande.value = demande
        }

        fun traitee() {
            _demande.value = null
        }

        companion object {
            const val CLE = "demande_widget"
            const val MICRO = "micro"
            const val EVENEMENT = "evenement"
        }
    }
