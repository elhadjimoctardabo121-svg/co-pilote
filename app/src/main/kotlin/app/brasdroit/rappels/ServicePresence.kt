package app.brasdroit.rappels

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.brasdroit.MainActivity
import app.brasdroit.R

/**
 * Veille permanente : un service au premier plan, sans travail, qui signale à Android (et aux surcouches comme HiOS
 * ou MIUI, promptes à fermer les applications) que CO-PILOTE doit rester en vie pour sonner et parler à l'heure.
 * Sa notification, discrète, peut être masquée dans les réglages de notifications d'Android.
 */
class ServicePresence : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(
        intent: Intent?,
        flags: Int,
        startId: Int,
    ): Int {
        val gestionnaire = getSystemService(NotificationManager::class.java)
        gestionnaire.createNotificationChannel(
            NotificationChannel(CANAL, "Veille des rappels", NotificationManager.IMPORTANCE_MIN).apply {
                description = "Garde CO-PILOTE actif pour que vos rappels sonnent et parlent à l'heure."
                setShowBadge(false)
            },
        )
        val ouvrir =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val notification =
            NotificationCompat
                .Builder(this, CANAL)
                .setSmallIcon(R.drawable.ic_micro)
                .setContentTitle("CO-PILOTE veille sur vos rappels")
                .setContentIntent(ouvrir)
                .setOngoing(true)
                .setPriority(NotificationCompat.PRIORITY_MIN)
                .build()
        val type =
            if (Build.VERSION.SDK_INT >=
                Build.VERSION_CODES.UPSIDE_DOWN_CAKE
            ) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
        ServiceCompat.startForeground(this, ID, notification, type)
        return START_STICKY
    }

    companion object {
        private const val CANAL = "veille"
        private const val ID = 7_000_003

        /** Démarre la veille si Android le permet à ce moment ; sinon ne fait rien (elle reviendra plus tard). */
        fun demarrer(contexte: Context) {
            try {
                contexte.startForegroundService(Intent(contexte, ServicePresence::class.java))
            } catch (e: IllegalStateException) {
                Log.i("ServicePresence", "Veille non démarrée maintenant : ${e.message}")
            } catch (e: SecurityException) {
                Log.i("ServicePresence", "Veille refusée : ${e.message}")
            }
        }
    }
}
