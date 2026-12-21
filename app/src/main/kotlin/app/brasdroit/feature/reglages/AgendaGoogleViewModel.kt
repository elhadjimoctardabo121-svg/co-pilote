package app.brasdroit.feature.reglages

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.data.agenda.AgendaChoix
import app.brasdroit.data.agenda.AgendaDuCompte
import app.brasdroit.data.agenda.AgendaEcriture
import app.brasdroit.data.agenda.ComptesAgenda
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

/**
 * « Mes comptes » : les comptes Google du téléphone et leurs agendas, à afficher ou masquer, et l'agenda par
 * défaut de l'enregistreur et de la voix.
 */
@HiltViewModel
class AgendaGoogleViewModel
    @Inject
    constructor(
        private val ecriture: AgendaEcriture,
        private val comptes: ComptesAgenda,
    ) : ViewModel() {
        private val _agendas = MutableStateFlow<List<AgendaChoix>>(emptyList())
        private val _tous = MutableStateFlow<List<AgendaDuCompte>>(emptyList())
        private val _choisi = MutableStateFlow<Long?>(null)

        /** Agendas où l'on peut écrire. */
        val agendas: StateFlow<List<AgendaChoix>> = _agendas

        /** Tous les agendas visibles, de tous les comptes. */
        val tous: StateFlow<List<AgendaDuCompte>> = _tous
        val masques: StateFlow<Set<Long>> = comptes.masques

        /** L'identifiant de l'agenda utilisé en ce moment (choisi, ou choisi par défaut). */
        val choisi: StateFlow<Long?> = _choisi

        fun actualiser() {
            viewModelScope.launch {
                val (liste, cible, tous) =
                    withContext(Dispatchers.IO) { Triple(ecriture.agendas(), ecriture.cible(), comptes.tous()) }
                _agendas.value = liste
                _choisi.value = cible?.id
                _tous.value = tous
            }
        }

        fun choisir(id: Long) {
            ecriture.choisir(id)
            _choisi.value = id
        }

        fun afficher(
            id: Long,
            oui: Boolean,
        ) = comptes.afficher(id, oui)
    }
