package app.brasdroit.feature.courriels

import android.content.ActivityNotFoundException
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * Lecture des e-mails par les notifications Gmail du téléphone : aucune connexion Google, tous les comptes présents
 * dans l'application Gmail. Il suffit d'accorder l'« Accès aux notifications » à CO-PILOTE.
 */
@Composable
fun SectionNotifications(vm: CourrielsViewModel) {
    val contexte = LocalContext.current
    val active by vm.notifications.collectAsStateWithLifecycle()
    val recus by vm.recus.collectAsStateWithLifecycle()
    LifecycleResumeEffect(Unit) {
        vm.verifierAcces()
        onPauseOrDispose {}
    }
    val ouvrir = { i: android.content.Intent ->
        try {
            contexte.startActivity(i)
        } catch (_: ActivityNotFoundException) {
            contexte.startActivity(vm.intentionInfos())
        }
    }
    if (active) {
        Text(
            "Lecture des notifications Gmail : active, pour tous les comptes de l'application Gmail. " +
                "${recus.size} e-mail(s) reçu(s) ces 14 derniers jours.",
            style = MaterialTheme.typography.bodyMedium,
        )
        return
    }
    Text(
        "CO-PILOTE lit les e-mails qui arrivent dans l'application Gmail du téléphone (expéditeur, objet, début du " +
            "message), depuis leurs notifications : aucun compte à ajouter, rien ne quitte le téléphone. " +
            "Les notifications des autres applications sont ignorées.",
        style = MaterialTheme.typography.bodyMedium,
    )
    Button(onClick = { ouvrir(vm.intentionAcces()) }) { Text("Autoriser l'accès aux notifications") }
    Text(
        "Dans la page d'Android, activez CO-PILOTE. Si Android répond « Paramètre restreint » : touchez " +
            "« Infos de l'appli » ci-dessous, puis le menu ⋮ en haut à droite, « Autoriser les paramètres " +
            "restreints », et recommencez. Les notifications de Gmail doivent être activées.",
        style = MaterialTheme.typography.bodySmall,
    )
    OutlinedButton(onClick = { ouvrir(vm.intentionInfos()) }) { Text("Infos de l'appli") }
}
