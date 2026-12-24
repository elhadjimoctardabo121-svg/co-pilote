package app.brasdroit.rappels

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import app.brasdroit.data.agenda.SynchronisationAgendas
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Vérification des agendas toutes les 15 minutes (21/12/2026) : s'il reste un changement à envoyer, ou une fois
 * par heure, CO-PILOTE demande à Android de synchroniser les agendas de tous les comptes du téléphone. Android ne
 * le fait qu'avec du réseau ; sans réseau, la demande attend. Aucune donnée ne passe par CO-PILOTE.
 */
object SynchroAgenda {
    private const val QUINZE_MINUTES = AlarmManager.INTERVAL_FIFTEEN_MINUTES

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

/** Réveil des 15 minutes : synchronise s'il y a quelque chose à envoyer (agenda lu hors du fil principal). */
class SynchroReceiver : BroadcastReceiver() {
    override fun onReceive(
        contexte: Context,
        intent: Intent,
    ) {
        val resultat = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                SynchronisationAgendas.demanderSiUtile(contexte)
            } finally {
                resultat.finish()
            }
        }
    }
}
