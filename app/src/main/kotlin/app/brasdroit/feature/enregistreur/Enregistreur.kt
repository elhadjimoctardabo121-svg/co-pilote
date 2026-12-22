package app.brasdroit.feature.enregistreur

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
 * Sur Aujourd'hui, sous « Vous pouvez me demander » : ajouter (ou modifier) un événement en le dictant ou en
 * l'écrivant. S'il manque le titre, le jour ou l'heure, CO-PILOTE pose la question ; puis la fiche à confirmer ;
 * l'événement part dans Google Agenda et la synchronisation est demandée aussitôt. Une phrase de modification
 * (« déplace la réunion RH à 16 h ») passe par la confirmation de l'assistant ([onCommande]).
 */
@Composable
fun CarteAjoutEvenement(
    onCommande: (String) -> Unit,
    vm: EnregistreurViewModel = hiltViewModel(),
) {
    val question by vm.question.collectAsStateWithLifecycle()
    val traiter: (String) -> Unit = { t ->
        when {
            question != null -> vm.repondre(t)
            vm.estModification(t) -> onCommande(t)
            else -> vm.proposer(t)
        }
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)) {
        Column(modifier = Modifier.padding(Espaces.m), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            app.brasdroit.feature.aujourdhui
                .Etiquette("Ajouter un événement")
            question?.let {
                Text(
                    it.question,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
            Saisie(question != null, vm, traiter)
        }
    }
    FenetresAjout(vm)
}

/** Le champ, « Ajouter » ou « Valider », « Dicter » / « Terminer », et « Annuler » pendant les questions. */
@Composable
private fun Saisie(
    enQuestion: Boolean,
    vm: EnregistreurViewModel,
    traiter: (String) -> Unit,
) {
    val occupe by vm.occupePar.collectAsStateWithLifecycle()
    val partiel by vm.partiel.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    var saisie by remember { mutableStateOf("") }
    if (occupe == Ecoute.ENREGISTREUR) {
        Text(partiel.ifBlank { "Parlez librement, avec des pauses…" }, style = MaterialTheme.typography.bodyMedium)
    }
    OutlinedTextField(
        value = saisie,
        onValueChange = { saisie = it },
        placeholder = {
            Text(
                if (enQuestion) "Votre réponse" else "Ex. : réunion RH demain à 10 h dans l'agenda travail",
            )
        },
        modifier = Modifier.fillMaxWidth(),
    )
    Row(horizontalArrangement = Arrangement.spacedBy(Espaces.s), verticalAlignment = Alignment.CenterVertically) {
        Button(enabled = saisie.isNotBlank(), onClick = {
            traiter(saisie)
            saisie = ""
        }) { Text(if (enQuestion) "Valider" else "Ajouter") }
        OutlinedButton(enabled = occupe == null || occupe == Ecoute.ENREGISTREUR, onClick = { vm.dicter(traiter) }) {
            Text(libelleDicter(occupe))
        }
        if (enQuestion) TextButton(onClick = vm::annuler) { Text("Annuler") }
    }
    message?.let { Text(it, style = MaterialTheme.typography.bodySmall) }
}

private fun libelleDicter(occupe: String?) =
    when (occupe) {
        Ecoute.ENREGISTREUR -> "Terminer"
        null -> "Dicter"
        else -> "Écoute en cours"
    }

/** La fiche à confirmer, puis le formulaire complet si l'on veut modifier. */
@Composable
private fun FenetresAjout(vm: EnregistreurViewModel) {
    val proposition by vm.proposition.collectAsStateWithLifecycle()
    var fiche by remember { mutableStateOf(false) }
    val p = proposition ?: return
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
