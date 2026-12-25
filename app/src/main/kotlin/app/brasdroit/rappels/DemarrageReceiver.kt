package app.brasdroit.rappels

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import app.brasdroit.partage.PartageService
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Les alarmes disparaissent au redémarrage et se décalent si l'heure change : on les reprogramme. */
@AndroidEntryPoint
class DemarrageReceiver : BroadcastReceiver() {
    @Inject lateinit var programmateur: Programmateur

    @Inject lateinit var partage: PartageService

    override fun onReceive(
        contexte: Context,
        intent: Intent,
    ) {
        // Le récepteur est exporté (le système doit pouvoir l'appeler) : on ignore tout ce qui n'est pas ses actions.
        if (intent.action !in ACTIONS) return
        val resultat = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                ServicePresence.demarrer(contexte)
                SynchroAgenda.programmer(contexte)
                programmateur.reprogrammer()
                partage.programmer()
            } finally {
                resultat.finish()
            }
        }
    }

    private companion object {
        val ACTIONS =
            setOf(
                Intent.ACTION_BOOT_COMPLETED,
                Intent.ACTION_MY_PACKAGE_REPLACED,
                Intent.ACTION_TIME_CHANGED,
                Intent.ACTION_TIMEZONE_CHANGED,
                // Redémarrage « rapide » de certaines marques (Tecno, Infinix, Xiaomi, HTC…).
                "android.intent.action.QUICKBOOT_POWERON",
                "com.htc.intent.action.QUICKBOOT_POWERON",
                // Android 12+ : l'autorisation d'alarme exacte vient d'être rendue.
                "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
            )
    }
}
