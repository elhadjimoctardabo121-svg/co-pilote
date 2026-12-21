package app.brasdroit.feature.taches

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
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
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.R
import app.brasdroit.domain.planning.Phrases
import app.brasdroit.domain.planning.Tache
import app.brasdroit.domain.voix.Brouillon
import app.brasdroit.domain.voix.Confirmation
import app.brasdroit.domain.voix.ReponsesAgenda
import app.brasdroit.domain.voix.TypeActivite
import app.brasdroit.feature.activite.ChoixDate
import app.brasdroit.feature.activite.ChoixHeure
import app.brasdroit.feature.activite.Deroulant
import app.brasdroit.feature.activite.FormulaireActivite
import app.brasdroit.feature.commun.BandeauAnnuler
import app.brasdroit.ui.theme.Espaces
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime

/** Les tâches en une seule liste qui défile, regroupées par catégorie, avec un filtre et la planification. */
@Composable
fun EcranTaches(
    modifier: Modifier = Modifier,
    viewModel: TachesViewModel = hiltViewModel(),
) {
    val taches by viewModel.taches.collectAsStateWithLifecycle()
    var nouvelle by remember { mutableStateOf(false) }
    var filtre by remember { mutableStateOf<String?>(null) }
    var aPlanifier by remember { mutableStateOf<Tache?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    val maintenant = Instant.now()
    val aujourdhui = maintenant.atZone(viewModel.zone).toLocalDate()

    var tri by rememberSaveable { mutableStateOf(Tri.ECHEANCE) }
    var aModifier by remember { mutableStateOf<Tache?>(null) }
    val annulable by viewModel.annulable.collectAsStateWithLifecycle()
    val carte: @Composable (Tache) -> Unit = { t ->
        CarteTache(
            tache = t,
            echeance = Phrases.echeance(t.echeance, maintenant, viewModel.zone),
            onFait = { viewModel.terminer(t.id) },
            onDemain = { viewModel.reporterADemain(t.id) },
            onPlanifier = { aPlanifier = t },
            onModifier = { aModifier = t },
        )
    }

    Box(modifier = modifier.fillMaxSize().padding(horizontal = Espaces.l)) {
        val liste = taches
        LazyColumn(verticalArrangement = Arrangement.spacedBy(Espaces.m), modifier = Modifier.fillMaxSize()) {
            item { EnTete(message) }
            when {
                liste == null -> item { Text("Chargement…") }
                liste.isEmpty() -> item { Text("Aucune tâche en cours. Ajoutez-en une avec le bouton +.") }
                else -> {
                    item { ChoixTri(tri) { tri = it } }
                    contenu(liste, tri, filtre, { filtre = it }, viewModel::ordonner, carte)
                }
            }
            item { Spacer(Modifier.size(88.dp)) }
        }

        BandeauAnnuler(
            annulable,
            viewModel::annuler,
            viewModel::oublier,
            Modifier.align(Alignment.BottomStart).padding(bottom = Espaces.l, end = 88.dp),
        )
        BoutonAjouter(Modifier.align(Alignment.BottomEnd)) { nouvelle = true }
    }
    aModifier?.let { t ->
        DialogueModifier(t, viewModel.zone, { viewModel.modifier(t.id, it) }, onFermer = { aModifier = null })
    }

    if (nouvelle) {
        FormulaireActivite(
            initial = Brouillon(type = TypeActivite.TACHE, date = aujourdhui),
            typeFixe = TypeActivite.TACHE,
            onFermer = {
                nouvelle = false
                if (it != null) message = it
            },
        )
    }
    aPlanifier?.let { t ->
        DialoguePlanifier(t, viewModel, onFermer = { aPlanifier = null })
    }
}

@Composable
private fun EnTete(message: String?) {
    Text("Tâches", style = MaterialTheme.typography.headlineMedium, modifier = Modifier.padding(top = Espaces.l))
    message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold) }
}

@Composable
private fun BoutonAjouter(
    modifier: Modifier,
    onClick: () -> Unit,
) {
    FloatingActionButton(
        onClick = onClick,
        modifier =
            modifier
                .padding(bottom = Espaces.l)
                .size(64.dp)
                .semantics { contentDescription = "Ajouter une tâche" },
    ) {
        Icon(painterResource(R.drawable.ic_ajouter), contentDescription = null)
    }
}

/** Par échéance : regroupées par catégorie ; par priorité : une seule liste ; mon ordre : glisser-déposer. */
private fun LazyListScope.contenu(
    liste: List<Tache>,
    tri: Tri,
    filtre: String?,
    onFiltre: (String?) -> Unit,
    onOrdre: (List<Long>) -> Unit,
    carte: @Composable (Tache) -> Unit,
) {
    when (tri) {
        Tri.ECHEANCE -> {
            item {
                val noms = listOf<String?>(null) + liste.map { it.categorie }.distinct().sorted()
                Deroulant("Catégorie", noms, filtre, { it ?: "Toutes" }, onFiltre)
            }
            groupes(liste, filtre, carte)
        }
        Tri.PRIORITE -> items(parPriorite(liste), key = { it.id }) { carte(it) }
        Tri.ORDRE -> listeOrdonnee(parOrdre(liste), onOrdre, carte)
    }
}

/** Une section par catégorie : échéance la plus proche d'abord, puis la plus urgente. */
private fun LazyListScope.groupes(
    liste: List<Tache>,
    filtre: String?,
    carte: @Composable (Tache) -> Unit,
) {
    liste
        .filter { filtre == null || it.categorie == filtre }
        .groupBy { it.categorie }
        .toSortedMap()
        .forEach { (categorie, dans) ->
            item {
                Text(
                    "$categorie (${dans.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                )
            }
            items(dans.sortedWith(compareBy<Tache> { it.echeance ?: Instant.MAX }.thenByDescending { it.importance })) {
                carte(it)
            }
        }
}

/** Choisir la date et l'heure d'une tâche existante. */
@Composable
private fun DialoguePlanifier(
    t: Tache,
    vm: TachesViewModel,
    onFermer: () -> Unit,
) {
    val actuelle = t.echeance?.atZone(vm.zone)
    var date by remember { mutableStateOf(actuelle?.toLocalDate() ?: LocalDate.now(vm.zone)) }
    var heure by remember { mutableStateOf<LocalTime?>(actuelle?.toLocalTime()) }
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text("Planifier « ${t.titre} »") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Espaces.m)) {
                ChoixDate("Date", date, { d -> d?.let { ReponsesAgenda.jourDit(it) } ?: "Choisir" }) { d ->
                    d?.let {
                        date =
                            it
                    }
                }
                ChoixHeure(heure, heure?.let { Confirmation.heureDite(it) } ?: "Dans la journée", "Dans la journée") {
                    heure =
                        it
                }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                vm.planifier(t.id, date, heure)
                onFermer()
            }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onFermer) { Text("Annuler") } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CarteTache(
    tache: Tache,
    echeance: String,
    onFait: () -> Unit,
    onDemain: () -> Unit,
    onPlanifier: () -> Unit,
    onModifier: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
            Text(tache.titre, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "${tache.dureeMinutes} min · priorité ${tache.importance}/5",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(echeance, style = MaterialTheme.typography.bodyMedium)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(Espaces.s),
                modifier = Modifier.padding(top = Espaces.s),
            ) {
                OutlinedButton(onClick = onFait) { Text("Fait") }
                OutlinedButton(onClick = onPlanifier) { Text("Planifier") }
                OutlinedButton(onClick = onDemain) { Text("Demain") }
                OutlinedButton(onClick = onModifier) { Text("Modifier") }
            }
        }
    }
}
