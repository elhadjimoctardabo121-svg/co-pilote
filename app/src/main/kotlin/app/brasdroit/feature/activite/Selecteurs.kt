package app.brasdroit.feature.activite

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

/** Une liste déroulante à choix unique : un bouton qui affiche le choix, un menu qui défile. */
@Composable
fun <T> Deroulant(
    titre: String,
    options: List<T>,
    choisie: T,
    libelle: (T) -> String,
    onChoix: (T) -> Unit,
) {
    var ouvert by remember { mutableStateOf(false) }
    Column {
        Text(titre, style = MaterialTheme.typography.labelLarge)
        Box {
            OutlinedButton(
                onClick = { ouvert = true },
                modifier = Modifier.fillMaxWidth().semantics { contentDescription = "$titre : ${libelle(choisie)}" },
            ) { Text("${libelle(choisie)}  ▾") }
            DropdownMenu(expanded = ouvert, onDismissRequest = { ouvert = false }) {
                options.forEach { option ->
                    DropdownMenuItem(
                        text = { Text(libelle(option)) },
                        onClick = {
                            onChoix(option)
                            ouvert = false
                        },
                    )
                }
            }
        }
    }
}

/** Bouton qui ouvre le calendrier d'Android ; [aucune] permet de vider le choix (« sans fin »). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChoixDate(
    titre: String,
    date: LocalDate?,
    libelle: (LocalDate?) -> String,
    aucune: String? = null,
    onChoix: (LocalDate?) -> Unit,
) {
    var ouvert by remember { mutableStateOf(false) }
    Column {
        Text(titre, style = MaterialTheme.typography.labelLarge)
        OutlinedButton(onClick = { ouvert = true }, modifier = Modifier.fillMaxWidth()) { Text(libelle(date)) }
    }
    if (!ouvert) return
    // Le sélecteur travaille en millisecondes UTC à minuit : on convertit sans fuseau pour garder le bon jour.
    val etat =
        rememberDatePickerState(
            initialSelectedDateMillis = date?.atStartOfDay(ZoneOffset.UTC)?.toInstant()?.toEpochMilli(),
        )
    DatePickerDialog(
        onDismissRequest = { ouvert = false },
        confirmButton = {
            TextButton(onClick = {
                etat.selectedDateMillis?.let {
                    onChoix(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate())
                }
                ouvert = false
            }) { Text("Choisir") }
        },
        dismissButton = {
            if (aucune != null) {
                TextButton(onClick = {
                    onChoix(null)
                    ouvert = false
                }) { Text(aucune) }
            } else {
                TextButton(onClick = { ouvert = false }) { Text("Annuler") }
            }
        },
    ) { DatePicker(state = etat) }
}

/** Bouton qui ouvre l'horloge (24 h) ; [aucune] permet de retirer l'heure (tâche « dans la journée »). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChoixHeure(
    heure: LocalTime?,
    libelle: String,
    aucune: String? = null,
    titre: String = "Heure",
    onChoix: (LocalTime?) -> Unit,
) {
    var ouvert by remember { mutableStateOf(false) }
    Column {
        Text(titre, style = MaterialTheme.typography.labelLarge)
        OutlinedButton(onClick = { ouvert = true }, modifier = Modifier.fillMaxWidth()) { Text(libelle) }
    }
    if (!ouvert) return
    val depart = heure ?: LocalTime.of(HEURE_PROPOSEE, 0)
    val etat = rememberTimePickerState(initialHour = depart.hour, initialMinute = depart.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = { ouvert = false },
        text = { TimePicker(state = etat) },
        confirmButton = {
            TextButton(onClick = {
                onChoix(LocalTime.of(etat.hour, etat.minute))
                ouvert = false
            }) { Text("Choisir") }
        },
        dismissButton = {
            TextButton(onClick = {
                if (aucune != null) onChoix(null)
                ouvert = false
            }) { Text(aucune ?: "Annuler") }
        },
    )
}

private const val HEURE_PROPOSEE = 9
