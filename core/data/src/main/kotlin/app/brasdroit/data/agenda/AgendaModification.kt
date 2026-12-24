package app.brasdroit.data.agenda

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Ce que l'on peut faire d'un rendez-vous de l'agenda du téléphone. */
enum class Modifiable { OUI, REPETITIF, LECTURE_SEULE, ABSENT, SANS_AUTORISATION }

/**
 * Déplace ou supprime un rendez-vous de l'agenda du téléphone, toujours après confirmation de l'utilisateur. Pour un
 * compte Google, le téléphone reporte lui-même le changement dans Google Agenda. Une série répétée n'est pas modifiée
 * (le risque de changer toutes les occurrences est trop grand) ; un agenda en lecture seule non plus.
 */
@Singleton
class AgendaModification
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
        private val ecriture: AgendaEcriture,
    ) {
        fun etat(serieId: Long): Modifiable {
            if (!ecriture.peutEcrire()) return Modifiable.SANS_AUTORISATION
            val projection =
                arrayOf(CalendarContract.Events.RRULE, CalendarContract.Events.CALENDAR_ACCESS_LEVEL)
            val curseur =
                contexte.contentResolver.query(adresse(serieId), projection, null, null, null)
                    ?: return Modifiable.ABSENT
            return curseur.use { c ->
                when {
                    !c.moveToFirst() -> Modifiable.ABSENT
                    !c.isNull(0) && c.getString(0).isNotBlank() -> Modifiable.REPETITIF
                    c.getInt(1) < CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR -> Modifiable.LECTURE_SEULE
                    else -> Modifiable.OUI
                }
            }
        }

        suspend fun deplacer(
            serieId: Long,
            debut: Instant,
            fin: Instant,
        ): Boolean =
            withContext(Dispatchers.IO) {
                val valeurs =
                    ContentValues().apply {
                        put(CalendarContract.Events.DTSTART, debut.toEpochMilli())
                        put(CalendarContract.Events.DTEND, fin.toEpochMilli())
                    }
                appliquer("déplacement") { contexte.contentResolver.update(adresse(serieId), valeurs, null, null) }
            }

        suspend fun supprimer(serieId: Long): Boolean =
            withContext(Dispatchers.IO) {
                appliquer("suppression") { contexte.contentResolver.delete(adresse(serieId), null, null) }
            }

        private fun appliquer(
            quoi: String,
            action: () -> Int,
        ): Boolean =
            try {
                (action() == 1).also { if (it) SynchronisationAgendas.demander() }
            } catch (e: SecurityException) {
                Log.w("AgendaModification", "$quoi refusé : ${e.message}")
                false
            } catch (e: IllegalArgumentException) {
                Log.w("AgendaModification", "$quoi impossible : ${e.message}")
                false
            }

        private fun adresse(serieId: Long) = ContentUris.withAppendedId(CalendarContract.Events.CONTENT_URI, serieId)
    }
