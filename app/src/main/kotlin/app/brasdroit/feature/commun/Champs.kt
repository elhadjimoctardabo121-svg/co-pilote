package app.brasdroit.feature.commun

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.ui.theme.Espaces
import java.util.Locale

/** Une section de fiche : étiquette en petites capitales beiges, puis son contenu (style « Nouvelle note »). */
@Composable
fun SectionFiche(
    libelle: String,
    contenu: @Composable () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
        Text(
            libelle.uppercase(Locale.FRENCH),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            letterSpacing = 0.8.sp,
            color = MaterialTheme.colorScheme.secondary,
        )
        contenu()
    }
}

/** Des pastilles à choix unique (période, rappel, priorité…). */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> Pastilles(
    options: List<T>,
    choisie: T,
    libelle: (T) -> String,
    onChoix: (T) -> Unit,
) {
    FlowRow(
        horizontalArrangement = Arrangement.spacedBy(Espaces.s),
        verticalArrangement = Arrangement.spacedBy(Espaces.xs),
    ) {
        options.forEach { o ->
            FilterChip(
                selected = o == choisie,
                onClick = { onChoix(o) },
                label = { Text(libelle(o)) },
                shape = RoundedCornerShape(20.dp),
                colors =
                    FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
            )
        }
    }
}

/**
 * Le bloc de dictée longue : « Dicter », puis le texte s'ajoute au fur et à mesure, pauses comprises, jusqu'à
 * « Terminer » (5 minutes au plus). [auTexte] reçoit tout le texte dicté.
 */
@Composable
fun BlocDictee(
    auTexte: (String) -> Unit,
    vm: DicteeViewModel = hiltViewModel(),
) {
    val occupe by vm.occupePar.collectAsStateWithLifecycle()
    val partiel by vm.partiel.collectAsStateWithLifecycle()
    val ici = occupe == DicteeViewModel.FICHE
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = if (ici) BorderStroke(1.dp, MaterialTheme.colorScheme.secondary) else null,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(Espaces.m), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    when {
                        ici -> "Enregistrement en cours…"
                        occupe != null -> "Écoute en cours ailleurs"
                        !vm.modelePret -> "Voix en préparation…"
                        else -> "Dicter au lieu d'écrire"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                if (ici) {
                    Button(onClick = { vm.basculer(auTexte) }) { Text("Terminer") }
                } else {
                    OutlinedButton(
                        enabled = occupe == null && vm.modelePret,
                        onClick = { vm.basculer(auTexte) },
                    ) { Text("Dicter") }
                }
            }
            if (ici) {
                Text(
                    partiel.ifBlank {
                        "Parlez librement, avec des pauses : le texte s'ajoute au fur et à mesure."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}
