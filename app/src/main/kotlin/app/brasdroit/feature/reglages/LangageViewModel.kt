package app.brasdroit.feature.reglages

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.langage.EtatLangage
import app.brasdroit.langage.MoteurLocal
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class LangageViewModel
    @Inject
    constructor(
        private val moteur: MoteurLocal,
    ) : ViewModel() {
        val etat: StateFlow<EtatLangage> = moteur.etat
        val empreinte: StateFlow<String?> = moteur.empreinte
        val progression: StateFlow<Int> = moteur.progression
        val reporte: StateFlow<Boolean> = moteur.reporte

        fun telecharger() = moteur.telecharger()

        fun reporter() = moteur.reporter()

        fun importer(source: Uri) {
            viewModelScope.launch { moteur.importer(source) }
        }

        fun supprimer() {
            viewModelScope.launch { moteur.supprimer() }
        }
    }
