package app.brasdroit.feature.aujourdhui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.brasdroit.ui.theme.Espaces

@Composable
internal fun TitreJournee(
    onCalendrier: () -> Unit,
    vide: Boolean,
) {
    if (vide) {
        Column {
            EnTeteJournee(onCalendrier)
            Text("Rien de prévu aujourd'hui.", style = MaterialTheme.typography.bodyLarge)
        }
    } else {
        EnTeteJournee(onCalendrier)
    }
}

@Composable
private fun EnTeteJournee(onCalendrier: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Ma journée",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.weight(1f),
        )
        TextButton(onClick = onCalendrier) { Text("Calendrier") }
    }
}

@Composable
internal fun LigneOk(
    titre: String,
    explication: String,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(titre, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            Text("✓ Accordé", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        Text(explication, style = MaterialTheme.typography.bodyMedium)
    }
}
