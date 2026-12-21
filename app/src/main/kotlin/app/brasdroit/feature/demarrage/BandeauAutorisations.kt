package app.brasdroit.feature.demarrage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.brasdroit.ui.theme.Espaces

/**
 * Relu à chaque ouverture : si une autorisation a été retirée (mise à jour du système, nettoyeur de batterie…),
 * un bandeau discret le dit, avec un bouton qui rouvre l'assistant. Rien n'apparaît quand tout est accordé.
 */
@Composable
fun BandeauAutorisations() {
    val contexte = LocalContext.current
    var etat by remember { mutableStateOf(EtatAutorisations.lire(contexte)) }
    var assistant by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        etat = EtatAutorisations.lire(contexte)
        onPauseOrDispose {}
    }
    if (assistant) {
        AssistantAutorisations(onFermer = {
            assistant = false
            etat = EtatAutorisations.lire(contexte)
        })
    }
    if (etat.complet) return
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(
            modifier = Modifier.padding(horizontal = Espaces.m, vertical = Espaces.s),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(Espaces.s),
        ) {
            Text(
                "Rappels en risque : ${etat.manques.joinToString(", ")}.",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            TextButton(onClick = { assistant = true }) { Text("Corriger") }
        }
    }
}

/** Dans Réglages : l'assistant reste consultable à tout moment. */
@Composable
fun CarteAutorisations() {
    var assistant by remember { mutableStateOf(false) }
    if (assistant) AssistantAutorisations(onFermer = { assistant = false })
    Card {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Autorisations du téléphone", style = MaterialTheme.typography.titleMedium)
            Text(
                "Notifications, alarmes exactes, batterie et démarrage automatique : ce qu'il faut pour que vos " +
                    "rappels sonnent, application fermée.",
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedButton(onClick = { assistant = true }) { Text("Ouvrir l'assistant") }
        }
    }
}

/**
 * En tête des Réglages (modèle A) : beige « Rappels prêts à sonner » quand Android confirme tout, sinon un cadre
 * orangé qui dit ce qui manque. Toucher ouvre l'assistant.
 */
@Composable
fun BandeauRappelsPrets() {
    val contexte = LocalContext.current
    var etat by remember { mutableStateOf(EtatAutorisations.lire(contexte)) }
    var assistant by remember { mutableStateOf(false) }
    LifecycleResumeEffect(Unit) {
        etat = EtatAutorisations.lire(contexte)
        onPauseOrDispose {}
    }
    if (assistant) {
        AssistantAutorisations(onFermer = {
            assistant = false
            etat = EtatAutorisations.lire(contexte)
        })
    }
    val pret = etat.complet
    Surface(
        onClick = { assistant = true },
        shape =
            androidx.compose.foundation.shape
                .RoundedCornerShape(18.dp),
        color = if (pret) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface,
        border = if (pret) null else BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
            Text(
                if (pret) "✓ Rappels prêts à sonner" else "Rappels en risque",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )
            Text(
                if (pret) {
                    "Notifications, alarmes exactes et batterie accordées."
                } else {
                    "À corriger : ${etat.manques.joinToString(
                        ", ",
                    )}."
                },
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}
