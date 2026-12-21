package app.brasdroit.feature.aujourdhui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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

/** Sous « Vous pouvez me demander » : écrire une commande au lieu de la dire. */
@Composable
internal fun CarteCommande(onCommande: (String) -> Unit) {
    var saisie by remember { mutableStateOf("") }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(Espaces.m), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Etiquette("Écrire une commande")
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Espaces.s),
            ) {
                OutlinedTextField(
                    value = saisie,
                    onValueChange = { saisie = it },
                    placeholder = { Text("Ex. : ajoute appeler le maçon demain à 10 h") },
                    modifier = Modifier.weight(1f),
                )
                Button(enabled = saisie.isNotBlank(), onClick = {
                    onCommande(saisie)
                    saisie = ""
                }) { Text("Envoyer") }
            }
        }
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
