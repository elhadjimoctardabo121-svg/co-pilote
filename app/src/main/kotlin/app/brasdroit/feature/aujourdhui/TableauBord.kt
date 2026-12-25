package app.brasdroit.feature.aujourdhui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.brasdroit.R
import app.brasdroit.domain.planning.Phrases
import app.brasdroit.ui.theme.Espaces
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Étiquette en petites capitales beiges, comme sur les maquettes du modèle A. */
@Composable
fun Etiquette(
    texte: String,
    modifier: Modifier = Modifier,
) {
    Text(
        texte.uppercase(Locale.FRENCH),
        modifier = modifier,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.8.sp,
        color = MaterialTheme.colorScheme.secondary,
    )
}

/** Date, salutation, cloche des prochains rappels, puis le bandeau « Renouveler » s'il le faut. */
@Composable
fun EnTeteA(
    e: EtatAujourdhui,
    onCloche: () -> Unit,
) {
    val date = e.date.format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH))
    val heure = e.maintenant.atZone(ZoneId.systemDefault()).hour
    val salut = if (heure in HEURE_MATIN until HEURE_SOIR) "Bonjour" else "Bonsoir"
    Column(verticalArrangement = Arrangement.spacedBy(Espaces.m)) {
        EnTeteSeul(date, salut, onCloche)
        app.brasdroit.feature.abonnement
            .BandeauAbonnement()
        app.brasdroit.feature.partage
            .TachesAAccepter()
    }
}

@Composable
private fun EnTeteSeul(
    date: String,
    salut: String,
    onCloche: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = Espaces.l),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.Top,
    ) {
        Column {
            Etiquette(date)
            Text(salut, style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
        }
        Surface(
            onClick = onCloche,
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surface,
            modifier = Modifier.size(48.dp).semantics { contentDescription = "Prochains rappels" },
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(R.drawable.ic_cloche)
            }
        }
    }
}

@Composable
private fun Icon(id: Int) {
    androidx.compose.material3.Icon(
        painterResource(id),
        contentDescription = null,
        tint = MaterialTheme.colorScheme.primary,
        modifier = Modifier.size(22.dp),
    )
}

/** Une seule ligne orangée quand quelque chose demande votre attention ; touchée, elle déplie le détail. */
@Composable
fun LigneARegler(
    points: List<String>,
    ouvert: Boolean,
    onBasculer: () -> Unit,
) {
    val pret = points.isEmpty()
    Surface(
        onClick = onBasculer,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border =
            BorderStroke(
                1.dp,
                if (pret) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.tertiary,
            ),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.padding(Espaces.m), verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (pret) "✓" else "⚠",
                color = if (pret) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.padding(end = Espaces.s),
            )
            Text(
                if (pret) {
                    "Tout est prêt · réglages de l'application"
                } else {
                    "${points.size} point${if (points.size > 1) "s" else ""} à régler · ${points.joinToString(", ")}"
                },
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Le prochain rendez-vous, en grande carte beige, avec le temps qui reste. */
@Composable
fun CarteProchainA(
    e: EtatAujourdhui,
    zone: ZoneId,
) {
    val p = e.prochain
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        shape = RoundedCornerShape(22.dp),
    ) {
        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text(
                "PROCHAIN RENDEZ-VOUS",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
            )
            if (p == null) {
                Text(
                    "Rien d'autre aujourd'hui.",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
            } else {
                Text(p.titre, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.ExtraBold)
                Text(
                    "${Phrases.heure(p.debut, zone)} – ${Phrases.heure(p.fin, zone)} · " +
                        Phrases.compteARebours(e.maintenant, p.debut, p.fin, zone),
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

/** Un chiffre du tableau de bord ; toucher ouvre sa liste. */
class Chiffre(
    val valeur: String,
    val libelle: String,
    val urgent: Boolean,
    val titreListe: String,
    val lignes: List<String>,
)

@Composable
fun Chiffres(chiffres: List<Chiffre>) {
    var ouvert by remember { mutableStateOf<Chiffre?>(null) }
    Row(horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
        chiffres.forEach { c ->
            Surface(
                onClick = { ouvert = c },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = if (c.urgent) BorderStroke(1.dp, MaterialTheme.colorScheme.tertiary) else null,
                modifier =
                    Modifier.weight(1f).semantics {
                        contentDescription =
                            "${c.valeur} ${c.libelle} : voir la liste"
                    },
            ) {
                Column(
                    modifier = Modifier.padding(vertical = Espaces.m),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        c.valeur,
                        fontSize = 22.sp,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (c.urgent) MaterialTheme.colorScheme.tertiary else Color.Unspecified,
                    )
                    Text(
                        c.libelle,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
    ouvert?.let { c -> ListeSimple(c.titreListe, c.lignes) { ouvert = null } }
}

/** Fenêtre qui liste des éléments (chiffres, prochains rappels). */
@Composable
fun ListeSimple(
    titre: String,
    lignes: List<String>,
    onFermer: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text(titre) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Espaces.s),
            ) {
                if (lignes.isEmpty()) Text("Rien pour l'instant.")
                lignes.forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
            }
        },
        confirmButton = { TextButton(onClick = onFermer) { Text("Fermer") } },
    )
}

/** Durée lisible : « 1 h 15 », « 45 min ». */
fun dureeCourte(d: Duration): String {
    val h = d.toHours()
    val m = d.toMinutes() % MINUTES_PAR_HEURE
    return when {
        h == 0L -> "$m min"
        m == 0L -> "$h h"
        else -> "$h h ${m.toString().padStart(2, '0')}"
    }
}

private const val HEURE_MATIN = 5
private const val HEURE_SOIR = 18
private const val MINUTES_PAR_HEURE = 60
