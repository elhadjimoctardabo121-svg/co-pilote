package app.brasdroit.feature.reglages

import androidx.lifecycle.ViewModel
import app.brasdroit.domain.planning.PlageProtegee
import app.brasdroit.domain.reglages.Reglages
import app.brasdroit.reglages.ReglagesDepot
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalTime
import javax.inject.Inject

@HiltViewModel
class ReglagesViewModel
    @Inject
    constructor(
        private val depot: ReglagesDepot,
    ) : ViewModel() {
        val reglages: StateFlow<Reglages> = depot.flux

        private val _message = MutableStateFlow<String?>(null)

        /** Dernier refus (valeur incohérente), affiché à l'écran ; effacé au prochain réglage accepté. */
        val message: StateFlow<String?> = _message

        private fun appliquer(
            refus: String,
            changement: (Reglages) -> Reglages,
        ) {
            _message.value = if (depot.modifier(changement)) null else refus
        }

        fun brief(h: LocalTime) = appliquer("Réglage refusé.") { it.copy(brief = h) }

        fun bilan(h: LocalTime) = appliquer("Réglage refusé.") { it.copy(bilan = h) }

        fun avance(minutes: Int) = appliquer("Avance refusée.") { it.copy(avanceMinutes = minutes) }

        fun apparence(a: app.brasdroit.domain.reglages.Apparence) =
            appliquer("Réglage refusé.") { it.copy(apparence = a) }

        fun relances(actives: Boolean) = appliquer("Réglage refusé.") { it.copy(relances = actives) }

        fun relanceMinutes(minutes: Int) = appliquer("Intervalle refusé.") { it.copy(relanceMinutes = minutes) }

        fun debutJournee(h: LocalTime) =
            appliquer("Le début de journée doit précéder sa fin.") { it.copy(debutJournee = h) }

        fun finJournee(h: LocalTime) = appliquer("La fin de journée doit suivre son début.") { it.copy(finJournee = h) }

        fun ajouterPlage(plage: PlageProtegee) = appliquer("Plage refusée.") { it.copy(plages = it.plages + plage) }

        fun supprimerPlage(plage: PlageProtegee) = appliquer("Réglage refusé.") { it.copy(plages = it.plages - plage) }
    }
