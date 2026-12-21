package app.brasdroit.feature.reglages

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.brasdroit.feature.aujourdhui.Etiquette
import app.brasdroit.ui.theme.Espaces

/** Une ligne de réglage du modèle A : un intitulé, sa valeur actuelle et une flèche ; toucher ouvre le réglage. */
class LigneReglage(
    val titre: String,
    val valeur: String,
    val alerte: Boolean = false,
    val contenu: @Composable () -> Unit,
)

/** Un groupe de lignes sous une étiquette beige. */
@Composable
fun GroupeReglages(
    nom: String,
    lignes: List<LigneReglage>,
    onOuvrir: (LigneReglage) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Etiquette(nom, Modifier.padding(start = Espaces.xs))
        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface) {
            Column(modifier = Modifier.padding(horizontal = 14.dp)) {
                lignes.forEachIndexed { i, l ->
                    Row(
                        modifier =
                            Modifier
                                .fillMaxWidth()
                                .heightIn(min = 52.dp)
                                .clickable(role = Role.Button, onClickLabel = "Ouvrir") { onOuvrir(l) },
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Espaces.s),
                    ) {
                        Text(
                            l.titre,
                            style = MaterialTheme.typography.bodyLarge,
                            color = if (l.alerte) MaterialTheme.colorScheme.tertiary else Color.Unspecified,
                            modifier = Modifier.weight(1f),
                        )
                        Text(
                            l.valeur,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            "›",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (i < lignes.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

/** Le réglage ouvert, en plein écran : la carte existante, inchangée, avec « Fermer ». */
@Composable
fun FenetreReglage(
    ligne: LigneReglage,
    onFermer: () -> Unit,
) {
    Dialog(onDismissRequest = onFermer, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(Espaces.l),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(ligne.titre, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f))
                    TextButton(onClick = onFermer) { Text("Fermer") }
                }
                ligne.contenu()
            }
        }
    }
}
