package app.brasdroit.feature.reglages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.reglages.ReglagesDepot
import app.brasdroit.ui.theme.Espaces
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

private const val HEURES_PAR_DEFAUT = 4

@HiltViewModel
class VerificationViewModel
    @Inject
    constructor(
        private val depot: ReglagesDepot,
    ) : ViewModel() {
        val heures: Flow<Int> = depot.flux.map { it.verificationHeures }

        fun activer(actif: Boolean) {
            depot.modifier { it.copy(verificationHeures = if (actif) HEURES_PAR_DEFAUT else 0) }
        }
    }

/** Le point de contrôle : une question dite et affichée, jamais une écoute en arrière-plan. */
@Composable
fun CarteVerification(vm: VerificationViewModel = hiltViewModel()) {
    val heures by vm.heures.collectAsStateWithLifecycle(initialValue = HEURES_PAR_DEFAUT)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Point de contrôle toutes les 4 h",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = heures > 0, onCheckedChange = vm::activer)
            }
            Text(
                "Entre le brief et le bilan, l'application demande à voix haute si vous avez un événement ou une " +
                    "tâche à enregistrer. Rien n'écoute en continu : vous répondez en touchant le micro.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
