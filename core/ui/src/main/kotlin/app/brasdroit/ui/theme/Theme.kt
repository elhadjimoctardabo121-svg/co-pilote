package app.brasdroit.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private fun c(valeur: Long) = Color(valeur)

/** Modèle A, version claire : fond beige, cartes blanches, bleu nuit pour l'action, orangé foncé pour l'urgence. */
private val SchemaClair =
    lightColorScheme(
        primary = c(Palette.BLEU_NUIT),
        onPrimary = c(Palette.BLANC),
        primaryContainer = c(Palette.BLEU_NUIT),
        onPrimaryContainer = c(Palette.BLANC),
        secondary = c(Palette.MARRON),
        onSecondary = c(Palette.BLANC),
        secondaryContainer = c(Palette.BEIGE_SOUTENU),
        onSecondaryContainer = c(Palette.BLEU_NUIT),
        tertiary = c(Palette.ORANGE_URGENT_CLAIR),
        onTertiary = c(Palette.BLANC),
        background = c(Palette.BEIGE_CLAIR),
        onBackground = c(Palette.BLEU_NUIT),
        surface = c(Palette.BLANC),
        onSurface = c(Palette.BLEU_NUIT),
        surfaceVariant = c(Palette.BEIGE_SOUTENU),
        onSurfaceVariant = c(Palette.TEXTE_DOUX_CLAIR),
        outline = c(Palette.CONTOUR_CLAIR),
        outlineVariant = c(Palette.BEIGE_SOUTENU),
        inverseSurface = c(Palette.BLEU_NUIT),
        inverseOnSurface = c(Palette.BLANC),
        inversePrimary = c(Palette.BEIGE_CLAIR),
        // Cartes et barres blanches sur fond beige : on neutralise les gris-violet par défaut de Material 3.
        surfaceBright = c(Palette.BLANC),
        surfaceDim = c(Palette.BEIGE_SOUTENU),
        surfaceContainerLowest = c(Palette.BLANC),
        surfaceContainerLow = c(Palette.BLANC),
        surfaceContainerHigh = c(Palette.BLANC),
        surfaceContainerHighest = c(Palette.BLANC),
        surfaceContainer = c(Palette.BLANC),
    )

/** Modèle A : fond bleu nuit, cartes bleu nuit clair, beige pour l'action principale, orangé pour l'urgence. */
private val SchemaSombre =
    darkColorScheme(
        primary = c(Palette.BEIGE_CLAIR),
        onPrimary = c(Palette.BLEU_NUIT),
        primaryContainer = c(Palette.BEIGE_CLAIR),
        onPrimaryContainer = c(Palette.BLEU_NUIT),
        secondary = c(Palette.BEIGE_SOUTENU),
        onSecondary = c(Palette.BLEU_NUIT),
        secondaryContainer = c(Palette.BLEU_NUIT_3),
        onSecondaryContainer = c(Palette.BLANC),
        tertiary = c(Palette.ORANGE_URGENT),
        onTertiary = c(Palette.BLEU_NUIT),
        background = c(Palette.BLEU_NUIT),
        onBackground = c(Palette.BLANC),
        surface = c(Palette.BLEU_NUIT_2),
        onSurface = c(Palette.BLANC),
        surfaceVariant = c(Palette.BLEU_NUIT_3),
        onSurfaceVariant = c(Palette.TEXTE_DOUX),
        outline = c(Palette.CONTOUR),
        outlineVariant = c(Palette.BLEU_NUIT_3),
        inverseSurface = c(Palette.BEIGE_CLAIR),
        inverseOnSurface = c(Palette.BLEU_NUIT),
        inversePrimary = c(Palette.BLEU_NUIT),
        surfaceBright = c(Palette.BLEU_NUIT_2),
        surfaceDim = c(Palette.BLEU_NUIT),
        surfaceContainerLowest = c(Palette.BLEU_NUIT),
        surfaceContainerLow = c(Palette.BLEU_NUIT_2),
        surfaceContainer = c(Palette.BLEU_NUIT_2),
        surfaceContainerHigh = c(Palette.BLEU_NUIT_2),
        surfaceContainerHighest = c(Palette.BLEU_NUIT_2),
    )

private val Formes =
    Shapes(
        extraSmall =
            androidx.compose.foundation.shape
                .RoundedCornerShape(8.dp),
        small =
            androidx.compose.foundation.shape
                .RoundedCornerShape(12.dp),
        medium =
            androidx.compose.foundation.shape
                .RoundedCornerShape(16.dp),
        large =
            androidx.compose.foundation.shape
                .RoundedCornerShape(16.dp),
        extraLarge =
            androidx.compose.foundation.shape
                .RoundedCornerShape(24.dp),
    )

/** Espacements du design system (4/8/12/16/24 dp). */
object Espaces {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 24.dp
}

@Composable
fun BrasDroitTheme(
    // Modèle A : sombre par défaut ; Réglages → Apparence permet la version claire.
    sombre: Boolean = true,
    contenu: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (sombre) SchemaSombre else SchemaClair,
        shapes = Formes,
        content = contenu,
    )
}
