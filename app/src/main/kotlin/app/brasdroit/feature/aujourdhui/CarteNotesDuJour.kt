package app.brasdroit.feature.aujourdhui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.ui.theme.Espaces

/** Les notes d'aujourd'hui, en haut de l'écran : c'est ce que l'on a décidé de ne pas oublier. */
@Composable
fun CarteNotesDuJour(vm: NotesDuJourViewModel = hiltViewModel()) {
    val notes by vm.notes.collectAsStateWithLifecycle()
    if (notes.isEmpty()) return
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
            Text("Notes du jour", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            notes.forEach { Text("• ${it.texte}", style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
