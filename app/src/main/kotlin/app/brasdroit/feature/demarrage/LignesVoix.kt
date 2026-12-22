package app.brasdroit.feature.demarrage

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.speech.tts.TextToSpeech
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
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
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.ui.theme.Espaces
import app.brasdroit.voix.EtatVoix

/** Autorisations d'Android demandées dès l'installation : notifications, agenda, micro. */
fun autorisationsAndroid(): Array<String> =
    buildList {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) add(Manifest.permission.POST_NOTIFICATIONS)
        add(Manifest.permission.READ_CALENDAR)
        add(Manifest.permission.WRITE_CALENDAR)
        add(Manifest.permission.RECORD_AUDIO)
    }.toTypedArray()

fun accordee(
    contexte: Context,
    permission: String,
) = ContextCompat.checkSelfPermission(contexte, permission) == PackageManager.PERMISSION_GRANTED

/** Volume des alarmes, sur lequel les rappels sont dits : coupé, on n'entend rien. */
fun volumeAlarmeSuffisant(contexte: Context): Boolean {
    val audio = contexte.getSystemService(AudioManager::class.java)
    return audio.getStreamVolume(AudioManager.STREAM_ALARM) * 2 >= audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
}

private fun monterVolume(contexte: Context) {
    val audio = contexte.getSystemService(AudioManager::class.java)
    val max = audio.getStreamMaxVolume(AudioManager.STREAM_ALARM)
    audio.setStreamVolume(AudioManager.STREAM_ALARM, max * VOLUME_PCT / CENT, AudioManager.FLAG_SHOW_UI)
}

private const val VOLUME_PCT = 80
private const val CENT = 100

/** Agenda et micro, en plus des notifications : demandés ensemble par la fenêtre d'Android. */
@Composable
fun LigneAgendaMicro(demander: () -> Unit) {
    val contexte = LocalContext.current
    var agenda by remember { mutableStateOf(accordee(contexte, Manifest.permission.READ_CALENDAR)) }
    var micro by remember { mutableStateOf(accordee(contexte, Manifest.permission.RECORD_AUDIO)) }
    LifecycleResumeEffect(Unit) {
        agenda = accordee(contexte, Manifest.permission.READ_CALENDAR)
        micro = accordee(contexte, Manifest.permission.RECORD_AUDIO)
        onPauseOrDispose {}
    }
    Ligne("Agenda", "Pour lire vos rendez-vous et vous les rappeler.", agenda, "Autoriser") { demander() }
    Ligne("Micro", "Pour vous parler et vous écouter (le son ne quitte jamais le téléphone).", micro, "Autoriser") {
        demander()
    }
}

/** Voix française, volume et essai : ce qui fait que les rappels s'entendent vraiment. */
@Composable
fun LignesVoix(vm: VoixViewModel = hiltViewModel()) {
    val contexte = LocalContext.current
    val etat by vm.etat.collectAsStateWithLifecycle()
    var volume by remember { mutableStateOf(volumeAlarmeSuffisant(contexte)) }
    LaunchedEffect(Unit) { vm.preparer() }
    LifecycleResumeEffect(Unit) {
        volume = volumeAlarmeSuffisant(contexte)
        onPauseOrDispose {}
    }
    val (texteVoix, boutonVoix) =
        when (etat) {
            EtatVoix.PRETE -> "La voix française du téléphone est prête." to null
            EtatVoix.INITIALISATION -> "Vérification de la voix…" to null
            EtatVoix.VOIX_FRANCAISE_ABSENTE ->
                "La voix française manque : installez-la (gratuit)." to
                    "Installer la voix"
            EtatVoix.INDISPONIBLE -> "Aucune synthèse vocale : installez « Services vocaux Google »." to "Installer"
        }
    Ligne("Voix française", texteVoix, etat == EtatVoix.PRETE, boutonVoix ?: "Installer") {
        installerVoix(contexte, etat)
    }
    Ligne(
        "Volume des rappels",
        "Les rappels sont dits sur le volume des ALARMES" + if (volume) "." else " : il est trop bas.",
        volume,
        "Monter le volume",
    ) {
        monterVolume(contexte)
        volume = volumeAlarmeSuffisant(contexte)
    }
    var essai by remember { mutableStateOf(false) }
    Row(horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
        OutlinedButton(onClick = vm::tester, enabled = etat == EtatVoix.PRETE) { Text("🔊 Tester la voix") }
        OutlinedButton(onClick = {
            vm.essaiRappel()
            essai = true
        }) { Text("Rappel d'essai") }
    }
    if (essai) {
        Text(
            "Rappel d'essai prévu dans 1 minute : fermez CO-PILOTE et attendez. Une notification doit apparaître " +
                "et la phrase doit être dite. Sinon, revoyez les réglages ci-dessus.",
            style = MaterialTheme.typography.bodySmall,
        )
    }
}

private fun installerVoix(
    contexte: Context,
    etat: EtatVoix,
) {
    val intentions =
        listOf(
            Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).takeIf { etat == EtatVoix.VOIX_FRANCAISE_ABSENTE },
            Intent(Intent.ACTION_VIEW, Uri.parse("market://details?id=com.google.android.tts")),
            Intent(
                Intent.ACTION_VIEW,
                Uri.parse("https://play.google.com/store/apps/details?id=com.google.android.tts"),
            ),
        ).filterNotNull()
    intentions.firstOrNull {
        try {
            contexte.startActivity(it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (_: ActivityNotFoundException) {
            false
        }
    }
}

@Composable
private fun Ligne(
    titre: String,
    explication: String,
    pret: Boolean,
    bouton: String,
    corriger: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(titre, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
            if (pret) Text("✓ Accordé", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
        }
        Text(explication, style = MaterialTheme.typography.bodyMedium)
        if (!pret) OutlinedButton(onClick = corriger) { Text(bouton) }
    }
}

/** Demande groupée des autorisations d'Android ; [apres] est appelé une fois la fenêtre refermée. */
@Composable
fun rememberDemandeAutorisations(apres: () -> Unit) =
    rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { apres() }
