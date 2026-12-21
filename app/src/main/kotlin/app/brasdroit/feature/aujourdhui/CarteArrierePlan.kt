package app.brasdroit.feature.aujourdhui

import android.annotation.SuppressLint
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import app.brasdroit.ui.theme.Espaces

/**
 * Les rappels doivent sonner application fermée. Android (et plus encore HiOS sur TECNO, Infinix, itel) retient les
 * alarmes des applications soumises à l'économie de batterie. Aucune application ne peut s'en dispenser seule :
 * on ouvre la fenêtre officielle d'Android une fois au premier lancement, puis cette carte reste tant que ce n'est
 * pas accordé. Sur Transsion, on propose aussi l'écran « Démarrage automatique » de HiOS.
 */
@Composable
fun CarteArrierePlan() {
    val contexte = LocalContext.current
    val memoire = remember { contexte.getSharedPreferences(MEMOIRE, Context.MODE_PRIVATE) }
    var dispense by remember { mutableStateOf(dispenseAccordee(contexte)) }
    var demarrageVu by remember { mutableStateOf(memoire.getBoolean(DEMARRAGE_VU, false)) }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { dispense = dispenseAccordee(contexte) }
    LaunchedEffect(Unit) {
        // Premier lancement : la fenêtre d'Android s'ouvre d'elle-même, une seule fois.
        if (!dispense && !memoire.getBoolean(DEMANDE_FAITE, false)) {
            memoire.edit().putBoolean(DEMANDE_FAITE, true).apply()
            demanderDispense(contexte)
        }
    }
    val transsion = estTranssion()
    if (dispense && (!transsion || demarrageVu)) return
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Rappels application fermée", style = MaterialTheme.typography.titleMedium)
            Text(
                "Pour que CO-PILOTE annonce vos rendez-vous et vos tâches même fermé, le téléphone doit le laisser " +
                    "travailler en arrière-plan. Il ne se réveille qu'aux heures de vos rappels.",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (!dispense) {
                Button(onClick = { demanderDispense(contexte) }) { Text("Autoriser en arrière-plan") }
            }
            if (transsion && !demarrageVu) {
                Text(
                    "Sur ce téléphone (HiOS), activez aussi CO-PILOTE dans « Démarrage automatique ».",
                    style = MaterialTheme.typography.bodyMedium,
                )
                OutlinedButton(onClick = { ouvrirDemarrageAuto(contexte) }) { Text("Ouvrir le démarrage automatique") }
                OutlinedButton(onClick = {
                    memoire.edit().putBoolean(DEMARRAGE_VU, true).apply()
                    demarrageVu = true
                }) { Text("C'est fait") }
            }
        }
    }
}

private const val MEMOIRE = "arriere_plan"
private const val DEMANDE_FAITE = "dispense_demandee"
private const val DEMARRAGE_VU = "demarrage_auto_vu"
private const val ACTION_DEMARRAGE_HIOS = "com.cyin.himgr.applicationmanager.view.activities.AUTO_START_ACTIVITY"
private val FABRICANTS_TRANSSION = setOf("tecno", "infinix", "itel")

private fun estTranssion(): Boolean = Build.MANUFACTURER.lowercase() in FABRICANTS_TRANSSION

private fun dispenseAccordee(contexte: Context): Boolean =
    contexte.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(contexte.packageName)

/** Fenêtre officielle « Autoriser à s'exécuter en arrière-plan ? » ; à défaut, la fiche de l'application. */
@SuppressLint("BatteryLife")
private fun demanderDispense(contexte: Context) {
    val demande =
        Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, Uri.parse("package:${contexte.packageName}"))
    ouvrir(contexte, demande)
}

private fun ouvrirDemarrageAuto(contexte: Context) = ouvrir(contexte, Intent(ACTION_DEMARRAGE_HIOS))

private fun ouvrir(
    contexte: Context,
    intention: Intent,
) {
    try {
        contexte.startActivity(intention.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    } catch (e: ActivityNotFoundException) {
        Log.i("CarteArrierePlan", "Écran absent sur ce téléphone, fiche de l'application à la place : ${e.message}")
        val fiche =
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${contexte.packageName}"))
        contexte.startActivity(fiche.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
