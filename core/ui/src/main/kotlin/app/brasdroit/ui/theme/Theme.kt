package app.brasdroit.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private fun c(valeur: Long) = Color(valeur)

private val SchemaClair =
    lightColorScheme(
        primary = c(Palette.BLEU_NUIT),
        onPrimary = c(Palette.BLANC),
        primaryContainer = c(Palette.BEIGE_SOUTENU),
        onPrimaryContainer = c(Palette.BLEU_NUIT),
        secondary = c(Palette.BLEU_NUIT_2),
        onSecondary = c(Palette.BLANC),
        secondaryContainer = c(Palette.BEIGE_SOUTENU),
        onSecondaryContainer = c(Palette.BLEU_NUIT),
        background = c(Palette.BEIGE_CLAIR),
        onBackground = c(Palette.BLEU_NUIT),
        surface = c(Palette.BLANC),
        onSurface = c(Palette.BLEU_NUIT),
        surfaceVariant = c(Palette.BEIGE_SOUTENU),
        onSurfaceVariant = c(Palette.BLEU_NUIT),
        outline = c(Palette.BLEU_NUIT_2),
    )

private val SchemaSombre =
    darkColorScheme(
        primary = c(Palette.BEIGE_SOUTENU),
        onPrimary = c(Palette.BLEU_NUIT),
        primaryContainer = c(Palette.BLEU_NUIT_2),
        onPrimaryContainer = c(Palette.BLANC),
        secondary = c(Palette.BEIGE_CLAIR),
        onSecondary = c(Palette.BLEU_NUIT),
        secondaryContainer = c(Palette.BLEU_NUIT_2),
        onSecondaryContainer = c(Palette.BLANC),
        background = c(Palette.BLEU_NUIT),
        onBackground = c(Palette.BLANC),
        surface = c(Palette.BLEU_NUIT_2),
        onSurface = c(Palette.BLANC),
        surfaceVariant = c(Palette.BLEU_NUIT_2),
        onSurfaceVariant = c(Palette.BEIGE_CLAIR),
        outline = c(Palette.BEIGE_SOUTENU),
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
    sombre: Boolean = isSystemInDarkTheme(),
    contenu: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = if (sombre) SchemaSombre else SchemaClair,
        shapes = Formes,
        content = contenu,
    )
}
