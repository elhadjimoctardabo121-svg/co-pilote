package app.brasdroit.partage

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import javax.inject.Inject

/**
 * Le réveil qui fait passer le facteur : chaque minute (demande de l'utilisateur), ou toutes les 30 minutes par
 * sécurité quand la sonnette est branchée. Il est exact : un réveil ordinaire serait retardé de plusieurs minutes.
 */
object AlarmePartage {
    private const val UNE_MINUTE = 60_000L
    private const val TRENTE_MINUTES = 30 * UNE_MINUTE

    fun programmer(
        contexte: Context,
        utile: Boolean,
        tranquille: Boolean,
    ) {
        val alarmes = contexte.getSystemService(AlarmManager::class.java)
        val intention =
            PendingIntent.getBroadcast(
                contexte,
                0,
                Intent(contexte, PassageReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        if (utile) {
            val quand = SystemClock.elapsedRealtime() + if (tranquille) TRENTE_MINUTES else UNE_MINUTE
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmes.canScheduleExactAlarms()) {
                alarmes.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, quand, intention)
            } else {
                alarmes.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, quand, intention)
            }
        } else {
            alarmes.cancel(intention)
        }
    }
}

@AndroidEntryPoint
class PassageReceiver : BroadcastReceiver() {
    @Inject lateinit var partage: PartageService

    override fun onReceive(
        contexte: Context,
        intent: Intent,
    ) = patienter { partage.passer().join() }
}

/** Android laisse environ 10 secondes à un récepteur : au-delà, le passage continue mais on rend la main. */
internal fun BroadcastReceiver.patienter(bloc: suspend () -> Unit) {
    val resultat = goAsync()
    CoroutineScope(Dispatchers.IO).launch {
        try {
            withTimeoutOrNull(9_000L) { bloc() }
        } finally {
            resultat.finish()
        }
    }
}
