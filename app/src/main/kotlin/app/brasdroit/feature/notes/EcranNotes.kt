package app.brasdroit.feature.notes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.domain.notes.Note
import app.brasdroit.domain.planning.Phrases
import app.brasdroit.domain.voix.Confirmation
import app.brasdroit.domain.voix.Evenements
import app.brasdroit.domain.voix.ReponsesAgenda
import app.brasdroit.feature.aujourdhui.Etiquette
import app.brasdroit.feature.calendrier.FicheNote
import app.brasdroit.ui.theme.Espaces
import java.time.LocalDate
import java.time.ZoneId

/** Onglet Notes : créer une note (dictée ou texte, jour, rappel), les voir à venir et passées. */
@Composable
fun EcranNotes(
    modifier: Modifier = Modifier,
    vm: NotesViewModel = hiltViewModel(),
) {
    val liste by vm.liste.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    var fiche by remember { mutableStateOf(false) }
    if (fiche) FicheNote(vm.aujourdhui, vm.zone, vm::ajouter) { fiche = false }
    val notes = liste.orEmpty()
    val aVenir = notes.filter { !it.jour.isBefore(vm.aujourdhui) }.sortedWith(compareBy({ it.jour }, { it.rappel }))
    val passees = notes.filter { it.jour.isBefore(vm.aujourdhui) }.sortedByDescending { it.jour }
    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = Espaces.l),
            verticalArrangement = Arrangement.spacedBy(Espaces.m),
        ) {
            item {
                Column(modifier = Modifier.padding(top = Espaces.l)) {
                    Etiquette("${notes.size} note(s)")
                    Text("Notes", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                }
            }
            message?.let {
                item {
                    Text(
                        it,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                }
            }
            item { Etiquette("À venir · ${aVenir.size}") }
            if (liste != null && aVenir.isEmpty()) {
                item {
                    Text(
                        "Aucune note à venir. Touchez « + Nouvelle note ».",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
            items(aVenir, key = { it.id }) { LigneNote(it, vm.zone, vm::supprimer, vm::creerEvenement) }
            if (passees.isNotEmpty()) {
                item { Etiquette("Passées · ${passees.size}") }
                items(passees, key = { it.id }) { LigneNote(it, vm.zone, vm::supprimer, vm::creerEvenement) }
            }
            item { Spacer(Modifier.height(96.dp)) }
        }
        Button(
            onClick = { fiche = true },
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(Espaces.l)
                    .height(52.dp),
        ) { Text("+ Nouvelle note") }
    }
}

/** Une note : son jour, son texte, son rappel ; « Supprimer » ; et « Créer l'événement » si elle cite une heure. */
@Composable
private fun LigneNote(
    note: Note,
    zone: ZoneId,
    onSupprimer: (Long) -> Unit,
    onCreer: (app.brasdroit.domain.voix.Commande.AjouterEvenement, LocalDate) -> Unit,
) {
    val evenement = Evenements.depuisNote(note.texte, note.jour)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.m), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Espaces.s),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        ReponsesAgenda.jourDit(note.jour).replaceFirstChar { it.uppercase() },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        note.texte,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (note.importante) FontWeight.Bold else FontWeight.Normal,
                    )
                    note.rappel?.let {
                        Text(
                            "rappel ${Phrases.heure(it, zone)}" + if (note.importante) " · importante" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TextButton(onClick = { onSupprimer(note.id) }) { Text("Supprimer") }
            }
            if (evenement != null) {
                Button(onClick = { onCreer(evenement, note.jour) }) {
                    Text("Créer l'événement à ${Confirmation.heureDite(evenement.heure)}")
                }
            }
        }
    }
}
