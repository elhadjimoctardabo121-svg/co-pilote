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
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.langage.EtatLangage
import app.brasdroit.ui.theme.Espaces

/** Import du modèle de langage local (expérimental). Sans fichier, l'application comprend uniquement par règles. */
@Composable
fun CarteLangage(vm: LangageViewModel = hiltViewModel()) {
    val etat by vm.etat.collectAsStateWithLifecycle()
    val empreinte by vm.empreinte.collectAsStateWithLifecycle()
    val choisir =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::importer) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text(
                "Compréhension du langage libre (expérimental)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(libelle(etat), style = MaterialTheme.typography.bodyLarge)
            empreinte?.let {
                Text("SHA-256 du fichier : $it", style = MaterialTheme.typography.bodySmall)
                Text("Comparez-la à celle de la page officielle du modèle.", style = MaterialTheme.typography.bodySmall)
            }
            if (etat == EtatLangage.PRET) {
                OutlinedButton(onClick = vm::supprimer) { Text("Supprimer le modèle") }
            } else {
                Button(
                    onClick = { choisir.launch(arrayOf("application/octet-stream", "*/*")) },
                    enabled = etat != EtatLangage.IMPORT_EN_COURS,
                ) { Text("Importer un modèle (.gguf)") }
            }
            Text(
                "Le plus léger, recommandé : « Qwen3-0.6B-Q4_0.gguf » (429 Mo, licence Apache 2.0), dépôt " +
                    "ggml-org/Qwen3-0.6B-GGUF sur huggingface.co : téléchargez-le avec le navigateur du téléphone, " +
                    "puis importez-le ici. Facultatif : sans modèle, les commandes restent comprises par règles. " +
                    "Toute commande venue du modèle qui modifie vos données vous est redemandée.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun libelle(etat: EtatLangage): String =
    when (etat) {
        EtatLangage.ABSENT -> "Aucun modèle importé."
        EtatLangage.IMPORT_EN_COURS -> "Import en cours…"
        EtatLangage.PRET -> "Modèle importé (chargé au premier usage)."
        EtatLangage.FICHIER_INVALIDE -> "Ce fichier n'est pas un modèle GGUF. Il a été supprimé."
        EtatLangage.IMPORT_IMPOSSIBLE -> "Import impossible (lecture ou espace insuffisant)."
    }
