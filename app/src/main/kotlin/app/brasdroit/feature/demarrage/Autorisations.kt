package app.brasdroit.feature.demarrage

import android.Manifest
import android.annotation.SuppressLint
import android.app.AlarmManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * Ce que le téléphone permet vraiment à CO-PILOTE, lu à chaque fois auprès d'Android : rien n'est supposé.
 * Le démarrage automatique des surcouches (HiOS, MIUI…) n'est lisible par aucune application : il n'entre donc
 * pas ici et n'est jamais affiché comme « configuré ».
 */
data class EtatAutorisations(
    val notifications: Boolean,
    val alarmesExactes: Boolean,
    val batterie: Boolean,
    /** Faux si l'utilisateur a mis CO-PILOTE en « Utilisation en arrière-plan : restreinte ». */
    val arrierePlan: Boolean = true,
) {
    val complet: Boolean get() = notifications && alarmesExactes && batterie && arrierePlan

    /** Ce qui manque, en mots simples, pour le bandeau. */
    val manques: List<String>
        get() =
            buildList {
                if (!notifications) add("notifications coupées")
                if (!alarmesExactes) add("alarmes à l'heure exacte refusées")
                if (!batterie) add("économie de batterie active")
                if (!arrierePlan) add("arrière-plan restreint")
            }

    companion object {
        fun lire(contexte: Context): EtatAutorisations =
            EtatAutorisations(
                notifications = NotificationManagerCompat.from(contexte).areNotificationsEnabled(),
                alarmesExactes =
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.S ||
                        contexte.getSystemService(AlarmManager::class.java).canScheduleExactAlarms(),
                batterie =
                    contexte
                        .getSystemService(PowerManager::class.java)
                        .isIgnoringBatteryOptimizations(contexte.packageName),
                arrierePlan =
                    Build.VERSION.SDK_INT < Build.VERSION_CODES.P ||
                        !contexte.getSystemService(android.app.ActivityManager::class.java).isBackgroundRestricted,
            )

        /** Android 13+ : l'autorisation se demande par la fenêtre d'Android tant qu'elle n'a pas été refusée. */
        fun notificationsADemander(contexte: Context): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                ContextCompat.checkSelfPermission(contexte, Manifest.permission.POST_NOTIFICATIONS) !=
                PackageManager.PERMISSION_GRANTED
    }
}

/** Les écrans officiels d'Android ; à défaut, la fiche de l'application, toujours présente. */
object ReglagesTelephone {
    fun notifications(contexte: Context) =
        ouvrir(
            contexte,
            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                .putExtra(Settings.EXTRA_APP_PACKAGE, contexte.packageName),
        )

    fun alarmesExactes(contexte: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            ouvrir(contexte, Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, paquet(contexte)))
        } else {
            fiche(contexte)
        }
    }

    @SuppressLint("BatteryLife")
    fun batterie(contexte: Context) =
        ouvrir(contexte, Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, paquet(contexte)))

    /** Essaie les écrans connus de la marque, l'un après l'autre ; sinon la fiche de l'application. */
    fun demarrage(
        contexte: Context,
        marque: Marque,
    ) {
        val ouvert = marque.ecransDemarrage().any { essayer(contexte, it) }
        if (!ouvert) fiche(contexte)
    }

    fun fiche(contexte: Context) {
        essayer(contexte, Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, paquet(contexte)))
    }

    private fun ouvrir(
        contexte: Context,
        intention: Intent,
    ) {
        if (!essayer(contexte, intention)) fiche(contexte)
    }

    private fun essayer(
        contexte: Context,
        intention: Intent,
    ): Boolean =
        try {
            contexte.startActivity(intention.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: ActivityNotFoundException) {
            Log.i(JOURNAL, "Écran absent sur ce téléphone : ${e.message}")
            false
        } catch (e: SecurityException) {
            Log.i(JOURNAL, "Écran fermé aux autres applications : ${e.message}")
            false
        }

    private fun paquet(contexte: Context) = Uri.parse("package:${contexte.packageName}")

    private const val JOURNAL = "Autorisations"
}

/** Écrans « démarrage automatique » connus, par marque. Aucun n'est garanti : on les essaie dans l'ordre. */
internal fun Marque.ecransDemarrage(): List<Intent> =
    when (this) {
        Marque.TRANSSION ->
            listOf(
                Intent("com.cyin.himgr.applicationmanager.view.activities.AUTO_START_ACTIVITY"),
                composant("com.transsion.phonemaster", "com.cyin.himgr.autostart.AutoStartActivity"),
            )
        Marque.XIAOMI ->
            listOf(composant("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"))
        Marque.OPPO ->
            listOf(
                composant("com.coloros.safecenter", "com.coloros.safecenter.permission.startup.StartupAppListActivity"),
                composant("com.coloros.safecenter", "com.coloros.safecenter.startupapp.StartupAppListActivity"),
                composant("com.oppo.safe", "com.oppo.safe.permission.startup.StartupAppListActivity"),
            )
        Marque.VIVO ->
            listOf(
                composant("com.vivo.permissionmanager", "com.vivo.permissionmanager.activity.BgStartUpManagerActivity"),
                composant("com.iqoo.secure", "com.iqoo.secure.ui.phoneoptimize.AddWhiteListActivity"),
            )
        Marque.HUAWEI ->
            listOf(
                composant(
                    "com.huawei.systemmanager",
                    "com.huawei.systemmanager.startupmgr.ui.StartupNormalAppListActivity",
                ),
                composant("com.huawei.systemmanager", "com.huawei.systemmanager.optimize.process.ProtectActivity"),
            )
        Marque.SAMSUNG, Marque.AUTRE -> emptyList()
    }

private fun composant(
    paquet: String,
    classe: String,
) = Intent().setComponent(ComponentName(paquet, classe))
