package app.brasdroit.feature.abonnement

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.abonnement.AbonnementDepot
import app.brasdroit.abonnement.FonctionReservee
import app.brasdroit.domain.abonnement.EtatLicence
import app.brasdroit.domain.abonnement.Formule
import app.brasdroit.feature.commun.Pastilles
import app.brasdroit.ui.theme.Espaces

/** Phrase courte de l'état, pour la ligne des Réglages et le bandeau. */
fun resume(e: EtatLicence): String =
    when (e) {
        is EtatLicence.Essai -> "essai, ${jours(e.joursRestants)}"
        is EtatLicence.Abonne -> "jusqu'au ${AbonnementDepot.dateLisible(e.fin)}"
        is EtatLicence.Grace -> "terminé, ${jours(e.joursRestants)} de grâce"
        is EtatLicence.Termine -> "terminé"
    }

private fun jours(n: Long) = if (n <= 1) "$n jour" else "$n jours"

private fun detail(e: EtatLicence): String =
    when (e) {
        is EtatLicence.Essai ->
            "Essai gratuit : ${jours(e.joursRestants)} restants, jusqu'au ${AbonnementDepot.dateLisible(e.fin)} inclus."
        is EtatLicence.Abonne -> "Abonné jusqu'au ${AbonnementDepot.dateLisible(e.fin)} inclus. Merci !"
        is EtatLicence.Grace ->
            "Votre abonnement est terminé. Les fonctions réservées restent ouvertes encore ${jours(e.joursRestants)}."
        is EtatLicence.Termine ->
            "Abonnement terminé : les fonctions réservées sont fermées. Vos données, l'agenda, les tâches, " +
                "les notes et les rappels restent accessibles."
    }

/** Tout l'abonnement sur une carte : état, identifiant, formule, paiement, demande du code, activation. */
@Composable
fun CarteAbonnement(vm: AbonnementViewModel = hiltViewModel()) {
    val etat by vm.etat.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) { vm.rafraichir() }
    Column(verticalArrangement = Arrangement.spacedBy(Espaces.l)) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
                Text(detail(etat), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Text(
                    "Réservé aux abonnés : " + FonctionReservee.entries.joinToString(", ") { it.libelle.lowercase() } +
                        ". Le reste est gratuit.",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Identifiant(vm.identifiant)
            }
        }
        Demande(vm)
        Activation(vm)
    }
}

@Composable
private fun Identifiant(id: String) {
    val contexte = LocalContext.current
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
        Text(
            "Identifiant de ce téléphone : $id",
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(onClick = { copier(contexte, id) }) { Text("Copier") }
    }
}

@Composable
private fun Demande(vm: AbonnementViewModel) {
    val contexte = LocalContext.current
    var formule by remember { mutableStateOf(Formule.MOIS) }
    var reference by remember { mutableStateOf("") }
    var erreur by remember { mutableStateOf<String?>(null) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("1. Choisissez la formule", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Pastilles(Formule.entries, formule, { "${it.libelle} · ${it.prix}" }, { formule = it })
            if (!vm.ouvert) {
                Text("Le paiement n'est pas encore ouvert.", style = MaterialTheme.typography.bodyMedium)
                return@Column
            }
            Text("2. Payez", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                "Envoyez ${formule.prix} au ${vm.paiement} avec Wave ou Orange Money.",
                style = MaterialTheme.typography.bodyLarge,
            )
            OutlinedTextField(
                value = reference,
                onValueChange = { reference = it },
                label = { Text("Référence du paiement (facultatif)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("3. Demandez votre code", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Button(
                onClick = {
                    erreur =
                        try {
                            contexte.startActivity(vm.demande(formule, reference))
                            null
                        } catch (_: ActivityNotFoundException) {
                            "WhatsApp est introuvable sur ce téléphone."
                        }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("J'ai payé : demander mon code sur WhatsApp") }
            Text(
                "Le message est déjà écrit : vérifiez-le, puis envoyez-le. Vous recevrez votre code en réponse.",
                style = MaterialTheme.typography.bodySmall,
            )
            erreur?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun Activation(vm: AbonnementViewModel) {
    val contexte = LocalContext.current
    val message by vm.message.collectAsStateWithLifecycle()
    var saisi by remember { mutableStateOf("") }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("4. Activez le code reçu", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                "Dans WhatsApp, copiez le message reçu (appui long, Copier), puis touchez « Coller le code ».",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = { vm.activer(presse(contexte)) }, modifier = Modifier.fillMaxWidth()) {
                Text("Coller le code")
            }
            OutlinedTextField(
                value = saisi,
                onValueChange = { saisi = it },
                label = { Text("Ou collez-le ici") },
                minLines = 2,
                modifier = Modifier.fillMaxWidth(),
            )
            if (saisi.isNotBlank()) {
                OutlinedButton(onClick = { vm.activer(saisi) }, modifier = Modifier.fillMaxWidth()) { Text("Activer") }
            }
            message?.let { (ok, phrase) ->
                Text(
                    phrase,
                    fontWeight = FontWeight.Bold,
                    color = if (ok) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}

private fun presse(contexte: Context): String =
    contexte
        .getSystemService(ClipboardManager::class.java)
        ?.primaryClip
        ?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.coerceToText(contexte)
        ?.toString()
        .orEmpty()

private fun copier(
    contexte: Context,
    texte: String,
) {
    contexte.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Identifiant", texte))
}
