package app.brasdroit.rappels

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import app.brasdroit.data.agenda.SynchronisationAgendas

/**
 * Synchronisation des agendas toutes les 15 minutes (21/12/2026) : CO-PILOTE demande à Android de synchroniser
 * les agendas de tous les comptes du téléphone (Google compris). Android ne la fait qu'avec du réseau ; sans
 * réseau, elle attend. Aucune donnée ne passe par CO-PILOTE.
 */
object SynchroAgenda {
    private const val QUINZE_MINUTES = AlarmManager.INTERVAL_FIFTEEN_MINUTES

    /** Demande une synchronisation maintenant (tous les comptes qui ont un agenda). */
    fun demander(contexte: Context) = SynchronisationAgendas.demander(contexte)

    /** Programme la synchronisation toutes les 15 minutes ; reprogrammée au démarrage du téléphone. */
    fun programmer(contexte: Context) {
        val alarmes = contexte.getSystemService(AlarmManager::class.java)
        val intention =
            PendingIntent.getBroadcast(
                contexte,
                0,
                Intent(contexte, SynchroReceiver::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        alarmes.setInexactRepeating(
            AlarmManager.ELAPSED_REALTIME,
            SystemClock.elapsedRealtime() + QUINZE_MINUTES,
            QUINZE_MINUTES,
            intention,
        )
    }
}

/** Réveil des 15 minutes : demande la synchronisation des agendas. */
class SynchroReceiver : BroadcastReceiver() {
    override fun onReceive(
        contexte: Context,
        intent: Intent,
    ) = SynchroAgenda.demander(contexte)
}
