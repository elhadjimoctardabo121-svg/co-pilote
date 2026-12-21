package app.brasdroit.feature.enregistreur

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.domain.voix.Confirmation
import app.brasdroit.domain.voix.ReponsesAgenda
import app.brasdroit.domain.voix.TypeActivite
import app.brasdroit.feature.activite.FormulaireActivite
import app.brasdroit.ui.theme.Espaces
import app.brasdroit.voix.Ecoute

/**
 * Bas de l'écran : enregistrer un événement en le dictant ou en l'écrivant. Indépendant du micro de l'assistant :
 * quand l'un écoute, l'autre est grisé avec « écoute en cours ».
 */
@Composable
fun Enregistreur(
    modifier: Modifier = Modifier,
    vm: EnregistreurViewModel = hiltViewModel(),
) {
    val occupe by vm.occupePar.collectAsStateWithLifecycle()
    val partiel by vm.partiel.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val proposition by vm.proposition.collectAsStateWithLifecycle()
    var ecrire by remember { mutableStateOf(false) }
    var fiche by remember { mutableStateOf(false) }
    Card(modifier = modifier) {
        Column(modifier = Modifier.padding(Espaces.s), verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
            Text("Nouvel événement", style = MaterialTheme.typography.labelLarge)
            Row(
                horizontalArrangement = Arrangement.spacedBy(Espaces.s),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val libre = occupe == null || occupe == Ecoute.ENREGISTREUR
                OutlinedButton(onClick = vm::dicter, enabled = libre) {
                    Text(
                        when (occupe) {
                            Ecoute.ENREGISTREUR -> "Terminer"
                            null -> "Dicter"
                            else -> "Écoute en cours"
                        },
                    )
                }
                OutlinedButton(onClick = { ecrire = true }) { Text("Écrire") }
            }
            if (occupe == Ecoute.ENREGISTREUR &&
                partiel.isNotBlank()
            ) {
                Text(partiel, style = MaterialTheme.typography.bodySmall)
            }
            message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
        }
    }
    if (ecrire) Saisie(onFermer = { ecrire = false }, onEnvoyer = vm::proposer)
    proposition?.let { p ->
        if (fiche) {
            FormulaireActivite(
                initial = p.brouillon,
                typeFixe = TypeActivite.RENDEZ_VOUS,
                agendaId = p.agenda?.id,
                onFermer = {
                    fiche = false
                    vm.termine(it)
                },
            )
        } else {
            FicheAConfirmer(p, onAjouter = {
                vm.ajouter(p) { fiche = true }
            }, onModifier = { fiche = true }, onAnnuler = vm::annuler)
        }
    }
}

@Composable
private fun Saisie(
    onFermer: () -> Unit,
    onEnvoyer: (String) -> Unit,
) {
    var texte by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text("Écrire un événement") },
        text = {
            OutlinedTextField(
                value = texte,
                onValueChange = { texte = it },
                label = { Text("Ex. : réunion avec le proviseur jeudi à 10 h dans l'agenda travail") },
            )
        },
        confirmButton = {
            TextButton(enabled = texte.isNotBlank(), onClick = {
                onEnvoyer(texte)
                onFermer()
            }) { Text("Analyser") }
        },
        dismissButton = { TextButton(onClick = onFermer) { Text("Annuler") } },
    )
}

/** La fiche : titre, date, heure, durée, rappel, compte ; Ajouter, Modifier ou Annuler. */
@Composable
private fun FicheAConfirmer(
    p: Proposition,
    onAjouter: () -> Unit,
    onModifier: () -> Unit,
    onAnnuler: () -> Unit,
) {
    val b = p.brouillon
    AlertDialog(
        onDismissRequest = onAnnuler,
        title = { Text("Ajouter à l'agenda ?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
                Ligne("Titre", b.titre.ifBlank { "à préciser" })
                Ligne("Date", ReponsesAgenda.jourDit(b.date))
                Ligne("Heure", b.heure?.let { Confirmation.heureDite(it) } ?: "à choisir")
                Ligne("Durée", "${b.dureeMinutes ?: DUREE_PAR_DEFAUT} min")
                Ligne(
                    "Rappel",
                    b.rappelMinutes?.let { if (it == 0) "à l'heure" else "$it min avant" } ?: "rappels habituels",
                )
                Ligne(
                    "Compte",
                    p.agenda?.let { if (it.compte == it.nom) it.nom else "${it.nom} (${it.compte})" }
                        ?: "CO-PILOTE (agenda non autorisé)",
                )
                p.doublon?.let { Text("Attention : $it", fontWeight = FontWeight.Bold) }
            }
        },
        confirmButton = {
            // Sans heure, l'ajout passe par la fiche complète pour la choisir.
            TextButton(onClick = onAjouter) {
                Text(
                    if (b.complet &&
                        p.doublon != null
                    ) {
                        "Ajouter quand même"
                    } else {
                        "Ajouter"
                    },
                )
            }
        },
        dismissButton = {
            Row {
                TextButton(onClick = onModifier) { Text("Modifier") }
                TextButton(onClick = onAnnuler) { Text("Annuler") }
            }
        },
    )
}

@Composable
private fun Ligne(
    nom: String,
    valeur: String,
) {
    Text("$nom : $valeur", style = MaterialTheme.typography.bodyMedium)
}

private const val DUREE_PAR_DEFAUT = 60
