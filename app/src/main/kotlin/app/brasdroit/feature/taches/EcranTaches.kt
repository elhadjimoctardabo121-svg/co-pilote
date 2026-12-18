package app.brasdroit.feature.taches

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Card
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import app.brasdroit.ui.theme.Espaces
import java.time.Instant

@Composable
fun EcranTaches(
    modifier: Modifier = Modifier,
    viewModel: TachesViewModel = hiltViewModel(),
) {
    val taches by viewModel.taches.collectAsStateWithLifecycle()
    val categories by viewModel.categories.collectAsStateWithLifecycle()
    var dialogue by remember { mutableStateOf(false) }
    val maintenant = Instant.now()

    Box(modifier = modifier.fillMaxSize().padding(horizontal = Espaces.l)) {
        Column(modifier = Modifier.fillMaxSize()) {
            Text(
                "Tâches",
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(top = Espaces.l, bottom = Espaces.m),
            )
            val liste = taches
            when {
                liste == null -> Text("Chargement…")
                liste.isEmpty() ->
                    Text(
                        "Aucune tâche en cours. Ajoutez-en une avec le bouton +.",
                        style = MaterialTheme.typography.bodyLarge,
                    )
                else ->
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(Espaces.m)) {
                        // Pas de clé d'élément : la liste reste en haut quand une carte change de place.
                        items(liste) { tache ->
                            CarteTache(
                                tache = tache,
                                echeance = Phrases.echeance(tache.echeance, maintenant, viewModel.zone),
                                onFait = { viewModel.terminer(tache.id) },
                                onDemain = { viewModel.reporterADemain(tache.id) },
                            )
                        }
                        item { Spacer(Modifier.size(88.dp)) }
                    }
            }
        }

        FloatingActionButton(
            onClick = { dialogue = true },
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = Espaces.l)
                    .size(64.dp)
                    .semantics { contentDescription = "Ajouter une tâche" },
        ) {
            Icon(painterResource(R.drawable.ic_ajouter), contentDescription = null)
        }
    }

    if (dialogue) {
        DialogueNouvelleTache(
            categories = categories,
            zone = viewModel.zone,
            maintenant = maintenant,
            onAnnuler = { dialogue = false },
            onAjouter = {
                viewModel.ajouter(it)
                dialogue = false
            },
        )
    }
}

@Composable
private fun CarteTache(
    tache: Tache,
    echeance: String,
    onFait: () -> Unit,
    onDemain: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
            Text(tache.titre, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "${tache.categorie} · ${tache.dureeMinutes} min · importance ${tache.importance}/5",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(echeance, style = MaterialTheme.typography.bodyMedium)
            Row(
                horizontalArrangement = Arrangement.spacedBy(Espaces.s),
                modifier = Modifier.padding(top = Espaces.s),
            ) {
                OutlinedButton(onClick = onFait) { Text("Fait") }
                OutlinedButton(onClick = onDemain) { Text("Reporter à demain") }
            }
        }
    }
}
