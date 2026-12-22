package app.brasdroit.feature.demarrage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.voix.EtatVoix
import app.brasdroit.voix.Voix
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

/** La voix française du téléphone (synthèse vocale), et l'essai « Tester la voix ». */
@HiltViewModel
class VoixViewModel
    @Inject
    constructor(
        private val voix: Voix,
        private val programmateur: app.brasdroit.rappels.Programmateur,
    ) : ViewModel() {
        /** Un vrai rappel dans une minute (alarme, notification, voix), pour vérifier tout le trajet. */
        fun essaiRappel() = programmateur.essai()

        val etat: StateFlow<EtatVoix> = voix.etat

        fun preparer() = voix.preparer()

        /** Dite exactement comme un rappel : sur le volume des alarmes. */
        fun tester() {
            viewModelScope.launch { voix.direEtAttendre(ESSAI) }
        }

        private companion object {
            const val ESSAI = "Bonjour, je suis CO-PILOTE. C'est avec cette voix que je vous dirai vos rappels."
        }
    }
