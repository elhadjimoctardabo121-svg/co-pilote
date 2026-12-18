package app.brasdroit.rappels

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.brasdroit.MainActivity
import app.brasdroit.R

object Notifications {
    private const val CANAL = "rappels"

    private fun assurerCanal(contexte: Context) {
        val gestionnaire = contexte.getSystemService(NotificationManager::class.java)
        val canal =
            NotificationChannel(CANAL, "Rappels et briefs", NotificationManager.IMPORTANCE_HIGH).apply {
                description = "Brief du matin, bilan du soir et rappels avant vos rendez-vous."
            }
        gestionnaire.createNotificationChannel(canal)
    }

    /** Affiche la notification ; sans autorisation de notifier, ne fait rien et le dit en renvoyant faux. */
    fun afficher(
        contexte: Context,
        id: Int,
        titre: String,
        texte: String,
    ): Boolean {
        // Avant Android 13 la permission n'existe pas : la vérifier refuserait à tort toutes les notifications.
        val autorise =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                contexte.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        if (!autorise || !NotificationManagerCompat.from(contexte).areNotificationsEnabled()) return false
        assurerCanal(contexte)
        val ouverture =
            PendingIntent.getActivity(
                contexte,
                0,
                Intent(contexte, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val notification =
            NotificationCompat
                .Builder(contexte, CANAL)
                .setSmallIcon(R.drawable.ic_micro)
                .setContentTitle(titre)
                .setContentText(texte)
                .setStyle(NotificationCompat.BigTextStyle().bigText(texte))
                .setContentIntent(ouverture)
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
        NotificationManagerCompat.from(contexte).notify(id, notification)
        return true
    }
}
