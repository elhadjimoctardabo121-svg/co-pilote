package app.brasdroit.feature.reglages

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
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

/** Sauvegarde manuelle : un fichier JSON que vous gardez où vous voulez. Rien n'est envoyé nulle part. */
@Composable
fun CarteExport(vm: ExportViewModel = hiltViewModel()) {
    val message by vm.message.collectAsStateWithLifecycle()
    val choisir =
        rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
            uri?.let(vm::exporter)
        }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Exporter mes données", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Button(onClick = { choisir.launch(vm.nomFichier) }) { Text("Exporter en JSON") }
            message?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            Text(
                "Tâches (faites ou non), notes, personnes liées, catégories et réglages. " +
                    "Les e-mails et la connexion Gmail n'y sont jamais.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
