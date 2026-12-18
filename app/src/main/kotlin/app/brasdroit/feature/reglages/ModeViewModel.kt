package app.brasdroit.feature.reglages

import androidx.lifecycle.ViewModel
import app.brasdroit.domain.modes.ModeActif
import app.brasdroit.domain.modes.Modes
import app.brasdroit.modes.ModeDepot
import app.brasdroit.reglages.ReglagesDepot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import javax.inject.Inject

@HiltViewModel
class ModeViewModel
    @Inject
    constructor(
        private val modes: ModeDepot,
        private val reglages: ReglagesDepot,
    ) : ViewModel() {
        val mode: StateFlow<ModeActif> = modes.flux

        fun normal() = appliquer(ModeActif())

        fun concentration(minutes: Long) = appliquer(Modes.concentration(Instant.now(), minutes))

        fun repos() {
            val r = reglages.actuels
            appliquer(Modes.repos(Instant.now(), r.parametres().zone, r.brief))
        }

        private fun appliquer(nouveau: ModeActif) {
            modes.definir(nouveau)
            modes.rafraichirWidget()
        }
    }
