package app.brasdroit.feature.courriels

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.domain.courriel.Proposition
import app.brasdroit.domain.planning.Phrases
import app.brasdroit.gmail.EtatGmail
import app.brasdroit.ui.theme.Espaces
import java.time.ZoneId

private val ZONE: ZoneId = ZoneId.of("Africa/Dakar")

@Composable
fun CarteCourriels(viewModel: CourrielsViewModel = hiltViewModel()) {
    val statut by viewModel.statut.collectAsStateWithLifecycle()
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val lanceur =
        rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { r ->
            viewModel.apresConnexion(r.data)
        }
    var avertir by remember { mutableStateOf(false) }
    if (avertir) {
        AvantGoogle(onContinuer = {
            avertir = false
            lanceur.launch(viewModel.intentionConnexion())
        }, onAnnuler = { avertir = false })
    }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text(
                "E-mails (Gmail, lecture seule)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            if (app.brasdroit.BuildConfig.LECTURE_NOTIFICATIONS) SectionNotifications(viewModel)
            val notifications by viewModel.notifications.collectAsStateWithLifecycle()
            when (statut) {
                EtatGmail.NON_CONFIGURE -> if (notifications) Analyse(etat, viewModel)
                EtatGmail.DECONNECTE -> {
                    Text(
                        "Je lis seulement l'expéditeur, l'objet et le début de vos 20 derniers e-mails, sur " +
                            "demande, pour proposer des tâches. Rien n'est créé sans votre accord.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Button(onClick = { avertir = true }) { Text("Connecter Gmail") }
                    if (notifications) Analyse(etat, viewModel)
                }
                EtatGmail.CONNECTE -> Connecte(etat, viewModel) { avertir = true }
            }
            etat.message?.let { Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) }
        }
    }
}

@Composable
private fun Connecte(
    etat: EtatCourriels,
    vm: CourrielsViewModel,
    ajouterCompte: () -> Unit,
) {
    val comptes by vm.comptes.collectAsStateWithLifecycle()
    comptes.forEach { compte ->
        Row(
            horizontalArrangement = Arrangement.spacedBy(Espaces.s),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(compte, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
            OutlinedButton(onClick = { vm.retirer(compte) }) { Text("Retirer") }
        }
    }
    OutlinedButton(onClick = ajouterCompte) { Text("Ajouter un compte") }
    Analyse(etat, vm)
}

/** « Analyser mes e-mails » et les tâches proposées, quelle que soit la source (notifications ou compte). */
@Composable
private fun Analyse(
    etat: EtatCourriels,
    vm: CourrielsViewModel,
) {
    Button(onClick = vm::analyser, enabled = !etat.enCours) {
        Text(if (etat.enCours) "Analyse…" else "Analyser mes e-mails")
    }
    if (etat.analyseFaite && etat.propositions.isEmpty()) {
        Text("Aucun e-mail ne demande d'action.", style = MaterialTheme.typography.bodyMedium)
    }
    etat.propositions.forEach { p -> LigneProposition(p, vm) }
}

@Composable
private fun LigneProposition(
    p: Proposition,
    vm: CourrielsViewModel,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
        Text(p.titre, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
        Text("De : ${p.expediteur}", style = MaterialTheme.typography.bodySmall)
        Text(
            "${p.motif} · importance ${p.importance}/5 · " +
                (
                    p.echeance?.let { "échéance ${Phrases.heure(it, ZONE)} le ${it.atZone(ZONE).toLocalDate()}" }
                        ?: "sans date"
                ),
            style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Button(onClick = { vm.ajouter(p) }) { Text("Ajouter à mes tâches") }
            TextButton(onClick = { vm.ignorer(p) }) { Text("Ignorer") }
        }
    }
}
