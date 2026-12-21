package app.brasdroit.feature.commun

import androidx.lifecycle.ViewModel
import app.brasdroit.voix.Ecoute
import app.brasdroit.voix.EtatEcoute
import app.brasdroit.voix.EtatModele
import app.brasdroit.voix.ModeleVosk
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

/** La dictée longue des fiches (tâche, note) : même micro, mêmes règles que partout ailleurs. */
@HiltViewModel
class DicteeViewModel
    @Inject
    constructor(
        private val ecoute: Ecoute,
        private val modele: ModeleVosk,
    ) : ViewModel() {
        val etat: StateFlow<EtatEcoute> = ecoute.etat
        val partiel: StateFlow<String> = ecoute.partiel
        val occupePar: StateFlow<String?> = ecoute.occupePar
        val modelePret: Boolean get() = modele.etat.value == EtatModele.PRET

        /** Commence à écouter ; si cette fiche écoute déjà, « Terminer » livre tout le texte dicté. */
        fun basculer(auTexte: (String) -> Unit) {
            when (ecoute.occupePar.value) {
                FICHE -> ecoute.terminer()
                null -> ecoute.demarrer(FICHE, auTexte)
                else -> Unit
            }
        }

        companion object {
            const val FICHE = "fiche"
        }
    }
