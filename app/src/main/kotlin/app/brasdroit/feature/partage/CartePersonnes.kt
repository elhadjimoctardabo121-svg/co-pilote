package app.brasdroit.feature.partage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.domain.partage.EtatLien
import app.brasdroit.domain.partage.EtatPartage
import app.brasdroit.domain.partage.Partage
import app.brasdroit.domain.partage.Sens
import app.brasdroit.partage.NotificationsPartage
import app.brasdroit.ui.theme.Espaces

/** En haut de Tâches : les tâches à accepter, puis « Mes personnes », repliée sur une ligne. */
@Composable
fun CartePersonnes(vm: PartageViewModel = hiltViewModel()) {
    if (!vm.disponible) return
    val personnes by vm.personnes.collectAsStateWithLifecycle()
    var ouverte by rememberSaveable { mutableStateOf(false) }
    var fiche by rememberSaveable { mutableStateOf<Long?>(null) }
    Column(verticalArrangement = Arrangement.spacedBy(Espaces.m)) {
        TachesAAccepter(vm)
        Card(
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            shape = RoundedCornerShape(18.dp),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .clickable(onClickLabel = if (ouverte) "Replier" else "Ouvrir") { ouverte = !ouverte }
                        .padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    if (personnes.isEmpty()) "Ajouter une personne" else "Mes personnes · ${personnes.size}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    if (ouverte) "Replier" else "Ouvrir",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                )
            }
            if (ouverte) Interieur(vm, personnes) { fiche = it }
        }
    }
    personnes.firstOrNull { it.id == fiche }?.let { FichePersonne(it, vm) { fiche = null } }
}

@Composable
private fun Interieur(
    vm: PartageViewModel,
    personnes: List<Personne>,
    onPersonne: (Long) -> Unit,
) {
    var ajouter by remember { mutableStateOf(false) }
    var code by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp),
        verticalArrangement = Arrangement.spacedBy(Espaces.s),
    ) {
        if (personnes.isEmpty()) {
            Text(
                "Confiez une tâche à quelqu'un qui a CO-PILOTE : la personne accepte ou refuse, et vous êtes " +
                    "prévenu quand c'est fait.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        personnes.forEach { p ->
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(modifier = Modifier.fillMaxWidth().clickable { onPersonne(p.id) }.padding(vertical = Espaces.s)) {
                Text(p.nom.ifEmpty { "Sans nom" }, style = MaterialTheme.typography.titleSmall)
                Text(p.resume, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary)
            }
        }
        Button(onClick = { ajouter = true }, modifier = Modifier.fillMaxWidth()) { Text("Ajouter une personne") }
        OutlinedButton(onClick = { code = true }, modifier = Modifier.fillMaxWidth()) { Text("J'ai reçu un code") }
    }
    if (ajouter) DialogueInviter(vm) { ajouter = false }
    if (code) DialogueCode(vm) { code = false }
}

/** Chaque tâche qu'on me confie et à laquelle je n'ai pas répondu. Affichée aussi sur Aujourd'hui. */
@Composable
fun TachesAAccepter(vm: PartageViewModel = hiltViewModel()) {
    val personnes by vm.personnes.collectAsStateWithLifecycle()
    personnes.forEach { personne ->
        personne.partages
            .filter { it.sens == Sens.RECUE && it.etat == EtatPartage.PROPOSEE }
            .forEach { Proposition(personne.nom, it) { oui -> vm.repondre(it.id, oui) } }
    }
}

@Composable
private fun Proposition(
    nom: String,
    p: Partage,
    onReponse: (Boolean) -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.secondary),
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text(
                "$nom vous confie une tâche",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.secondary,
            )
            Text(p.contenu.titre, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text(
                NotificationsPartage.quand(p).replaceFirstChar(Char::uppercase),
                style = MaterialTheme.typography.bodySmall,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
                Button(onClick = { onReponse(true) }, modifier = Modifier.weight(1f)) { Text("Accepter") }
                OutlinedButton(onClick = { onReponse(false) }, modifier = Modifier.weight(1f)) { Text("Refuser") }
            }
        }
    }
}

/** Sous une tâche : à qui elle est confiée, de qui elle vient, et « Confier » s'il y a quelqu'un. */
@Composable
fun LignePartage(
    tacheId: Long,
    vm: PartageViewModel = hiltViewModel(),
) {
    val personnes by vm.personnes.collectAsStateWithLifecycle()
    var choisir by remember { mutableStateOf(false) }
    val liens = personnes.flatMap { p -> p.partages.filter { it.tacheId == tacheId }.map { p to it } }
    val recue = liens.firstOrNull { (_, p) -> p.sens == Sens.RECUE }
    val confiee = liens.filter { (_, p) -> p.sens == Sens.ENVOYEE }.maxByOrNull { (_, p) -> p.majLe }
    val textes =
        listOfNotNull(
            recue?.let { (qui, _) -> "Confiée par ${qui.nom}" },
            confiee?.let { (qui, p) -> "Confiée à ${qui.nom} · ${etatCourt(p)}" },
        )
    val confiable = confiee?.second?.etat?.ouvert != true && personnes.any { it.etat == EtatLien.ACTIF }
    if (textes.isEmpty() && !confiable) return
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            textes.joinToString("\n"),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.weight(1f),
        )
        if (confiable) TextButton(onClick = { if (vm.peutConfier()) choisir = true }) { Text("Confier") }
    }
    if (choisir) ChoixPersonne(tacheId, personnes.filter { it.etat == EtatLien.ACTIF }, vm) { choisir = false }
}

private fun etatCourt(p: Partage): String =
    when (p.etat) {
        EtatPartage.PROPOSEE -> "en attente de sa réponse"
        EtatPartage.ACCEPTEE -> "acceptée"
        EtatPartage.REFUSEE -> "refusée"
        EtatPartage.FAITE -> "faite"
        EtatPartage.ANNULEE -> "reprise"
    }
