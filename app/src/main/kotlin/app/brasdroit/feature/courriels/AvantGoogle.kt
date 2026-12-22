package app.brasdroit.feature.courriels

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontWeight
import app.brasdroit.gmail.ResultatConnexion
import app.brasdroit.ui.theme.Espaces

/**
 * Tant que Google n'a pas validé CO-PILOTE (accès Gmail « restreint »), Google affiche une alerte rouge avant
 * l'autorisation. Beaucoup s'y arrêtent : on explique le chemin AVANT d'ouvrir Google.
 */
@Composable
fun AvantGoogle(
    onContinuer: () -> Unit,
    onAnnuler: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onAnnuler,
        title = { Text("Avant d'ouvrir Google") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
                Text(
                    "Choisissez votre compte. Google affichera ensuite une alerte : « Google n'a pas validé " +
                        "cette application ». C'est normal : la validation de CO-PILOTE par Google est en cours.",
                )
                Text("Pour continuer :", fontWeight = FontWeight.Bold)
                Text("1. Touchez « Paramètres avancés » (ou « Avancé »), en bas de l'alerte.")
                Text("2. Touchez « Accéder à CO-PILOTE (non sécurisé) ».")
                Text("3. Touchez « Continuer » pour autoriser la lecture seule de vos e-mails.")
                Text(
                    "CO-PILOTE ne fait que lire : il n'envoie, ne modifie et ne supprime aucun e-mail.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
        },
        confirmButton = { Button(onClick = onContinuer) { Text("Continuer vers Google") } },
        dismissButton = { TextButton(onClick = onAnnuler) { Text("Annuler") } },
    )
}

/** Ce qu'on dit après une tentative de connexion. */
object MessagesConnexion {
    private const val SANS_GMAIL = "L'agenda, les tâches, les notes et les rappels fonctionnent sans Gmail."

    fun apres(r: ResultatConnexion): String? =
        when (r) {
            ResultatConnexion.REUSSIE -> null
            ResultatConnexion.ANNULEE ->
                "Connexion interrompue. Si Google a affiché « Google n'a pas validé cette application », " +
                    "recommencez et touchez « Paramètres avancés », puis « Accéder à CO-PILOTE (non sécurisé) », " +
                    "puis « Continuer ». Si Google a dit que l'application a atteint sa limite d'utilisateurs, " +
                    "la connexion n'est pas possible pour l'instant. $SANS_GMAIL"
            ResultatConnexion.REFUSEE ->
                "Google a refusé l'accès : autorisation non accordée, ou limite de 100 utilisateurs atteinte " +
                    "tant que CO-PILOTE n'est pas validé par Google. Vous pouvez réessayer. $SANS_GMAIL"
            ResultatConnexion.ECHANGE_ECHOUE ->
                "Google a accepté, mais la dernière étape a échoué (réseau ?). Réessayez dans un instant."
        }
}
