package app.brasdroit.feature.aujourdhui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.BuildConfig
import app.brasdroit.R
import app.brasdroit.domain.planning.NiveauCharge
import app.brasdroit.domain.planning.Phrases
import app.brasdroit.domain.voix.Commande
import app.brasdroit.domain.voix.Confirmation
import app.brasdroit.feature.courriels.CarteCourriels
import app.brasdroit.feature.demarrage.AssistantAuPremierLancement
import app.brasdroit.feature.demarrage.BandeauAutorisations
import app.brasdroit.feature.enregistreur.Enregistreur
import app.brasdroit.feature.enregistreur.EnregistreurViewModel
import app.brasdroit.feature.questions.CarteQuestions
import app.brasdroit.feature.reglages.CarteMiseEnRoute
import app.brasdroit.ui.theme.Espaces
import app.brasdroit.voix.Ecoute
import app.brasdroit.voix.EtatEcoute
import app.brasdroit.voix.EtatModele
import app.brasdroit.voix.EtatVoix
import app.brasdroit.voix.ModeleVocal
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun EcranAujourdhui(
    modifier: Modifier = Modifier,
    viewModel: AujourdhuiViewModel = hiltViewModel(),
) {
    val etat by viewModel.etat.collectAsStateWithLifecycle()
    val pont = rememberPontVocal(viewModel)
    AssistantAuPremierLancement()
    val ecriture by viewModel.ecritureAutorisee.collectAsStateWithLifecycle()
    val lanceur =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
            viewModel.permissionChangee()
        }
    val droitsAgenda = arrayOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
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
                item { BandeauAutorisations() }
                item { CarteVoix(pont.etat, pont.actions) }
                item { CarteMiseEnRoute() }
                if (!e.agendaAutorise) {
                    item { CarteAgenda { lanceur.launch(droitsAgenda) } }
                } else if (!ecriture) {
                    item { CarteEcritureAgenda { lanceur.launch(droitsAgenda) } }
                }
                item { CarteNotesDuJour() }
                item { CarteProchain(e, viewModel.parametres.zone) }
                item { CarteCharge(e) }
                if (e.plan.nonPlacees.isNotEmpty()) item { CarteNonPlacees(e.plan.nonPlacees) }
                if (BuildConfig.GMAIL_DISPONIBLE) item { CarteCourriels() }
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
                item { Spacer(Modifier.size(170.dp)) }
            }
        }

        BasDEcran(pont)
    }
}

/** En bas : l'enregistreur d'événements à gauche, le micro de l'assistant à droite. */
@Composable
private fun BoxScope.BasDEcran(pont: PontVocal) {
    Enregistreur(Modifier.align(Alignment.BottomStart).padding(bottom = Espaces.l, end = 88.dp))
    BoutonMicro(pont)
}

@Composable
private fun BoxScope.BoutonMicro(
    pont: PontVocal,
    enregistreur: EnregistreurViewModel = hiltViewModel(),
) {
    // Un seul micro pour deux usages : quand l'enregistreur écoute, ce bouton est grisé (« écoute en cours »).
    val occupe by enregistreur.occupePar.collectAsStateWithLifecycle()
    val grise = occupe == Ecoute.ENREGISTREUR
    FloatingActionButton(
        onClick = pont.surMicro,
        containerColor =
            if (grise) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.primaryContainer,
        modifier =
            Modifier
                .align(Alignment.BottomEnd)
                .padding(bottom = Espaces.l)
                .size(64.dp)
                .semantics {
                    contentDescription =
                        when {
                            grise -> "Écoute en cours (enregistreur)"
                            pont.etat.enEcoute -> "Terminer la dictée"
                            else -> "Parler à l'assistant"
                        }
                },
    ) {
        Icon(painterResource(R.drawable.ic_micro), contentDescription = null)
    }
}

/** Réunit l'état vocal, les actions de la carte et le geste du micro (permission comprise). */
private class PontVocal(
    val etat: EtatVocal,
    val actions: ActionsVocales,
    val surMicro: () -> Unit,
)

@Composable
private fun rememberPontVocal(viewModel: AujourdhuiViewModel): PontVocal {
    val reponse by viewModel.reponse.collectAsStateWithLifecycle()
    val etatVoix by viewModel.etatVoix.collectAsStateWithLifecycle()
    val etatEcoute by viewModel.etatEcoute.collectAsStateWithLifecycle()
    val partiel by viewModel.partiel.collectAsStateWithLifecycle()
    val etatModele by viewModel.etatModele.collectAsStateWithLifecycle()
    val confirmation by viewModel.confirmation.collectAsStateWithLifecycle()
    val progression by viewModel.progressionModele.collectAsStateWithLifecycle()
    val contexte = LocalContext.current
    val lanceurMicro =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { accorde ->
            if (accorde) viewModel.micro()
        }
    val lanceurModele =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) viewModel.preparerModele(uri)
        }
    return PontVocal(
        etat = EtatVocal(reponse, etatVoix, etatEcoute, partiel, etatModele, progression, confirmation),
        actions =
            ActionsVocales(
                onCommande = viewModel::commander,
                onSilence = viewModel::silence,
                onImporter = { lanceurModele.launch(arrayOf("application/zip", "application/octet-stream")) },
                onTelecharger = { gros ->
                    viewModel.preparerModele(null, if (gros) ModeleVocal.GROS else ModeleVocal.PETIT)
                },
                onRepondre = viewModel::repondre,
            ),
        surMicro = {
            if (aLeDroitMicro(contexte)) viewModel.micro() else lanceurMicro.launch(Manifest.permission.RECORD_AUDIO)
        },
    )
}

private fun aLeDroitMicro(contexte: Context) =
    ContextCompat.checkSelfPermission(contexte, Manifest.permission.RECORD_AUDIO) ==
        PackageManager.PERMISSION_GRANTED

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
                "Pour voir vos événements, l'application lit l'agenda déjà présent sur ce téléphone, Google Agenda " +
                    "compris. Elle peut aussi y ajouter les événements que vous créez à la voix. Elle ne modifie " +
                    "ni ne supprime jamais rien, et n'envoie rien sur Internet : c'est le téléphone qui se " +
                    "synchronise avec Google.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onAutoriser, modifier = Modifier.padding(top = Espaces.xs)) {
                Text("Autoriser l'agenda")
            }
        }
    }
}

@Composable
private fun CarteEcritureAgenda(onAutoriser: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Envoyer vos événements dans Google Agenda", style = MaterialTheme.typography.titleMedium)
            Text(
                "Autorisez CO-PILOTE à ajouter dans l'agenda du téléphone les événements créés à la voix. Ils " +
                    "apparaissent alors dans Google Agenda, avec leurs rappels. Rien d'autre n'est modifié.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = onAutoriser, modifier = Modifier.padding(top = Espaces.xs)) {
                Text("Autoriser l'ajout d'événements")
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
                "Vos tâches prévues : ${duree(c.minutesDemandees)}.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Text(
                "Temps libre pour les faire : ${duree(c.minutesUtilisables)} " +
                    "(le reste de la journée est pris par votre agenda, plus 15 % gardés pour les imprévus).",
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

/** Tout ce que la carte vocale affiche : une seule valeur, pour ne pas multiplier les paramètres. */
private class EtatVocal(
    val reponse: String?,
    val voix: EtatVoix,
    val ecoute: EtatEcoute,
    val partiel: String,
    val modele: EtatModele,
    val progression: Int,
    val confirmation: Commande?,
) {
    val enEcoute get() = ecoute != EtatEcoute.INACTIVE && ecoute != EtatEcoute.ERREUR
}

private class ActionsVocales(
    val onCommande: (String) -> Unit,
    val onSilence: () -> Unit,
    val onImporter: () -> Unit,
    val onTelecharger: (Boolean) -> Unit,
    val onRepondre: (Boolean) -> Unit,
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CarteVoix(
    etat: EtatVocal,
    actions: ActionsVocales,
) {
    var saisie by remember { mutableStateOf("") }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Votre CO-PILOTE", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            etat.reponse?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            Avertissements(etat, actions.onImporter, actions.onTelecharger)
            CarteQuestions(onQuestion = actions.onCommande)
            etat.confirmation?.let { Confirmer(it, actions.onRepondre) }
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
                OutlinedButton(onClick = { actions.onCommande("quoi maintenant") }) { Text("Quoi maintenant ?") }
                OutlinedButton(onClick = actions.onSilence) { Text("Silence") }
            }
            OutlinedTextField(
                value = saisie,
                onValueChange = { saisie = it },
                label = { Text("Ou écrire une commande") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Button(
                enabled = saisie.isNotBlank(),
                onClick = {
                    actions.onCommande(saisie)
                    saisie = ""
                },
            ) { Text("Envoyer") }
        }
    }
}

@Composable
private fun Avertissements(
    etat: EtatVocal,
    onImporter: () -> Unit,
    onTelecharger: (Boolean) -> Unit,
) {
    when (etat.voix) {
        EtatVoix.VOIX_FRANCAISE_ABSENTE ->
            Text(
                "Aucune voix française installée : réglages Android > Synthèse vocale.",
                style = MaterialTheme.typography.bodyMedium,
            )
        EtatVoix.INDISPONIBLE -> Text("Synthèse vocale indisponible.", style = MaterialTheme.typography.bodyMedium)
        else -> Unit
    }
    EtatDuMicro(etat)
    when (etat.modele) {
        EtatModele.PRET ->
            if (etat.ecoute == EtatEcoute.INACTIVE && etat.confirmation == null) {
                Text(
                    "Touchez le micro et parlez, par exemple : « ajoute appeler le maçon demain », " +
                        "« ma journée », « quoi maintenant », « c'est fait ».",
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        EtatModele.IMPORT_EN_COURS ->
            Text("Import du modèle vocal en cours…", style = MaterialTheme.typography.bodyMedium)
        EtatModele.TELECHARGEMENT ->
            Text("Téléchargement du modèle vocal : ${etat.progression} %…", style = MaterialTheme.typography.bodyMedium)
        else -> ModeleAbsent(etat.modele, onImporter, onTelecharger)
    }
}

@Composable
private fun EtatDuMicro(etat: EtatVocal) {
    when (etat.ecoute) {
        EtatEcoute.CHARGEMENT -> Text("Préparation de l'écoute…", style = MaterialTheme.typography.bodyMedium)
        EtatEcoute.ECOUTE ->
            Text(
                "J'écoute… " + etat.partiel,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Bold,
            )
        EtatEcoute.ERREUR ->
            Text(
                "Écoute impossible : vérifiez que le micro est autorisé et que le modèle vocal est importé. " +
                    "Si la mémoire manque, fermez d'autres applications.",
                style = MaterialTheme.typography.bodyMedium,
            )
        EtatEcoute.INACTIVE -> Unit
    }
}

@Composable
private fun ModeleAbsent(
    etat: EtatModele,
    onImporter: () -> Unit,
    onTelecharger: (Boolean) -> Unit,
) {
    val message =
        when (etat) {
            EtatModele.EMPREINTE_INCORRECTE ->
                "Ce fichier n'est pas le modèle attendu (vosk-model-small-fr-0.22.zip) : il a été refusé."
            EtatModele.IMPORT_IMPOSSIBLE -> "Le fichier n'a pas pu être lu."
            EtatModele.TELECHARGEMENT_IMPOSSIBLE -> "Le téléchargement a échoué (réseau ?). Rien n'a été modifié."
            else ->
                "La voix n'est pas encore activée : sans elle, le micro ne peut rien comprendre. " +
                    "Le plus simple : touchez « Télécharger le modèle vocal » (42 Mo). Le téléphone contactera " +
                    "alphacephei.com une seule fois pour ce fichier, rien de vous n'est envoyé, et le fichier est " +
                    "vérifié. Sinon, importez vous-même « vosk-model-small-fr-0.22.zip »."
        }
    Text(message, style = MaterialTheme.typography.bodyMedium)
    Button(onClick = { onTelecharger(false) }) { Text("Télécharger le modèle vocal (42 Mo)") }
    OutlinedButton(onClick = { onTelecharger(true) }) { Text("Modèle précis (1,5 Go, Wi-Fi, 4 Go libres)") }
    OutlinedButton(onClick = onImporter) { Text("Importer un fichier") }
}

@Composable
private fun Confirmer(
    commande: Commande,
    onRepondre: (Boolean) -> Unit,
) {
    Text(Confirmation.question(commande), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Bold)
    Row(horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
        Button(onClick = { onRepondre(true) }) { Text("Oui") }
        OutlinedButton(onClick = { onRepondre(false) }) { Text("Non") }
    }
}
