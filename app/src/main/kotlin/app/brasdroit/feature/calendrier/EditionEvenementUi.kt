package app.brasdroit.feature.calendrier

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.domain.voix.Confirmation
import app.brasdroit.domain.voix.ReponsesAgenda
import app.brasdroit.feature.activite.ChoixDate
import app.brasdroit.feature.activite.ChoixHeure
import app.brasdroit.ui.theme.Espaces

/** Ce que l'utilisateur veut faire d'un rendez-vous répété, en attente du choix « cet événement / tous ». */
private sealed interface Intention {
    data class Enregistrer(
        val saisie: Saisie,
    ) : Intention

    data object Supprimer : Intention
}

/** Fenêtre de modification d'un rendez-vous ; rien n'apparaît tant qu'aucun n'est ouvert. */
@Composable
fun DialogueEvenement(vm: EditionEvenementViewModel) {
    val e by vm.ouvert.collectAsStateWithLifecycle()
    val enEdition = e ?: return
    var attente by remember(enEdition.ev) { mutableStateOf<Intention?>(null) }
    val faire: (Intention, Boolean) -> Unit = { i, tous ->
        when (i) {
            is Intention.Enregistrer -> vm.enregistrer(i.saisie, tous)
            Intention.Supprimer -> vm.supprimer(tous)
        }
    }
    val demander: (Intention) -> Unit = { i -> if (enEdition.repetitif) attente = i else faire(i, true) }
    attente?.let { i ->
        ChoixSerie(i is Intention.Supprimer, onChoix = { tous ->
            attente = null
            faire(i, tous)
        }, onFermer = { attente = null })
    }
    if (enEdition.refus != null) {
        AlertDialog(
            onDismissRequest = vm::fermer,
            title = { Text(enEdition.ev.titre) },
            text = { Text(enEdition.refus) },
            confirmButton = { TextButton(onClick = vm::fermer) { Text("Fermer") } },
        )
        return
    }
    Formulaire(enEdition, vm, demander)
}

@Composable
private fun Formulaire(
    e: EnEdition,
    vm: EditionEvenementViewModel,
    demander: (Intention) -> Unit,
) {
    val debutActuel = e.ev.debut.atZone(vm.zone)
    var titre by remember(e.ev) { mutableStateOf(e.ev.titre) }
    var date by remember(e.ev) { mutableStateOf(debutActuel.toLocalDate()) }
    var debut by remember(e.ev) { mutableStateOf(debutActuel.toLocalTime()) }
    var fin by remember(e.ev) {
        mutableStateOf(
            e.ev.fin
                .atZone(vm.zone)
                .toLocalTime(),
        )
    }
    AlertDialog(
        onDismissRequest = vm::fermer,
        title = { Text(if (e.repetitif) "Modifier (rendez-vous répété)" else "Modifier le rendez-vous") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Espaces.m),
            ) {
                OutlinedTextField(value = titre, onValueChange = { titre = it }, label = { Text("Titre") })
                ChoixDate("Date", date, { d -> d?.let { ReponsesAgenda.jourDit(it) } ?: "Choisir" }) { d ->
                    d?.let {
                        date =
                            it
                    }
                }
                if (!e.ev.toutLaJournee) {
                    ChoixHeure(debut, Confirmation.heureDite(debut), titre = "Début") { h -> h?.let { debut = it } }
                    ChoixHeure(fin, Confirmation.heureDite(fin), titre = "Fin") { h -> h?.let { fin = it } }
                }
                e.erreur?.let { Text(it, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.bodyMedium) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = titre.isNotBlank(),
                onClick = { demander(Intention.Enregistrer(Saisie(titre.trim(), date, debut, fin))) },
            ) { Text("Enregistrer") }
        },
        dismissButton = {
            Row {
                TextButton(onClick = { demander(Intention.Supprimer) }) { Text("Supprimer") }
                TextButton(onClick = vm::fermer) { Text("Fermer") }
            }
        },
    )
}

@Composable
private fun ChoixSerie(
    suppression: Boolean,
    onChoix: (Boolean) -> Unit,
    onFermer: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text(if (suppression) "Supprimer" else "Modifier") },
        text = { Text("Ce rendez-vous se répète. Que voulez-vous changer ?") },
        confirmButton = { TextButton(onClick = { onChoix(false) }) { Text("Cet événement") } },
        dismissButton = { TextButton(onClick = { onChoix(true) }) { Text("Tous") } },
    )
}
