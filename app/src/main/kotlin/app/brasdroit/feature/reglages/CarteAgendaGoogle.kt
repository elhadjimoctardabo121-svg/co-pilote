package app.brasdroit.feature.reglages

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.data.agenda.AgendaDuCompte
import app.brasdroit.ui.theme.Espaces

/**
 * « Mes comptes » : chaque compte Google du téléphone avec sa couleur ; chaque agenda s'affiche ou se masque ;
 * le bouton rond choisit l'agenda par défaut de l'enregistreur et de la voix.
 */
@Composable
fun CarteAgendaGoogle(vm: AgendaGoogleViewModel = hiltViewModel()) {
    val tous by vm.tous.collectAsStateWithLifecycle()
    val masques by vm.masques.collectAsStateWithLifecycle()
    val choisi by vm.choisi.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.actualiser() }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Mes comptes", style = MaterialTheme.typography.titleMedium)
            if (tous.isEmpty()) {
                Text(
                    "Aucun agenda lisible : autorisez l'agenda depuis l'écran Aujourd'hui. Sans cela, les événements " +
                        "restent dans CO-PILOTE.",
                    style = MaterialTheme.typography.bodyMedium,
                )
            } else {
                Text(
                    "Les comptes Google ajoutés au téléphone sont synchronisés par Android (seulement en ligne). " +
                        "L'interrupteur affiche ou masque un agenda ; le bouton rond choisit l'agenda par défaut.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                tous.groupBy { it.compte }.forEach { (compte, agendas) ->
                    Compte(compte, agendas, masques, choisi, vm)
                }
            }
            AjouterCompte()
        }
    }
}

@Composable
private fun Compte(
    compte: String,
    agendas: List<AgendaDuCompte>,
    masques: Set<Long>,
    choisi: Long?,
    vm: AgendaGoogleViewModel,
) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
        Box(Modifier.size(14.dp).background(Color(agendas.first().couleur), CircleShape))
        Text(compte, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    }
    agendas.forEach { a ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            RadioButton(
                selected = a.id == choisi,
                enabled = a.inscriptible,
                onClick = { vm.choisir(a.id) },
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(a.nom, style = MaterialTheme.typography.bodyLarge)
                if (!a.inscriptible) Text("lecture seule", style = MaterialTheme.typography.bodySmall)
            }
            Switch(checked = a.id !in masques, onCheckedChange = { vm.afficher(a.id, it) })
        }
    }
}

/** Les comptes Google se gèrent dans les réglages d'Android : aucune autorisation Google de plus pour CO-PILOTE. */
@Composable
private fun AjouterCompte() {
    val contexte = LocalContext.current
    OutlinedButton(onClick = {
        val ajout = Intent(Settings.ACTION_ADD_ACCOUNT).putExtra(Settings.EXTRA_ACCOUNT_TYPES, arrayOf("com.google"))
        try {
            contexte.startActivity(ajout.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (e: ActivityNotFoundException) {
            Log.i("MesComptes", "Ajout de compte indisponible : ${e.message}")
            contexte.startActivity(Intent(Settings.ACTION_SYNC_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }) { Text("Ajouter un compte Google") }
}
