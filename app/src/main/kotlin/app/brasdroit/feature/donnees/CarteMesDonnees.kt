package app.brasdroit.feature.donnees

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import app.brasdroit.ui.theme.Espaces

/** Où vont mes données, et la suppression complète. (L'export est la carte juste au-dessus.) */
@Composable
fun CarteMesDonnees(vm: SuppressionViewModel = hiltViewModel()) {
    var explication by remember { mutableStateOf(false) }
    var supprimer by remember { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Mes données", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            OutlinedButton(onClick = { explication = true }) { Text("Où vont mes données ?") }
            OutlinedButton(onClick = { supprimer = true }) { Text("Supprimer mes données") }
        }
    }
    if (explication) Explication { explication = false }
    if (supprimer) ConfirmerSuppression(onOui = vm::toutSupprimer, onNon = { supprimer = false })
}

@Composable
private fun Explication(onFermer: () -> Unit) {
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text("Où vont mes données ?") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Espaces.s),
            ) {
                Bloc(
                    "Restent sur le téléphone",
                    "Vos tâches, notes, réglages, les rendez-vous créés dans CO-PILOTE, la reconnaissance de la voix " +
                        "(faite sur le téléphone, par Android ou par Vosk ; " +
                        "le son n'est jamais enregistré ni envoyé) " +
                        "et le modèle de langage facultatif.",
                )
                Bloc(
                    "Vont chez Google",
                    "Les rendez-vous de vos agendas Google : c'est Android qui les synchronise avec vos comptes. " +
                        "Si vous reliez Gmail : lecture seule de vos e-mails, rien n'est envoyé ni modifié.",
                )
                Bloc(
                    "Vont à l'IA",
                    "Seulement pour la commande « aide » : la question « Que sais-tu faire ? », la liste des " +
                        "fonctions de CO-PILOTE et les thèmes de questions. " +
                        "Jamais votre agenda, vos tâches, vos notes ni vos e-mails. " +
                        "Sans réseau, l'aide est un texte fixe.",
                )
                Bloc(
                    "Tâches que vous confiez",
                    "Si vous confiez une tâche à une personne : son texte, sa date et votre nom partent chiffrés. " +
                        "Seuls vos deux téléphones peuvent les lire. Un serveur (Supabase, à Paris) garde " +
                        "l'enveloppe fermée jusqu'à sa réception, 30 jours au plus. Il voit qu'une enveloppe " +
                        "passe, et quand, avec l'adresse internet du téléphone, comme tout site. Pour vous prévenir " +
                        "vite, Google transmet un signal vide, sans la tâche ni les noms. Jamais vos autres " +
                        "tâches, vos notes ni votre agenda.",
                )
                Bloc(
                    "Personne d'autre",
                    "Pas de compte CO-PILOTE, pas de publicité, pas de statistiques d'usage. L'application reste " +
                        "protégée par le verrouillage de votre téléphone.",
                )
            }
        },
        confirmButton = { TextButton(onClick = onFermer) { Text("Fermer") } },
    )
}

@Composable
private fun Bloc(
    titre: String,
    texte: String,
) {
    Text(titre, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
    Text(texte, style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun ConfirmerSuppression(
    onOui: () -> Unit,
    onNon: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onNon,
        title = { Text("Supprimer toutes mes données ?") },
        text = {
            Text(
                "Tâches, notes, réglages, personnes liées, rappels et modèles téléchargés seront effacés de ce " +
                    "téléphone, et l'accès de CO-PILOTE à Gmail sera retiré chez Google. C'est définitif : " +
                    "exportez d'abord si besoin. Les rendez-vous de vos agendas Google ne sont pas touchés. " +
                    "L'application se fermera.",
            )
        },
        confirmButton = { TextButton(onClick = onOui) { Text("Tout supprimer") } },
        dismissButton = { TextButton(onClick = onNon) { Text("Annuler") } },
    )
}
