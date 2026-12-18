package app.brasdroit.data.agenda

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import app.brasdroit.domain.planning.Evenement
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Lecture seule des agendas déjà synchronisés sur le téléphone (Google Agenda inclus), sans compte ni réseau.
 * Seuls les agendas cochés « visibles » dans l'application Agenda sont lus.
 */
@Singleton
class AgendaRepository
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
    ) {
        fun autorise(): Boolean =
            contexte.checkSelfPermission(Manifest.permission.READ_CALENDAR) == PackageManager.PERMISSION_GRANTED

        /**
         * Occurrences touchant le [date] (les séries récurrentes sont déjà dépliées par Android).
         * Appel bloquant : à lancer hors du fil principal. Renvoie une liste vide sans permission.
         */
        fun evenements(
            date: LocalDate,
            zone: ZoneId,
        ): List<Evenement> {
            if (!autorise()) return emptyList()
            val debut =
                date
                    .minusDays(1)
                    .atStartOfDay(zone)
                    .toInstant()
                    .toEpochMilli()
            val fin =
                date
                    .plusDays(2)
                    .atStartOfDay(zone)
                    .toInstant()
                    .toEpochMilli()
            val uri =
                CalendarContract.Instances.CONTENT_URI
                    .buildUpon()
                    .also {
                        ContentUris.appendId(it, debut)
                        ContentUris.appendId(it, fin)
                    }.build()

            val resultat = mutableListOf<Evenement>()
            contexte.contentResolver.query(uri, PROJECTION, null, null, "begin ASC")?.use { c ->
                while (c.moveToNext()) {
                    resultat += lire(c, zone)
                }
            }
            return resultat
        }

        /** Émet à chaque modification de l'agenda du téléphone. */
        fun changements(): Flow<Unit> =
            callbackFlow {
                val observateur =
                    object : ContentObserver(Handler(Looper.getMainLooper())) {
                        override fun onChange(selfChange: Boolean) {
                            trySend(Unit)
                        }
                    }
                contexte.contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observateur)
                awaitClose { contexte.contentResolver.unregisterContentObserver(observateur) }
            }

        private fun lire(
            c: android.database.Cursor,
            zone: ZoneId,
        ): Evenement {
            val eventId = c.getLong(INDEX_EVENT_ID)
            val titre = c.getString(INDEX_TITRE)?.takeIf { it.isNotBlank() } ?: "(Sans titre)"
            val debutMs = c.getLong(INDEX_DEBUT)
            val finMs = c.getLong(INDEX_FIN)
            val toutLaJournee = c.getInt(INDEX_TOUTE_JOURNEE) == 1
            val (debut, fin) =
                if (toutLaJournee) {
                    // Android stocke ces événements en UTC, de minuit à minuit : on les recale sur le jour local.
                    jourLocal(debutMs, zone) to jourLocal(finMs, zone)
                } else {
                    Instant.ofEpochMilli(debutMs) to Instant.ofEpochMilli(finMs)
                }
            return Evenement(
                id = (eventId * MULTIPLICATEUR_ID) + (debutMs / MS_PAR_MINUTE % MULTIPLICATEUR_ID),
                titre = titre,
                debut = debut,
                fin = if (fin.isBefore(debut)) debut else fin,
                toutLaJournee = toutLaJournee,
                serieId = eventId,
            )
        }

        private fun jourLocal(
            utcMs: Long,
            zone: ZoneId,
        ): Instant =
            Instant
                .ofEpochMilli(utcMs)
                .atZone(ZoneOffset.UTC)
                .toLocalDate()
                .atStartOfDay(zone)
                .toInstant()

        private companion object {
            val PROJECTION =
                arrayOf(
                    CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END,
                    CalendarContract.Instances.ALL_DAY,
                )
            const val INDEX_EVENT_ID = 0
            const val INDEX_TITRE = 1
            const val INDEX_DEBUT = 2
            const val INDEX_FIN = 3
            const val INDEX_TOUTE_JOURNEE = 4
            const val MULTIPLICATEUR_ID = 1_000_003L
            const val MS_PAR_MINUTE = 60_000L
        }
    }
