package app.brasdroit.feature.partage

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.brasdroit.domain.partage.EtatLien
import app.brasdroit.domain.partage.Partage
import app.brasdroit.domain.partage.PhrasesPartage
import app.brasdroit.domain.partage.Sens
import app.brasdroit.domain.planning.Parametres
import app.brasdroit.feature.commun.SectionFiche
import app.brasdroit.feature.taches.FicheTache
import app.brasdroit.partage.NotificationsPartage
import app.brasdroit.ui.theme.Espaces

/** Tout ce qu'on s'est confié avec une personne ; changer son nom, lui confier une tâche, la retirer. */
@Composable
fun FichePersonne(
    personne: Personne,
    vm: PartageViewModel,
    onFermer: () -> Unit,
) {
    var retirer by remember { mutableStateOf(false) }
    val (confiees, recues) = personne.partages.partition { it.sens == Sens.ENVOYEE }
    Dialog(onDismissRequest = onFermer, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(Espaces.l),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        personne.nom,
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onFermer) { Text("Fermer") }
                }
                Text(personne.resume, style = MaterialTheme.typography.bodyMedium)
                Actions(personne, vm)
                if (confiees.isNotEmpty()) {
                    SectionFiche("Confiées à ${personne.nom}") { Liste(confiees) { vm.reprendre(it) } }
                }
                if (recues.isNotEmpty()) SectionFiche("Reçues de ${personne.nom}") { Liste(recues, null) }
                Nom(personne, vm)
                OutlinedButton(onClick = { retirer = true }, modifier = Modifier.fillMaxWidth()) {
                    Text("Retirer cette personne", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (retirer) {
        ConfirmerRetrait(personne.nom, { retirer = false }) {
            vm.retirer(personne.id)
            onFermer()
        }
    }
}

@Composable
private fun Actions(
    personne: Personne,
    vm: PartageViewModel,
) {
    val contexte = LocalContext.current
    var nouvelle by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    when (personne.etat) {
        EtatLien.ACTIF ->
            Button(onClick = { if (vm.peutConfier()) nouvelle = true }, modifier = Modifier.fillMaxWidth()) {
                Text("Confier une nouvelle tâche")
            }
        EtatLien.INVITATION ->
            OutlinedButton(
                onClick = { vm.code(personne.id) { code -> message = code?.let { envoyer(contexte, it) } } },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Renvoyer le même code") }
        EtatLien.ATTENTE ->
            Text(
                "L'autre téléphone répondra dès qu'il aura du réseau, en général en une ou deux minutes.",
                style = MaterialTheme.typography.bodySmall,
            )
    }
    message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
    if (nouvelle) {
        FicheTache(null, Parametres().zone, { c -> vm.creerEtConfier(c, personne.id) { message = it } }) {
            nouvelle = false
        }
    }
}

@Composable
private fun Liste(
    partages: List<Partage>,
    onReprendre: ((Long) -> Unit)?,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Espaces.m)) {
        partages.forEach { p ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(p.contenu.titre, style = MaterialTheme.typography.titleSmall)
                    Text(
                        "${PhrasesPartage.etat(p)} · ${NotificationsPartage.quand(p)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.secondary,
                    )
                }
                if (onReprendre != null && p.etat.ouvert) {
                    TextButton(onClick = { onReprendre(p.id) }) { Text("Reprendre") }
                }
            }
        }
    }
}

@Composable
private fun Nom(
    personne: Personne,
    vm: PartageViewModel,
) {
    var nom by remember(personne.nom) { mutableStateOf(personne.nom) }
    SectionFiche("Nom affiché sur votre téléphone") {
        Champ("Nom", nom) { nom = it }
        if (nom.isNotBlank() && nom.trim() != personne.nom) {
            OutlinedButton(onClick = { vm.renommer(personne.id, nom) }) { Text("Changer le nom") }
        }
    }
}

@Composable
private fun ConfirmerRetrait(
    nom: String,
    onNon: () -> Unit,
    onOui: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onNon,
        title = { Text("Retirer $nom ?") },
        text = {
            Text(
                "Vous ne pourrez plus vous confier de tâches. Celles déjà acceptées restent sur chaque téléphone. " +
                    "Pour vous lier de nouveau, il faudra envoyer un nouveau code.",
            )
        },
        confirmButton = { TextButton(onClick = onOui) { Text("Retirer") } },
        dismissButton = { TextButton(onClick = onNon) { Text("Annuler") } },
    )
}
