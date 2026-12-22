package app.brasdroit.voix

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.brasdroit.R
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import javax.inject.Inject

/**
 * Dit un rappel à voix haute dans un service au premier plan : application fermée, Android ne coupe plus CO-PILOTE au
 * milieu de la phrase (un récepteur d'alarme n'a que quelques secondes). Les phrases se suivent sans se couper.
 */
@AndroidEntryPoint
class ServiceAnnonce : Service() {
    @Inject lateinit var voix: Voix

    private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val file = Mutex()
    private var enCours = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        val texte = intent?.getStringExtra(TEXTE)
        premierPlan()
        if (texte.isNullOrBlank()) {
            stopSelf(startId)
            return START_NOT_STICKY
        }
        enCours++
        portee.launch {
            file.withLock {
                val dite = voix.direEtAttendre(texte)
                Log.i(TAG, "Rappel ${if (dite) "dit" else "non dit"} (voix ${voix.etat.value})")
            }
            enCours--
            if (enCours == 0) stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun premierPlan() {
        val gestionnaire = getSystemService(NotificationManager::class.java)
        gestionnaire.createNotificationChannel(
            NotificationChannel(CANAL, "Voix des rappels", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Affichée pendant que CO-PILOTE dit un rappel à voix haute."
            },
        )
        val notification =
            NotificationCompat
                .Builder(this, CANAL)
                .setSmallIcon(R.drawable.ic_micro)
                .setContentTitle("CO-PILOTE parle…")
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .build()
        val type =
            if (Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.Q
            ) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            } else {
                0
            }
        ServiceCompat.startForeground(this, ID, notification, type)
    }

    override fun onDestroy() {
        portee.cancel()
        super.onDestroy()
    }

    companion object {
        private const val TAG = "ServiceAnnonce"
        private const val TEXTE = "texte"
        private const val CANAL = "voix"
        private const val ID = 7_000_002

        /**
         * Confie [texte] au service. Faux si Android refuse de le démarrer (alors l'appelant parle lui-même, comme
         * avant).
         */
        fun dire(
            contexte: Context,
            texte: String,
        ): Boolean =
            try {
                contexte.startForegroundService(Intent(contexte, ServiceAnnonce::class.java).putExtra(TEXTE, texte))
                true
            } catch (e: IllegalStateException) {
                Log.w(TAG, "Service de voix refusé : ${e.message}")
                false
            } catch (e: SecurityException) {
                Log.w(TAG, "Service de voix refusé : ${e.message}")
                false
            }
    }
}
