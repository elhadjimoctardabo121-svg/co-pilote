package app.brasdroit.feature.reglages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.ui.theme.Espaces

@Composable
fun CarteAgendaGoogle(vm: AgendaGoogleViewModel = hiltViewModel()) {
    val agendas by vm.agendas.collectAsStateWithLifecycle()
    val choisi by vm.choisi.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.actualiser() }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Agenda des nouveaux événements", style = MaterialTheme.typography.titleMedium)
            if (agendas.isEmpty()) {
                Text(
                    "Aucun agenda inscriptible : autorisez l'ajout d'événements depuis l'écran Aujourd'hui. Sans " +
                        "cela, les événements restent dans CO-PILOTE.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Text(
                    "Les événements créés à la voix partent dans cet agenda, puis dans Google Agenda s'il appartient " +
                        "à un compte Google.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                agendas.forEach { a ->
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        RadioButton(selected = a.id == choisi, onClick = { vm.choisir(a.id) })
                        Column {
                            Text(a.nom, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                            if (a.compte != a.nom) Text(a.compte, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }
    }
}
