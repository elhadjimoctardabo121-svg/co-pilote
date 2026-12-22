package app.brasdroit.feature.demarrage

import android.Manifest
import android.content.Context
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.feature.reglages.LangageViewModel
import app.brasdroit.langage.EtatLangage
import app.brasdroit.ui.theme.Espaces
import app.brasdroit.voix.EtatPack
import app.brasdroit.voix.PackFrancais

private const val MEMOIRE = "demarrage"
private const val ASSISTANT_VU = "assistant_vu"
private const val NOTIF_DEMANDEE = "notifications_demandees"
private const val TOUT_DEMANDE = "autorisations_demandees_0_22"
private const val DEMARRAGE_INDIQUE = "demarrage_auto_indique"
private const val INDIQUE = "Indiqué comme fait par vous (le téléphone ne permet pas de le vérifier)."

/**
 * Au premier lancement, puis à CHAQUE ouverture tant que l'essentiel des rappels manque (notifications, alarmes
 * exactes, économie de batterie, volume des alarmes) : sans eux, les rappels arrivent en retard ou sans voix.
 */
@Composable
fun AssistantAuPremierLancement() {
    val contexte = LocalContext.current
    val memoire = remember { memoire(contexte) }
    var ouvert by remember {
        mutableStateOf(!memoire.getBoolean(ASSISTANT_VU, false) || !essentielPret(contexte))
    }
    if (ouvert) {
        AssistantAutorisations(onFermer = {
            memoire.edit().putBoolean(ASSISTANT_VU, true).apply()
            ouvert = false
        })
    }
}

/** Ce sans quoi un rappel peut arriver en retard ou ne pas s'entendre. */
fun essentielPret(contexte: Context): Boolean =
    EtatAutorisations.lire(contexte).complet && volumeAlarmeSuffisant(contexte)

/**
 * Un seul écran, fermé d'un geste (bouton « Fermer » ou retour). Chaque ligne indique ce qui est vraiment
 * accordé, relu auprès d'Android à chaque retour des réglages ; le reste porte un bouton vers le bon écran.
 */
@Composable
fun AssistantAutorisations(
    onFermer: () -> Unit,
    /** Lignes en plus (agenda, micro, voix) quand l'assistant est ouvert depuis l'écran Aujourd'hui. */
    enPlus: (@Composable () -> Unit)? = null,
) {
    val contexte = LocalContext.current
    val marque = remember { Marque.detecter(Build.MANUFACTURER) }
    var etat by remember { mutableStateOf(EtatAutorisations.lire(contexte)) }
    LifecycleResumeEffect(Unit) {
        etat = EtatAutorisations.lire(contexte)
        onPauseOrDispose {}
    }
    val demandeNotif =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            etat = EtatAutorisations.lire(contexte)
        }
    val memoire = remember { memoire(contexte) }
    // Toutes les fenêtres d'Android d'un coup (notifications, agenda, micro), puis la dispense de batterie.
    val toutDemander =
        rememberDemandeAutorisations {
            etat = EtatAutorisations.lire(contexte)
            if (!etat.batterie) ReglagesTelephone.batterie(contexte)
        }
    LaunchedEffect(Unit) {
        if (!memoire.getBoolean(TOUT_DEMANDE, false)) {
            memoire
                .edit()
                .putBoolean(TOUT_DEMANDE, true)
                .putBoolean(NOTIF_DEMANDEE, true)
                .apply()
            toutDemander.launch(autorisationsAndroid())
        }
    }
    Dialog(onDismissRequest = onFermer, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(Espaces.l),
                verticalArrangement = Arrangement.spacedBy(Espaces.m),
            ) {
                Text("Pour que vos rappels soient dits à l'heure", style = MaterialTheme.typography.headlineSmall)
                Text(
                    sousTitre(marque),
                    style = MaterialTheme.typography.bodyMedium,
                )
                Button(onClick = { toutDemander.launch(autorisationsAndroid()) }, modifier = Modifier.fillMaxWidth()) {
                    Text("Tout autoriser")
                }
                LignesEssentielles(etat, marque, { demandeNotif.launch(Manifest.permission.POST_NOTIFICATIONS) }) {
                    if (enPlus == null) LigneAgendaMicro { toutDemander.launch(autorisationsAndroid()) }
                }
                enPlus?.invoke()
                Text("Facultatif", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                LigneDicteePrecise()
                LigneModeleLangage()
                PiedAssistant(etat.complet && volumeAlarmeSuffisant(contexte), onFermer)
            }
        }
    }
}

/** Notifications, agenda et micro ([apresNotifications]), alarmes, batterie, démarrage auto, voix et volume. */
@Composable
private fun LignesEssentielles(
    etat: EtatAutorisations,
    marque: Marque,
    demanderNotif: () -> Unit,
    apresNotifications: @Composable () -> Unit,
) {
    val contexte = LocalContext.current
    LigneAutorisation(
        "Notifications",
        "Pour afficher et annoncer vos rappels.",
        etat.notifications,
    ) { notifications(contexte, demanderNotif) }
    apresNotifications()
    LigneAutorisation(
        "Alarmes à l'heure exacte",
        "Pour sonner à la minute près, même téléphone en veille.",
        etat.alarmesExactes,
    ) { ReglagesTelephone.alarmesExactes(contexte) }
    LigneAutorisation(
        "Économie de batterie",
        "Pour que le téléphone ne retienne pas vos rappels quand CO-PILOTE est fermé.",
        etat.batterie,
    ) { ReglagesTelephone.batterie(contexte) }
    LigneAutorisation(
        "Fonctionnement en arrière-plan",
        "Indispensable : sans lui, Android empêche CO-PILOTE de sonner et de parler quand il est fermé. " +
            "Dans Infos de l'appli → Batterie, choisissez « Sans restriction ».",
        etat.arrierePlan,
    ) { ReglagesTelephone.fiche(contexte) }
    marque.demarrage?.let { LigneDemarrage(marque, it) }
    LignesVoix()
}

@Composable
private fun PiedAssistant(
    pret: Boolean,
    onFermer: () -> Unit,
) {
    if (!pret) {
        Text(
            "Sans les réglages ci-dessus, vos rappels peuvent arriver en retard ou sans voix. " +
                "Cet écran reviendra à chaque ouverture tant qu'ils manquent.",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.error,
        )
    }
    Button(onClick = onFermer, modifier = Modifier.fillMaxWidth()) { Text(if (pret) "C'est prêt" else "Plus tard") }
    Text(
        "Vous retrouverez cet écran dans Réglages → Autorisations du téléphone.",
        style = MaterialTheme.typography.bodySmall,
    )
}

private fun sousTitre(marque: Marque): String =
    if (marque == Marque.AUTRE) {
        "Ces réglages font que vos rappels sonnent et parlent à l'heure, même téléphone fermé. " +
            "Touchez « Tout autoriser », puis acceptez chaque fenêtre. Ce qui est fait est marqué « Accordé »."
    } else {
        "Téléphone ${marque.nom} : ces réglages font que vos rappels sonnent et parlent à l'heure, même " +
            "téléphone fermé. Touchez « Tout autoriser », acceptez chaque fenêtre, puis faites le démarrage " +
            "automatique plus bas. Ce qui est fait est marqué « Accordé »."
    }

/** Android 13+ : d'abord la fenêtre d'Android ; si elle a déjà été refusée, l'écran des notifications. */
private fun notifications(
    contexte: Context,
    demander: () -> Unit,
) {
    val memoire = memoire(contexte)
    if (EtatAutorisations.notificationsADemander(contexte) && !memoire.getBoolean(NOTIF_DEMANDEE, false)) {
        memoire.edit().putBoolean(NOTIF_DEMANDEE, true).apply()
        demander()
    } else {
        ReglagesTelephone.notifications(contexte)
    }
}

@Composable
private fun LigneAutorisation(
    titre: String,
    explication: String,
    accorde: Boolean,
    corriger: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(titre, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (accorde) Text("✓ Accordé", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        Text(explication, style = MaterialTheme.typography.bodyMedium)
        if (!accorde) OutlinedButton(onClick = corriger) { Text("Autoriser") }
    }
}

/** Illisible par une application : jamais affiché « Accordé », seulement « indiqué comme fait » par vous. */
@Composable
private fun LigneDemarrage(
    marque: Marque,
    explication: String,
) {
    val contexte = LocalContext.current
    val memoire = remember { memoire(contexte) }
    var indique by remember {
        // Ce que la version 0.15 avait noté (« C'est fait » sur l'ancienne carte) est repris.
        val ancien = contexte.getSharedPreferences("arriere_plan", Context.MODE_PRIVATE)
        mutableStateOf(memoire.getBoolean(DEMARRAGE_INDIQUE, false) || ancien.getBoolean("demarrage_auto_vu", false))
    }
    Column(verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
        Text("Démarrage automatique", style = MaterialTheme.typography.titleMedium)
        Text(explication, style = MaterialTheme.typography.bodyMedium)
        Text(
            if (indique) INDIQUE else "À faire par vous.",
            style = MaterialTheme.typography.bodySmall,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
            OutlinedButton(onClick = { ReglagesTelephone.demarrage(contexte, marque) }) { Text("Ouvrir le réglage") }
            if (!indique) {
                TextButton(onClick = {
                    memoire.edit().putBoolean(DEMARRAGE_INDIQUE, true).apply()
                    indique = true
                }) { Text("C'est fait") }
            }
        }
    }
}

private fun memoire(contexte: Context) = contexte.getSharedPreferences(MEMOIRE, Context.MODE_PRIVATE)

/** Dès le premier lancement : le modèle de langage local (facultatif) se télécharge d'ici, Wi-Fi conseillé. */
@Composable
private fun LigneModeleLangage(vm: LangageViewModel = hiltViewModel()) {
    val etat by vm.etat.collectAsStateWithLifecycle()
    val progression by vm.progression.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "Modèle de langage (facultatif)",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.weight(1f),
            )
            if (etat ==
                EtatLangage.PRET
            ) {
                Text("✓ Installé", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            "Pour comprendre aussi les phrases libres : 1,28 Go, téléchargé une fois, Wi-Fi conseillé. " +
                "La voix et les rappels marchent sans lui.",
            style = MaterialTheme.typography.bodyMedium,
        )
        when (etat) {
            EtatLangage.TELECHARGEMENT ->
                Text(
                    "Téléchargement : $progression %",
                    style = MaterialTheme.typography.bodyMedium,
                )
            EtatLangage.PRET, EtatLangage.IMPORT_EN_COURS -> Unit
            else -> OutlinedButton(onClick = vm::telecharger) { Text("Télécharger maintenant") }
        }
    }
}

/** La dictée précise d'Android : vérifie le français hors connexion et propose de l'installer. */
@Composable
fun LigneDicteePrecise() {
    val contexte = LocalContext.current
    var etat by remember { mutableStateOf(EtatPack.INCONNU) }
    LifecycleResumeEffect(Unit) {
        PackFrancais.verifier(contexte) { etat = it }
        onPauseOrDispose {}
    }
    if (etat == EtatPack.ABSENT) return
    Column(verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Dictée précise", style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (etat ==
                EtatPack.INSTALLE
            ) {
                Text("✓ Installée", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
            }
        }
        Text(
            "La reconnaissance d'Android, sur le téléphone uniquement : plus précise. Il lui faut le français hors " +
                "connexion (environ 50 Mo). Sans lui, CO-PILOTE utilise sa propre voix (Vosk).",
            style = MaterialTheme.typography.bodyMedium,
        )
        when (etat) {
            EtatPack.A_INSTALLER ->
                OutlinedButton(onClick = {
                    PackFrancais.installer(contexte)
                    etat = EtatPack.EN_COURS
                }) { Text("Installer le français hors connexion") }
            EtatPack.EN_COURS -> Text("Installation en cours…", style = MaterialTheme.typography.bodyMedium)
            EtatPack.INCONNU ->
                Text(
                    "Le téléphone ne dit pas si le français est installé : la dictée l'essaiera.",
                    style = MaterialTheme.typography.bodySmall,
                )
            else -> Unit
        }
    }
}
