package app.brasdroit.gmail

import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.util.Log
import dagger.hilt.android.AndroidEntryPoint
import javax.inject.Inject

/**
 * Reçoit les notifications du téléphone une fois l'« Accès aux notifications » accordé par l'utilisateur. Seules
 * celles de Gmail sont lues ([BoiteNotifications.courrielDe]) ; toutes les autres sont ignorées sans être gardées.
 */
@AndroidEntryPoint
class LecteurNotifications : NotificationListenerService() {
    @Inject lateinit var boite: BoiteNotifications

    override fun onListenerConnected() {
        val affichees = runCatching { activeNotifications }.getOrNull() ?: return
        boite.synchroniser(affichees)
        Log.i("LecteurNotifications", "Connecté")
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) {
        boite.recevoir(sbn)
    }

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        boite.retirer(sbn)
    }
}
