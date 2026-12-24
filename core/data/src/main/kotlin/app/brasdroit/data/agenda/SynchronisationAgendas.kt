package app.brasdroit.data.agenda

import android.Manifest
import android.content.ContentResolver
import android.content.Context
import android.content.pm.PackageManager
import android.os.Bundle
import android.os.SystemClock
import android.provider.CalendarContract
import android.util.Log
import java.util.concurrent.atomic.AtomicLong

/**
 * Demande à Android de synchroniser les agendas de tous les comptes du téléphone (Google compris).
 *
 * Avec mesure : Android accorde à Google Agenda 75 synchronisations par heure (constaté le 24/12/2026). Une demande
 * vise tous les comptes ; ils passent un par un et chaque attente compte, soit jusqu'à 10 pour 4 comptes. Trop demander
 * épuise ce quota et retarde alors d'une heure l'envoi d'une suppression. Google prévient lui-même le téléphone des
 * changements venus d'ailleurs : inutile de redemander sans cesse.
 */
object SynchronisationAgendas {
    private const val REGROUPER_MS = 5_000L
    private const val COMPLETE_MS = 60 * 60_000L
    private const val TYPE_GOOGLE = "com.google"
    private val derniere = AtomicLong(-COMPLETE_MS)

    /** L'heure et l'envoi réel à Android ; remplacés dans les tests pour compter les demandes. */
    internal var horloge: () -> Long = SystemClock::elapsedRealtime
    internal var envoi: () -> Unit = ::envoyer

    /** Après un changement : une seule demande, même si plusieurs parties de l'application la réclament. */
    fun demander() {
        val maintenant = horloge()
        val avant = derniere.get()
        if (maintenant - avant < REGROUPER_MS || !derniere.compareAndSet(avant, maintenant)) return
        try {
            envoi()
            Log.i(JOURNAL, "Synchronisation des agendas demandée")
        } catch (e: SecurityException) {
            Log.i(JOURNAL, "Synchronisation refusée par Android : ${e.message}")
        } catch (e: IllegalArgumentException) {
            Log.i(JOURNAL, "Synchronisation impossible : ${e.message}")
        }
    }

    private fun envoyer() {
        val options =
            Bundle().apply {
                putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true)
                putBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED, true)
            }
        ContentResolver.requestSync(null, CalendarContract.AUTHORITY, options)
    }

    /** Dans les tests : repart de zéro, comme à l'ouverture de l'application. */
    internal fun oublier() = derniere.set(-COMPLETE_MS)

    /** Toutes les 15 minutes (appel bloquant) : seulement s'il reste un changement à envoyer, ou une fois par heure. */
    fun demanderSiUtile(contexte: Context) {
        val ancienne = horloge() - derniere.get() >= COMPLETE_MS
        if (ancienne || enAttente(contexte)) demander()
    }

    /** Vrai si un ajout, une modification ou une suppression n'est pas encore parti chez Google. */
    private fun enAttente(contexte: Context): Boolean {
        if (contexte.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
            return false
        }
        val e = CalendarContract.Events.CONTENT_URI
        val selection = "${CalendarContract.Events.DIRTY} = 1 AND ${CalendarContract.Events.ACCOUNT_TYPE} = ?"
        val colonnes = arrayOf(CalendarContract.Events._ID)
        return contexte.contentResolver
            .query(e, colonnes, selection, arrayOf(TYPE_GOOGLE), null)
            ?.use { it.count > 0 } ?: false
    }

    private const val JOURNAL = "SynchroAgenda"
}
