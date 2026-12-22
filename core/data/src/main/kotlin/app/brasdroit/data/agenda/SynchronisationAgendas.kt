package app.brasdroit.data.agenda

import android.content.ContentResolver
import android.content.Context
import android.os.Bundle
import android.provider.CalendarContract
import android.util.Log

/** Demande à Android de synchroniser les agendas de tous les comptes du téléphone (Google compris). */
object SynchronisationAgendas {
    /** Demande une synchronisation maintenant (tous les comptes qui ont un agenda). */
    fun demander(contexte: Context) {
        val options =
            Bundle().apply {
                putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true)
                putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true)
            }
        try {
            ContentResolver.requestSync(null, CalendarContract.AUTHORITY, options)
        } catch (e: SecurityException) {
            Log.i("SynchroAgenda", "Synchronisation refusée par Android : ${e.message}")
        } catch (e: IllegalArgumentException) {
            Log.i("SynchroAgenda", "Synchronisation impossible : ${e.message}")
        }
    }
}
