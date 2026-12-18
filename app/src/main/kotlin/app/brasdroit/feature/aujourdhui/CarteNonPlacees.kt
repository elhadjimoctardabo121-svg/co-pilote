package app.brasdroit.feature.aujourdhui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import app.brasdroit.domain.planning.NonPlacee
import app.brasdroit.domain.planning.Phrases
import app.brasdroit.ui.theme.Espaces

/** Les tâches qui ne tiennent pas aujourd'hui, avec la raison : rien n'est caché, rien n'est déplacé sans vous. */
@Composable
fun CarteNonPlacees(nonPlacees: List<NonPlacee>) {
    Card {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
            Text(
                "Ne tiennent pas aujourd'hui (${nonPlacees.size})",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            nonPlacees.forEach {
                Text("• ${it.tache.titre} : ${Phrases.motif(it.motif)}", style = MaterialTheme.typography.bodyMedium)
            }
            Text(
                "Onglet Tâches : terminer ou reporter à demain.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
