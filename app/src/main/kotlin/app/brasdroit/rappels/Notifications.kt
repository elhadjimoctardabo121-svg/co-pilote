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
        actions: List<NotificationCompat.Action> = emptyList(),
    ): Boolean {
        if (!permis(contexte)) return false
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
                .apply { actions.forEach { addAction(it) } }
                .build()
        NotificationManagerCompat.from(contexte).notify(id, notification)
        return true
    }

    /** Avant Android 13 la permission n'existe pas : la vérifier refuserait à tort toutes les notifications. */
    private fun permis(contexte: Context): Boolean {
        val autorise =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                contexte.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) ==
                PackageManager.PERMISSION_GRANTED
        return autorise && NotificationManagerCompat.from(contexte).areNotificationsEnabled()
    }

    /**
     * La notification fixe du mode secrétaire : prochain rendez-vous et tâches du jour, discrète (sans son).
     * [texte] `null` la retire.
     */
    fun resume(
        contexte: Context,
        texte: String?,
    ) {
        val gestionnaire = NotificationManagerCompat.from(contexte)
        if (texte == null || !permis(contexte)) {
            gestionnaire.cancel(ID_RESUME)
            return
        }
        contexte.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CANAL_RESUME, "Résumé permanent", NotificationManager.IMPORTANCE_LOW).apply {
                description = "Le prochain rendez-vous et les tâches du jour, toujours visibles."
            },
        )
        val ouverture =
            PendingIntent.getActivity(
                contexte,
                ID_RESUME,
                Intent(contexte, MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        val notification =
            NotificationCompat
                .Builder(contexte, CANAL_RESUME)
                .setSmallIcon(R.drawable.ic_micro)
                .setContentTitle("CO-PILOTE")
                .setContentText(texte)
                .setContentIntent(ouverture)
                .setOngoing(true)
                .setSilent(true)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .build()
        gestionnaire.notify(ID_RESUME, notification)
    }

    private const val CANAL_RESUME = "resume"
    private const val ID_RESUME = 7_000_001
}
