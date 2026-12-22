package app.brasdroit.feature.aujourdhui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import app.brasdroit.feature.demarrage.AssistantAutorisations
import app.brasdroit.feature.enregistreur.CarteAjoutEvenement
import app.brasdroit.feature.enregistreur.EnregistreurViewModel
import app.brasdroit.feature.questions.CarteQuestions
import app.brasdroit.ui.theme.Espaces
import app.brasdroit.voix.Ecoute
import app.brasdroit.voix.EtatEcoute
import app.brasdroit.voix.EtatModele
import app.brasdroit.voix.EtatVoix
import app.brasdroit.voix.ModeleVocal

@Composable
fun EcranAujourdhui(
    modifier: Modifier = Modifier,
    onCalendrier: () -> Unit = {},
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

    var detail by remember { mutableStateOf(false) }
    var cloche by remember { mutableStateOf(false) }
    val liste = rememberLazyListState()
    DemandeDuWidget(pont, liste)
    Box(modifier = modifier.fillMaxSize().padding(horizontal = Espaces.l)) {
        val e = etat
        if (e == null) {
            Text("Chargement…", modifier = Modifier.align(Alignment.Center))
        } else {
            val zone = viewModel.parametres.zone
            val points = pointsARegler(e, ecriture, pont.etat.modele)
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(Espaces.m),
                modifier = Modifier.fillMaxSize(),
                state = liste,
            ) {
                item { EnTeteA(e) { cloche = true } }
                item { LigneARegler(points, detail) { detail = true } }
                item { CarteProchainA(e, zone) }
                item { Chiffres(chiffresDuJour(e, zone)) }
                item { TitreJournee(onCalendrier, e.lignes.isEmpty()) }
                items(e.lignes) { LigneJourneeVue(it, zone, it.titre == e.prochain?.titre) }
                item { InfosJournee(e) }
                item { CarteNotesDuJour() }
                if (BuildConfig.GMAIL_DISPONIBLE) item { CarteCourriels() }
                item { CarteQuestions(onQuestion = pont.actions.onCommande) }
                item { CarteAjoutEvenement(pont.actions.onCommande) }
                item { Spacer(Modifier.size(120.dp)) }
            }
            if (detail) {
                ReglagesNecessaires(e, ecriture, pont, { lanceur.launch(droitsAgenda) }) {
                    detail = false
                    viewModel.permissionChangee()
                }
            }
            if (cloche) {
                ListeSimple(
                    "Prochains rappels",
                    prochainsRappels(e, zone, viewModel.horaires),
                ) { cloche = false }
            }
        }
        BulleReponse(pont.etat, pont.actions, Modifier.align(Alignment.BottomCenter).padding(bottom = 96.dp))
        BoutonMicro(pont)
    }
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
        Icon(
            painterResource(if (pont.etat.enEcoute) R.drawable.ic_arret else R.drawable.ic_micro),
            contentDescription = null,
        )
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
    val occupe by viewModel.occupePar.collectAsStateWithLifecycle()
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
        etat =
            EtatVocal(
                reponse,
                etatVoix,
                etatEcoute,
                partiel,
                etatModele,
                progression,
                confirmation,
                parCarte = occupe == Ecoute.ENREGISTREUR,
            ),
        actions =
            ActionsVocales(
                onCommande = viewModel::commander,
                onSilence = viewModel::silence,
                onImporter = { lanceurModele.launch(arrayOf("application/zip", "application/octet-stream")) },
                onTelecharger = { gros ->
                    viewModel.preparerModele(null, if (gros) ModeleVocal.GROS else ModeleVocal.PETIT)
                },
                onRepondre = viewModel::repondre,
                onTerminer = viewModel::micro,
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
    ensuite: Boolean,
) {
    val passee = ligne.fin.isBefore(java.time.Instant.now())
    val couleur = if (passee) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onBackground
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = Espaces.xs),
        horizontalArrangement = Arrangement.spacedBy(Espaces.m),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val horaire = if (ligne.toutLaJournee) "Journée" else Phrases.heure(ligne.debut, zone)
        Text(horaire, style = MaterialTheme.typography.labelLarge, color = couleur, modifier = Modifier.width(52.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                ligne.titre,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (ensuite) FontWeight.Bold else FontWeight.Normal,
                color = couleur,
                textDecoration = if (passee) androidx.compose.ui.text.style.TextDecoration.LineThrough else null,
            )
            if (!ligne.estEvenement) {
                Text(
                    "Tâche · ${ligne.detail}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (ensuite) {
            Text(
                "ensuite",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimary,
                modifier =
                    Modifier
                        .background(
                            MaterialTheme.colorScheme.secondary,
                            RoundedCornerShape(50),
                        ).padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

/** Ce qui demande votre attention, en mots courts (la ligne orangée). */
@Composable
private fun pointsARegler(
    e: EtatAujourdhui,
    ecriture: Boolean,
    modele: EtatModele,
): List<String> {
    val contexte = LocalContext.current
    return buildList {
        if (!app.brasdroit.feature.demarrage.EtatAutorisations
                .lire(contexte)
                .complet
        ) {
            add("autorisations")
        }
        if (!e.agendaAutorise) {
            add("agenda non autorisé")
        } else if (!ecriture) {
            add("ajout à l'agenda")
        }
        if (modele ==
            EtatModele.IMPORT_EN_COURS
        ) {
            add("installation de la voix")
        } else if (modele !=
            EtatModele.PRET
        ) {
            add("voix à activer")
        }
        if (!aLeDroitMicro(contexte)) add("micro")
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
    /** Vrai quand c'est la carte « Ajouter un événement » qui écoute : elle affiche elle-même la dictée. */
    val parCarte: Boolean = false,
) {
    val enEcoute get() = ecoute != EtatEcoute.INACTIVE && ecoute != EtatEcoute.ERREUR

    /** La bulle ne montre que l'écoute du micro principal ; sinon elle masquerait la carte et son « Terminer ». */
    val ecouteBulle get() = enEcoute && !parCarte
}

private class ActionsVocales(
    val onCommande: (String) -> Unit,
    val onSilence: () -> Unit,
    val onImporter: () -> Unit,
    val onTelecharger: (Boolean) -> Unit,
    val onRepondre: (Boolean) -> Unit,
    val onTerminer: () -> Unit,
)

/**
 * La bulle de réponse, au-dessus du micro : elle n'apparaît que lorsqu'il y a quelque chose à dire (réponse,
 * écoute en cours, confirmation), puis se referme (« Fermer »), ce qui coupe aussi la voix.
 */
@Composable
private fun BulleReponse(
    etat: EtatVocal,
    actions: ActionsVocales,
    modifier: Modifier,
) {
    if (etat.reponse == null && !etat.ecouteBulle && etat.confirmation == null) return
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(modifier = Modifier.padding(Espaces.m), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Etiquette("CO-PILOTE", Modifier.weight(1f))
                TextButton(onClick = actions.onSilence) { Text("✕ Fermer") }
            }
            if (etat.ecouteBulle) EtatDuMicro(etat)
            if (etat.ecouteBulle) {
                Button(
                    onClick = actions.onTerminer,
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Terminer l'enregistrement") }
            }
            etat.reponse?.let { Text(it, style = MaterialTheme.typography.bodyLarge) }
            etat.confirmation?.let { Confirmer(it, actions.onRepondre) }
        }
    }
}

/** Sous la journée : charge, conseils, conflits et tâches non placées, seulement s'il y a quelque chose à dire. */
@Composable
private fun InfosJournee(e: EtatAujourdhui) {
    Column(verticalArrangement = Arrangement.spacedBy(Espaces.m)) {
        if (e.plan.charge.niveau == NiveauCharge.CHARGEE ||
            e.plan.charge.niveau == NiveauCharge.SURCHARGE
        ) {
            CarteCharge(e)
        }
        e.plan.propositions.forEach { Text("• ${it.phrase}", style = MaterialTheme.typography.bodyMedium) }
        if (e.plan.conflits.isNotEmpty()) {
            Text(
                "Attention : ${e.plan.conflits.size} conflit(s) dans l'agenda.",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.tertiary,
            )
        }
        if (e.plan.nonPlacees.isNotEmpty()) CarteNonPlacees(e.plan.nonPlacees)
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

/** Dans « Pour que tout fonctionne » : l'agenda, le micro et la voix, chacun avec son bouton. */
@Composable
private fun ReglagesDeLApplication(
    e: EtatAujourdhui,
    ecriture: Boolean,
    pont: PontVocal,
    onAgenda: () -> Unit,
) {
    val contexte = LocalContext.current
    val micro =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    Column(verticalArrangement = Arrangement.spacedBy(Espaces.m)) {
        when {
            !e.agendaAutorise -> CarteAgenda(onAgenda)
            !ecriture -> CarteEcritureAgenda(onAgenda)
            else -> LigneOk("Agenda", "Lecture et ajout d'événements.")
        }
        if (aLeDroitMicro(contexte)) {
            LigneOk("Micro", "Pour vous écouter quand vous touchez le micro.")
        } else {
            Card {
                Column(Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
                    Text("Micro", style = MaterialTheme.typography.titleMedium)
                    Text("Pour vous écouter quand vous touchez le micro.", style = MaterialTheme.typography.bodyMedium)
                    OutlinedButton(onClick = { micro.launch(Manifest.permission.RECORD_AUDIO) }) { Text("Autoriser") }
                }
            }
        }
        if (pont.etat.modele == EtatModele.PRET) {
            LigneOk("Voix", "Reconnaissance vocale en français, sur le téléphone.")
        } else {
            Card {
                Column(Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
                    Avertissements(pont.etat, pont.actions.onImporter, pont.actions.onTelecharger)
                }
            }
        }
    }
}

/** « Pour que tout fonctionne » ouvert depuis l'encadré d'Aujourd'hui : autorisations, agenda, micro, voix. */
@Composable
private fun ReglagesNecessaires(
    e: EtatAujourdhui,
    ecriture: Boolean,
    pont: PontVocal,
    onAgenda: () -> Unit,
    onFermer: () -> Unit,
) {
    AssistantAutorisations(onFermer = onFermer, enPlus = { ReglagesDeLApplication(e, ecriture, pont, onAgenda) })
}

/** Le widget a demandé de parler (micro) ou d'ajouter un événement (on descend jusqu'à la carte). */
@Composable
private fun DemandeDuWidget(
    pont: PontVocal,
    liste: androidx.compose.foundation.lazy.LazyListState,
    vm: app.brasdroit.widget.WidgetViewModel = hiltViewModel(),
) {
    val demande by vm.demande.collectAsStateWithLifecycle()
    LaunchedEffect(demande) {
        when (demande) {
            app.brasdroit.widget.DemandesWidget.MICRO -> pont.surMicro()
            app.brasdroit.widget.DemandesWidget.EVENEMENT ->
                liste.animateScrollToItem((liste.layoutInfo.totalItemsCount - 2).coerceAtLeast(0))
            else -> return@LaunchedEffect
        }
        vm.traitee()
    }
}
