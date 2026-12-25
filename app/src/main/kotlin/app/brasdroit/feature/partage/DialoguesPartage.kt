package app.brasdroit.feature.partage

import android.content.ActivityNotFoundException
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.brasdroit.domain.partage.Messages
import app.brasdroit.domain.partage.PhrasesPartage
import app.brasdroit.ui.theme.Espaces

private const val TROP = "Vous avez déjà trop de personnes : retirez-en une d'abord."

/** « Ajouter une personne » : mon nom, le sien, puis WhatsApp s'ouvre avec le message déjà écrit. */
@Composable
fun DialogueInviter(
    vm: PartageViewModel,
    onFermer: () -> Unit,
) {
    val contexte = LocalContext.current
    var moi by remember { mutableStateOf(vm.monNom) }
    var nom by remember { mutableStateOf("") }
    var erreur by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text("Ajouter une personne") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Espaces.s),
            ) {
                Champ("Nom de la personne", nom) { nom = it }
                Champ("Votre nom, qu'elle verra", moi) { moi = it }
                Text(
                    "WhatsApp s'ouvre avec un message et un code. Choisissez la personne et envoyez. " +
                        "Le code n'expire pas et sert une seule fois : ne l'envoyez qu'à elle.",
                    style = MaterialTheme.typography.bodySmall,
                )
                erreur?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(
                enabled = nom.isNotBlank() && moi.isNotBlank(),
                onClick = {
                    vm.inviter(moi, nom) { code ->
                        erreur = if (code == null) TROP else envoyer(contexte, code)
                        if (erreur == null) onFermer()
                    }
                },
            ) { Text("Envoyer le code") }
        },
        dismissButton = { TextButton(onClick = onFermer) { Text("Annuler") } },
    )
}

/** « J'ai reçu un code » : copier le message dans WhatsApp, puis un seul bouton. */
@Composable
fun DialogueCode(
    vm: PartageViewModel,
    onFermer: () -> Unit,
) {
    val contexte = LocalContext.current
    var moi by remember { mutableStateOf(vm.monNom) }
    var texte by remember { mutableStateOf("") }
    var erreur by remember { mutableStateOf<String?>(null) }

    fun entrer(t: String) =
        vm.entrer(moi, t) {
            erreur = it
            if (it == null) onFermer()
        }
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text("J'ai reçu un code") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Espaces.s),
            ) {
                Champ("Votre nom, que la personne verra", moi) { moi = it }
                Text(
                    "Dans WhatsApp, copiez le message reçu (appui long, Copier), puis touchez « Coller le code ».",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(
                    enabled = moi.isNotBlank(),
                    onClick = { entrer(presse(contexte)) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Coller le code") }
                Champ("Ou écrivez-le ici", texte) { texte = it }
                erreur?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(enabled = moi.isNotBlank() && texte.isNotBlank(), onClick = { entrer(texte) }) { Text("Valider") }
        },
        dismissButton = { TextButton(onClick = onFermer) { Text("Annuler") } },
    )
}

/** À qui confier cette tâche ? */
@Composable
fun ChoixPersonne(
    tacheId: Long,
    personnes: List<Personne>,
    vm: PartageViewModel,
    onFermer: () -> Unit,
) {
    var erreur by remember { mutableStateOf<String?>(null) }
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text("Confier à") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Espaces.s),
            ) {
                personnes.forEach { p ->
                    OutlinedButton(
                        onClick = {
                            vm.confier(tacheId, p.id) {
                                erreur = it
                                if (it == null) onFermer()
                            }
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(p.nom) }
                }
                Text(
                    "La tâche reste aussi dans votre liste, avec vos rappels. " +
                        "Vous serez prévenu quand elle sera faite.",
                    style = MaterialTheme.typography.bodySmall,
                )
                erreur?.let { Text(it, color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {},
        dismissButton = { TextButton(onClick = onFermer) { Text("Annuler") } },
    )
}

@Composable
internal fun Champ(
    libelle: String,
    valeur: String,
    onValeur: (String) -> Unit,
) {
    OutlinedTextField(
        value = valeur,
        onValueChange = onValeur,
        label = { Text(libelle) },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
    )
}

/**
 * Ouvre WhatsApp avec le message ; l'utilisateur choisit la personne et envoie lui-même. Le code ne passe pas par un
 * lien wa.me, qui l'écrirait dans une adresse web. Sans WhatsApp, Android propose les autres messageries.
 */
internal fun envoyer(
    contexte: Context,
    code: String,
): String? {
    val message = PhrasesPartage.invitation(code)
    val envoi = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message)
    val essais =
        listOf(
            Intent(envoi).setPackage("com.whatsapp"),
            Intent(envoi).setPackage("com.whatsapp.w4b"),
            Intent.createChooser(envoi, "Envoyer le code"),
        )
    val parti =
        essais.any {
            try {
                contexte.startActivity(it)
                true
            } catch (_: ActivityNotFoundException) {
                false
            }
        }
    return if (parti) null else "Aucune messagerie trouvée sur ce téléphone."
}

private fun presse(contexte: Context): String =
    contexte
        .getSystemService(ClipboardManager::class.java)
        ?.primaryClip
        ?.takeIf { it.itemCount > 0 }
        ?.getItemAt(0)
        ?.coerceToText(contexte)
        ?.toString()
        ?.take(Messages.TITRE_MAX)
        .orEmpty()
