package app.brasdroit.feature.reglages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.data.agenda.AgendaChoix
import app.brasdroit.data.agenda.AgendaEcriture
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/** Le choix de l'agenda où partent les événements créés à la voix (utile avec plusieurs comptes Google). */
@HiltViewModel
class AgendaGoogleViewModel
    @Inject
    constructor(
        private val ecriture: AgendaEcriture,
    ) : ViewModel() {
        private val _agendas = MutableStateFlow<List<AgendaChoix>>(emptyList())
        private val _choisi = MutableStateFlow<Long?>(null)

        val agendas: StateFlow<List<AgendaChoix>> = _agendas

        /** L'identifiant de l'agenda utilisé en ce moment (choisi, ou choisi par défaut). */
        val choisi: StateFlow<Long?> = _choisi

        fun actualiser() {
            viewModelScope.launch {
                val (liste, cible) = withContext(Dispatchers.IO) { ecriture.agendas() to ecriture.cible() }
                _agendas.value = liste
                _choisi.value = cible?.id
            }
        }

        fun choisir(id: Long) {
            ecriture.choisir(id)
            _choisi.value = id
        }
    }
