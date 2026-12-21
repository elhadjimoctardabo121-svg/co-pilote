package app.brasdroit.feature.commun

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import app.brasdroit.ui.theme.Espaces
import kotlinx.coroutines.delay

/** Une action qui vient d'être faite, et de quoi la défaire. */
class Annulable(
    val texte: String,
    val defaire: suspend () -> Unit,
)

private const val VISIBLE_MS = 10_000L

/** Bandeau « … · Annuler », visible 10 secondes après chaque action. */
@Composable
fun BandeauAnnuler(
    annulable: Annulable?,
    onAnnuler: () -> Unit,
    onOublier: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val a = annulable ?: return
    LaunchedEffect(a) {
        delay(VISIBLE_MS)
        onOublier()
    }
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.inverseSurface),
    ) {
        Row(modifier = Modifier.padding(horizontal = Espaces.m), verticalAlignment = Alignment.CenterVertically) {
            Text(a.texte, color = MaterialTheme.colorScheme.inverseOnSurface, modifier = Modifier.weight(1f))
            TextButton(onClick = onAnnuler) { Text("Annuler", color = MaterialTheme.colorScheme.inversePrimary) }
        }
    }
}
