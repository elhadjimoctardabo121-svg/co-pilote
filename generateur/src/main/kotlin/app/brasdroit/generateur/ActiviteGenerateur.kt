package app.brasdroit.generateur

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import app.brasdroit.domain.abonnement.Formule
import app.brasdroit.domain.abonnement.Identifiant
import app.brasdroit.domain.abonnement.MessagesAbonnement
import app.brasdroit.ui.theme.BrasDroitTheme
import app.brasdroit.ui.theme.Espaces
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/**
 * CO-PILOTE Vendeur : coller la demande du client, vérifier le paiement dans Wave ou Orange Money, produire le code,
 * l'envoyer par WhatsApp (envoi fait par le vendeur lui-même) ; chaque code est inscrit au registre.
 */
class ActiviteGenerateur : ComponentActivity() {
    override fun onCreate(etat: Bundle?) {
        super.onCreate(etat)
        enableEdgeToEdge()
        val partage = intent?.takeIf { it.action == Intent.ACTION_SEND }?.getStringExtra(Intent.EXTRA_TEXT).orEmpty()
        val registre = Registre(this)
        setContent {
            BrasDroitTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    Ecran(registre, partage)
                }
            }
        }
    }
}

/** Ce que le vendeur saisit pour une vente. */
private data class Saisie(
    val identifiant: String = "",
    val formule: Formule? = null,
    val client: String = "",
    val reference: String = "",
    val verifie: Boolean = false,
)

@Composable
private fun Ecran(
    registre: Registre,
    partage: String,
) {
    var saisie by remember { mutableStateOf(depuisMessage(partage)) }
    var resultat by remember { mutableStateOf<Pair<Formule, String>?>(null) }
    var ventes by remember { mutableStateOf(registre.lire()) }
    var erreur by remember { mutableStateOf<String?>(null) }
    Column(
        modifier = Modifier.safeDrawingPadding().verticalScroll(rememberScrollState()).padding(Espaces.l),
        verticalArrangement = Arrangement.spacedBy(Espaces.l),
    ) {
        Text("CO-PILOTE Vendeur", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
        if (!Fabrique.prete) {
            Text(
                "Clé privée absente : ce générateur ne peut pas faire de codes.",
                color = MaterialTheme.colorScheme.error,
            )
        }
        Formulaire(saisie, {
            saisie = it
            resultat = null
            erreur = null
        })
        Button(
            onClick = {
                val fait = generer(saisie, registre, ventes)
                if (fait == null) {
                    erreur = "Code impossible : la clé de ce générateur ne correspond pas à celle de CO-PILOTE."
                } else {
                    ventes = registre.lire()
                    resultat = fait
                }
            },
            enabled = Fabrique.prete && pret(saisie),
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Générer le code") }
        erreur?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        resultat?.let { (f, code) -> Resultat(f, code, saisie.client) }
        ListeRegistre(ventes, registre)
    }
}

/** Produit le code et l'inscrit au registre ; `null` si la clé ne correspond pas à celle de CO-PILOTE. */
private fun generer(
    s: Saisie,
    registre: Registre,
    ventes: List<Vente>,
): Pair<Formule, String>? {
    val f = s.formule ?: return null
    val (contenu, code) = Fabrique.code(s.identifiant, f, ventes.map { it.numero }.toSet()) ?: return null
    registre.ajouter(Vente(LocalDateTime.now(), contenu.identifiant, f, s.client, s.reference, contenu.numero))
    return f to code
}

private fun pret(s: Saisie) = Identifiant.normaliser(s.identifiant) != null && s.formule != null && s.verifie

private fun depuisMessage(texte: String): Saisie {
    val lue = MessagesAbonnement.lire(texte)
    return Saisie(lue.identifiant.orEmpty(), lue.formule, reference = lue.reference.orEmpty())
}

@Composable
private fun Formulaire(
    s: Saisie,
    changer: (Saisie) -> Unit,
) {
    val contexte = LocalContext.current
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            OutlinedButton(onClick = { changer(depuisMessage(presse(contexte)).copy(client = s.client)) }) {
                Text("Coller la demande du client")
            }
            OutlinedTextField(
                value = s.identifiant,
                onValueChange = { changer(s.copy(identifiant = it)) },
                label = { Text("Identifiant du téléphone (ex. K7F2-9QXM)") },
                isError = s.identifiant.isNotBlank() && Identifiant.normaliser(s.identifiant) == null,
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
                Formule.entries.forEach { f ->
                    FilterChip(
                        selected = s.formule == f,
                        onClick = { changer(s.copy(formule = f)) },
                        label = { Text("${f.libelle}\n${f.prix}") },
                    )
                }
            }
            OutlinedTextField(
                value = s.client,
                onValueChange = { changer(s.copy(client = it)) },
                label = { Text("WhatsApp du client (ex. 221771234567), facultatif") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = s.reference,
                onValueChange = { changer(s.copy(reference = it)) },
                label = { Text("Référence du paiement") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(checked = s.verifie, onCheckedChange = { changer(s.copy(verifie = it)) })
                Text(
                    "J'ai vu ce paiement dans mon application Wave ou Orange Money (pas sur une capture d'écran).",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun Resultat(
    f: Formule,
    code: String,
    client: String,
) {
    val contexte = LocalContext.current
    val message = MessagesAbonnement.reponse(f, code)
    var erreur by remember { mutableStateOf<String?>(null) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Code prêt (${f.libelle})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(code, style = MaterialTheme.typography.bodySmall)
            Button(onClick = { erreur = envoyer(contexte, message, client) }, modifier = Modifier.fillMaxWidth()) {
                Text("Envoyer par WhatsApp")
            }
            OutlinedButton(onClick = { copier(contexte, message) }, modifier = Modifier.fillMaxWidth()) {
                Text("Copier le message")
            }
            erreur?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        }
    }
}

@Composable
private fun ListeRegistre(
    ventes: List<Vente>,
    registre: Registre,
) {
    val contexte = LocalContext.current
    val format = remember { DateTimeFormatter.ofPattern("dd/MM HH:mm") }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Registre · ${ventes.size} code(s) · ${ventes.sumOf { it.formule.prixFcfa }} FCFA",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(onClick = { exporter(contexte, registre.csv()) }) { Text("Exporter") }
        }
        ventes.take(AFFICHEES).forEach { v ->
            Text(
                "${v.quand.format(format)} · ${v.identifiant} · ${v.formule.libelle} · ${v.client.ifBlank { "—" }}",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private const val AFFICHEES = 50

/** WhatsApp vers le numéro du client s'il est donné, sinon le menu « Partager » (WhatsApp ou WhatsApp Business). */
private fun envoyer(
    contexte: Context,
    message: String,
    client: String,
): String? {
    val numero = client.filter { it.isDigit() }
    val intention =
        if (numero.isNotEmpty()) {
            Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$numero?text=${Uri.encode(message)}"))
        } else {
            Intent.createChooser(
                Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, message),
                null,
            )
        }
    return try {
        contexte.startActivity(intention)
        null
    } catch (_: ActivityNotFoundException) {
        "WhatsApp est introuvable : copiez le message."
    }
}

private fun exporter(
    contexte: Context,
    csv: String,
) {
    val envoi =
        Intent(Intent.ACTION_SEND)
            .setType("text/plain")
            .putExtra(Intent.EXTRA_SUBJECT, "Registre CO-PILOTE")
            .putExtra(Intent.EXTRA_TEXT, csv)
    contexte.startActivity(Intent.createChooser(envoi, "Exporter le registre"))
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
    contexte.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Code", texte))
}
