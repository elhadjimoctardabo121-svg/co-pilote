package app.brasdroit.feature.taches

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.brasdroit.data.db.CategorieEntite
import app.brasdroit.data.taches.NouvelleTache
import app.brasdroit.domain.planning.Energie
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

private val DUREES = listOf(15, 30, 60, 90, 120)
private val IMPORTANCES = listOf(1, 2, 3, 4, 5)
private val HEURE_PAR_DEFAUT = LocalTime.of(18, 0)

/** Choix d'échéance rapides ; un sélecteur de date complet viendra avec l'édition de tâche. */
private enum class ChoixEcheance(
    val libelle: String,
    val jours: Long?,
) {
    AUCUNE("Aucune", null),
    AUJOURDHUI("Aujourd'hui", 0),
    DEMAIN("Demain", 1),
    DANS_3_JOURS("Dans 3 jours", 3),
    DANS_7_JOURS("Dans 7 jours", 7),
}

private fun Energie.libelle() =
    when (this) {
        Energie.ELEVEE -> "Exigeante"
        Energie.MOYENNE -> "Moyenne"
        Energie.FAIBLE -> "Légère"
    }

@Composable
fun DialogueNouvelleTache(
    categories: List<CategorieEntite>,
    zone: ZoneId,
    maintenant: Instant,
    onAnnuler: () -> Unit,
    onAjouter: (NouvelleTache) -> Unit,
) {
    var titre by remember { mutableStateOf("") }
    var duree by remember { mutableIntStateOf(30) }
    var importance by remember { mutableIntStateOf(3) }
    var energie by remember { mutableStateOf(Energie.MOYENNE) }
    var echeance by remember { mutableStateOf(ChoixEcheance.AUJOURDHUI) }
    var categorieId by remember { mutableStateOf<Long?>(null) }

    AlertDialog(
        onDismissRequest = onAnnuler,
        title = { Text("Nouvelle tâche") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                OutlinedTextField(
                    value = titre,
                    onValueChange = { titre = it },
                    label = { Text("Titre") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Puces("Durée", DUREES, duree, { "$it min" }) { duree = it }
                Puces("Importance", IMPORTANCES, importance, { "$it" }) { importance = it }
                Puces("Effort mental", Energie.entries, energie, { it.libelle() }) { energie = it }
                Puces("Échéance", ChoixEcheance.entries, echeance, { it.libelle }) { echeance = it }
                Puces("Catégorie", categories, categories.firstOrNull { it.id == categorieId }, { it.nom }) {
                    categorieId = if (categorieId == it.id) null else it.id
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = titre.isNotBlank(),
                onClick = {
                    val date = echeance.jours?.let { maintenant.atZone(zone).toLocalDate().plusDays(it) }
                    onAjouter(
                        NouvelleTache(
                            titre = titre,
                            categorieId = categorieId,
                            echeance = date?.atTime(HEURE_PAR_DEFAUT)?.atZone(zone)?.toInstant(),
                            dureeMinutes = duree,
                            importance = importance,
                            energie = energie,
                        ),
                    )
                },
            ) { Text("Ajouter") }
        },
        dismissButton = { TextButton(onClick = onAnnuler) { Text("Annuler") } },
    )
}

/** Un groupe de puces à choix unique, avec son titre. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun <T> Puces(
    titre: String,
    options: List<T>,
    choisie: T?,
    libelle: (T) -> String,
    onChoix: (T) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(titre, style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (option in options) {
                FilterChip(
                    selected = option == choisie,
                    onClick = { onChoix(option) },
                    label = { Text(libelle(option)) },
                )
            }
        }
    }
}
