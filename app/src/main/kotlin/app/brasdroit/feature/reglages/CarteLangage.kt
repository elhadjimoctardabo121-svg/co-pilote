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
    val progression by vm.progression.collectAsStateWithLifecycle()
    val choisir =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let(vm::importer) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text(
                "Compréhension du langage libre (expérimental)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(libelle(etat, progression), style = MaterialTheme.typography.bodyLarge)
            empreinte?.let {
                Text("SHA-256 du fichier : $it", style = MaterialTheme.typography.bodySmall)
                Text("Comparez-la à celle de la page officielle du modèle.", style = MaterialTheme.typography.bodySmall)
            }
            if (etat == EtatLangage.PRET) {
                OutlinedButton(onClick = vm::supprimer) { Text("Supprimer le modèle") }
            } else {
                val libre = etat != EtatLangage.IMPORT_EN_COURS && etat != EtatLangage.TELECHARGEMENT
                Button(onClick = vm::telecharger, enabled = libre) { Text("Télécharger le modèle (1,28 Go)") }
                OutlinedButton(
                    onClick = { choisir.launch(arrayOf("application/octet-stream", "*/*")) },
                    enabled = libre,
                ) { Text("Importer un fichier (.gguf)") }
            }
            Text(
                "Modèle retenu : « Qwen3-1.7B-Q4_K_M » (1,28 Go, licence Apache 2.0, dépôt ggml-org/Qwen3-1.7B-GGUF " +
                    "sur huggingface.co). Le téléchargement part de ce bouton seulement, en Wi-Fi de préférence : " +
                    "gardez l'application ouverte. Le fichier est vérifié (SHA-256) avant d'être adopté, et rien " +
                    "de vous n'est envoyé. Il peut mettre plusieurs dizaines de secondes à répondre ; au-delà de " +
                    "45 s, l'application abandonne. Facultatif : sans modèle, les règles comprennent " +
                    "déjà l'essentiel. " +
                    "Toute commande venue du modèle qui modifie vos données vous est redemandée.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun libelle(
    etat: EtatLangage,
    progression: Int,
): String =
    when (etat) {
        EtatLangage.ABSENT -> "Aucun modèle importé."
        EtatLangage.TELECHARGEMENT -> "Téléchargement : $progression %…"
        EtatLangage.TELECHARGEMENT_IMPOSSIBLE ->
            "Téléchargement impossible (réseau ou espace insuffisant). Rien n'a été modifié."
        EtatLangage.IMPORT_EN_COURS -> "Import en cours…"
        EtatLangage.PRET -> "Modèle installé (chargé au premier usage)."
        EtatLangage.FICHIER_INVALIDE -> "Ce fichier n'est pas le bon modèle. Il a été supprimé."
        EtatLangage.IMPORT_IMPOSSIBLE -> "Import impossible (lecture ou espace insuffisant)."
    }

/** Proposition à la mise en route (accueil), tant que le modèle manque et que « plus tard » n'est pas choisi. */
@Composable
fun CarteMiseEnRoute(vm: LangageViewModel = hiltViewModel()) {
    val etat by vm.etat.collectAsStateWithLifecycle()
    val reporte by vm.reporte.collectAsStateWithLifecycle()
    val progression by vm.progression.collectAsStateWithLifecycle()
    if (etat == EtatLangage.PRET || (reporte && etat == EtatLangage.ABSENT)) return
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Mise en route", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Pour comprendre aussi les phrases libres, CO-PILOTE peut installer un petit modèle de langage " +
                    "(1,28 Go, facultatif). Wi-Fi conseillé, application ouverte pendant le téléchargement.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(libelle(etat, progression), style = MaterialTheme.typography.bodyMedium)
            val libre = etat != EtatLangage.TELECHARGEMENT && etat != EtatLangage.IMPORT_EN_COURS
            if (libre) {
                Button(onClick = vm::telecharger) { Text("Télécharger le modèle") }
                OutlinedButton(onClick = vm::reporter) { Text("Plus tard") }
            }
        }
    }
}
