package app.brasdroit.feature.aujourdhui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.R
import app.brasdroit.ui.theme.Espaces
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun EcranAujourdhui(viewModel: AujourdhuiViewModel = hiltViewModel()) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val date = etat.date
    val jour = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.FRENCH).replaceFirstChar { it.uppercase() }
    val dateLongue = date.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH))

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Box(modifier = Modifier.fillMaxSize().safeDrawingPadding().padding(Espaces.l)) {
            Column(verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
                Text(stringResource(R.string.aujourdhui_titre), style = MaterialTheme.typography.headlineMedium)
                Text("$jour $dateLongue", style = MaterialTheme.typography.titleMedium)
            }

            Column(
                modifier = Modifier.align(Alignment.Center),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Espaces.l),
            ) {
                IllustrationVide()
                Text(
                    text =
                        if (etat.nombreTachesDuJour == 0) {
                            stringResource(R.string.aujourdhui_rien)
                        } else {
                            stringResource(R.string.aujourdhui_n_taches, etat.nombreTachesDuJour)
                        },
                    style = MaterialTheme.typography.titleLarge,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(R.string.aujourdhui_aide),
                    style = MaterialTheme.typography.bodyMedium,
                    textAlign = TextAlign.Center,
                )
            }

            // Micro permanent : inerte tant que la voix (P2) n'est pas branchée.
            FloatingActionButton(
                onClick = {},
                modifier =
                    Modifier
                        .align(Alignment.BottomEnd)
                        .size(64.dp)
                        .semantics { contentDescription = "Micro, bientôt disponible" },
            ) {
                Icon(painterResource(R.drawable.ic_micro), contentDescription = null)
            }
        }
    }
}

/** Petite illustration d'état vide : un cadran stylisé, dessiné en vectoriel. */
@Composable
private fun IllustrationVide() {
    val trait = MaterialTheme.colorScheme.primary
    val fond = MaterialTheme.colorScheme.primaryContainer
    Canvas(modifier = Modifier.size(120.dp)) {
        drawRoundRect(fond, size = Size(size.width, size.height), cornerRadius = CornerRadius(32.dp.toPx()))
        val centre = Offset(size.width / 2, size.height / 2)
        drawCircle(Color.Transparent, radius = 40.dp.toPx(), center = centre)
        drawCircle(
            trait,
            radius = 40.dp.toPx(),
            center = centre,
            style =
                androidx.compose.ui.graphics.drawscope
                    .Stroke(width = 4.dp.toPx()),
        )
        drawLine(trait, centre, Offset(centre.x, centre.y - 28.dp.toPx()), strokeWidth = 4.dp.toPx())
        drawLine(trait, centre, Offset(centre.x + 20.dp.toPx(), centre.y), strokeWidth = 4.dp.toPx())
    }
}
