package app.brasdroit.feature.aujourdhui

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.R
import app.brasdroit.domain.planning.NiveauCharge
import app.brasdroit.domain.planning.Phrases
import app.brasdroit.ui.theme.Espaces
import app.brasdroit.voix.EtatVoix
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun EcranAujourdhui(
    modifier: Modifier = Modifier,
    viewModel: AujourdhuiViewModel = hiltViewModel(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val reponse by viewModel.reponse.collectAsStateWithLifecycle()
    val etatVoix by viewModel.etatVoix.collectAsStateWithLifecycle()
    val lanceur =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { viewModel.permissionChangee() }
    LifecycleResumeEffect(Unit) {
        viewModel.permissionChangee()
        onPauseOrDispose {}
    }

    Box(modifier = modifier.fillMaxSize().padding(horizontal = Espaces.l)) {
        val e = etat
        if (e == null) {
            Text("Chargement…", modifier = Modifier.align(Alignment.Center))
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(Espaces.m),
                modifier = Modifier.fillMaxSize(),
            ) {
                item { EnTete(e) }
                item { CarteVoix(reponse, etatVoix, viewModel::commander, viewModel::silence) }
                if (!e.agendaAutorise) {
                    item { CarteAgenda { lanceur.launch(Manifest.permission.READ_CALENDAR) } }
                }
                item { CarteProchain(e, viewModel.parametres.zone) }
                item { CarteCharge(e) }
                items(e.plan.propositions) { proposition ->
                    Text("• ${proposition.phrase}", style = MaterialTheme.typography.bodyMedium)
                }
                if (e.plan.conflits.isNotEmpty()) {
                    item {
                        Text(
                            "Attention : ${e.plan.conflits.size} conflit(s) dans l'agenda.",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                        )
                    }
                }
                item { Text("Votre journée", style = MaterialTheme.typography.titleMedium) }
                if (e.lignes.isEmpty()) {
                    item { Text("Rien de prévu aujourd'hui.", style = MaterialTheme.typography.bodyLarge) }
                }
                items(e.lignes) { LigneJourneeVue(it, viewModel.parametres.zone) }
                item { Spacer(Modifier.size(88.dp)) }
            }
        }

        // Micro permanent : inerte tant que la voix (P2) n'est pas branchée.
        FloatingActionButton(
            onClick = {},
            modifier =
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(bottom = Espaces.l)
                    .size(64.dp)
                    .semantics { contentDescription = "Micro, bientôt disponible" },
        ) {
            Icon(painterResource(R.drawable.ic_micro), contentDescription = null)
        }
    }
}

@Composable
private fun EnTete(e: EtatAujourdhui) {
    val jour =
        e.date.dayOfWeek
            .getDisplayName(TextStyle.FULL, Locale.FRENCH)
            .replaceFirstChar { it.uppercase() }
    val date = e.date.format(DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH))
    Column(modifier = Modifier.padding(top = Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
        Text("Aujourd'hui", style = MaterialTheme.typography.headlineMedium)
        Text("$jour $date", style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun CarteAgenda(onAutoriser: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Agenda non connecté", style = MaterialTheme.typography.titleMedium)
            Text(
                "Pour voir vos événements, l'application lit en lecture seule l'agenda déjà présent sur ce " +
                    "téléphone. Rien n'est envoyé sur Internet.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onAutoriser, modifier = Modifier.padding(top = Espaces.xs)) {
                Text("Autoriser la lecture de l'agenda")
            }
        }
    }
}

@Composable
private fun CarteProchain(
    e: EtatAujourdhui,
    zone: java.time.ZoneId,
) {
    Card {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
            Text("Prochain événement", style = MaterialTheme.typography.labelLarge)
            val p = e.prochain
            if (p == null) {
                Text("Aucun événement à venir aujourd'hui.", style = MaterialTheme.typography.bodyLarge)
            } else {
                Text(p.titre, style = MaterialTheme.typography.titleLarge)
                val rebours = Phrases.compteARebours(e.maintenant, p.debut, p.fin, zone)
                Text(
                    "${Phrases.heure(p.debut, zone)}–${Phrases.heure(p.fin, zone)} · $rebours",
                    style = MaterialTheme.typography.bodyLarge,
                )
            }
        }
    }
}

@Composable
private fun CarteCharge(e: EtatAujourdhui) {
    val c = e.plan.charge
    val libelle =
        when (c.niveau) {
            NiveauCharge.LEGERE -> "Journée légère"
            NiveauCharge.NORMALE -> "Journée normale"
            NiveauCharge.CHARGEE -> "Journée chargée"
            NiveauCharge.SURCHARGE -> "Surcharge : tout ne tiendra pas"
        }
    Card {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
            Text(libelle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "À faire : ${duree(c.minutesDemandees)} · temps utilisable : ${duree(c.minutesUtilisables)} " +
                    "(sur ${duree(c.minutesLibres)} libres, marge de 15 % réservée).",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun LigneJourneeVue(
    ligne: LigneJournee,
    zone: java.time.ZoneId,
) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Espaces.m)) {
        val horaire =
            if (ligne.toutLaJournee) {
                "Journée"
            } else {
                "${Phrases.heure(ligne.debut, zone)}\n${Phrases.heure(ligne.fin, zone)}"
            }
        Text(horaire, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(56.dp))
        Column(modifier = Modifier.weight(1f)) {
            val type = if (ligne.estEvenement) "Événement" else "Tâche"
            Text(ligne.titre, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("$type · ${ligne.detail}", style = MaterialTheme.typography.bodySmall)
        }
    }
}

private fun duree(minutes: Long): String {
    val h = minutes / 60
    val m = minutes % 60
    return when {
        h == 0L -> "$m min"
        m == 0L -> "$h h"
        else -> "$h h ${m.toString().padStart(2, '0')}"
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CarteVoix(
    reponse: String?,
    etatVoix: EtatVoix,
    onCommande: (String) -> Unit,
    onSilence: () -> Unit,
) {
    var saisie by remember { mutableStateOf("") }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Votre bras droit", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            reponse?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            when (etatVoix) {
                EtatVoix.VOIX_FRANCAISE_ABSENTE ->
                    Text(
                        "Aucune voix française installée : réglages Android > Synthèse vocale.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                EtatVoix.INDISPONIBLE ->
                    Text(
                        "Synthèse vocale indisponible.",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                else -> Unit
            }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
                OutlinedButton(onClick = { onCommande("ma journée") }) { Text("Ma journée") }
                OutlinedButton(onClick = { onCommande("quoi maintenant") }) { Text("Quoi maintenant ?") }
                OutlinedButton(onClick = onSilence) { Text("Silence") }
            }
            OutlinedTextField(
                value = saisie,
                onValueChange = { saisie = it },
                label = { Text("Écrire une commande") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                enabled = saisie.isNotBlank(),
                onClick = {
                    onCommande(saisie)
                    saisie = ""
                },
            ) { Text("Envoyer") }
        }
    }
}
