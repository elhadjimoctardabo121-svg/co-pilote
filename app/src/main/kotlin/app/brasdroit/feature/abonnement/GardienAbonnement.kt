package app.brasdroit.feature.abonnement

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.abonnement.FonctionReservee
import app.brasdroit.domain.abonnement.Formule
import app.brasdroit.domain.abonnement.Licence
import app.brasdroit.feature.reglages.FenetreReglage
import app.brasdroit.feature.reglages.LigneReglage
import app.brasdroit.ui.theme.Espaces

/** L'écran Abonnement en plein écran, comme un réglage ouvert. */
@Composable
fun FenetreAbonnement(onFermer: () -> Unit) {
    FenetreReglage(LigneReglage("Abonnement", "") { CarteAbonnement() }, onFermer)
}

/** Quand une fonction réservée est demandée hors abonnement : explique, et propose de s'abonner. */
@Composable
fun GardienAbonnement(vm: AbonnementViewModel = hiltViewModel()) {
    var demandee by remember { mutableStateOf<FonctionReservee?>(null) }
    var ouverte by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { vm.requis.collect { demandee = it } }
    demandee?.let { f ->
        AlertDialog(
            onDismissRequest = { demandee = null },
            title = { Text("Réservé aux abonnés") },
            text = {
                Text(
                    "${f.libelle} fait partie de l'abonnement CO-PILOTE (${Formule.MOIS.prix} par mois). " +
                        "Vos données, l'agenda, les tâches, les notes et les rappels restent accessibles.",
                )
            },
            confirmButton = {
                Button(onClick = {
                    demandee = null
                    ouverte = true
                }) { Text("S'abonner") }
            },
            dismissButton = { TextButton(onClick = { demandee = null }) { Text("Plus tard") } },
        )
    }
    if (ouverte) FenetreAbonnement { ouverte = false }
}

/** Sur Aujourd'hui : 3 jours avant la fin, pendant la grâce et après, un bandeau « Renouveler ». */
@Composable
fun BandeauAbonnement(vm: AbonnementViewModel = hiltViewModel()) {
    val etat by vm.etat.collectAsStateWithLifecycle()
    var ouverte by remember { mutableStateOf(false) }
    if (!Licence.aRenouveler(etat)) return
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text(
                "Abonnement : ${resume(etat)}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
            )
            Button(onClick = { ouverte = true }, modifier = Modifier.fillMaxWidth()) { Text("Renouveler") }
        }
    }
    if (ouverte) FenetreAbonnement { ouverte = false }
}
