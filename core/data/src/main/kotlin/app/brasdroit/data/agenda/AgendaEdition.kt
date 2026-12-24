package app.brasdroit.data.agenda

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.provider.CalendarContract.Events
import android.util.Log
import app.brasdroit.data.db.RappelEvenementDao
import app.brasdroit.data.db.RappelEvenementEntite
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton

/** Un rendez-vous du téléphone tel qu'il était, pour le bouton « Annuler ». */
class Instantane(
    val valeurs: ContentValues,
    val rappel: Int?,
)

/**
 * Modifier ou supprimer un rendez-vous de l'agenda du téléphone, y compris une série répétée : « tous » change la
 * série, « cet événement » crée une exception (comme Google Agenda). Pour un compte Google, le téléphone reporte
 * lui-même le changement. Chaque opération renvoie de quoi l'annuler.
 */
@Singleton
class AgendaEdition
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
        private val rappels: RappelEvenementDao,
    ) {
        /** L'événement (la série entière) tel qu'il est, ou `null` s'il n'existe plus. */
        suspend fun instantane(serieId: Long): Instantane? =
            withContext(Dispatchers.IO) {
                contexte.contentResolver.query(adresse(serieId), COLONNES, null, null, null)?.use { c ->
                    if (!c.moveToFirst()) return@use null
                    val v = ContentValues()
                    COLONNES.forEachIndexed { i, nom ->
                        when {
                            c.isNull(i) -> v.putNull(nom)
                            nom in ENTIERS -> v.put(nom, c.getLong(i))
                            else -> v.put(nom, c.getString(i))
                        }
                    }
                    Instantane(v, rappels.de(serieId))
                }
            }

        /** Change toute la série (ou l'événement unique) : titre, début décalé de [decalage], nouvelle [duree]. */
        suspend fun modifierTout(
            avant: Instantane,
            serieId: Long,
            titre: String,
            decalage: Duration,
            duree: Duration,
        ): Boolean {
            val debut = avant.valeurs.getAsLong(Events.DTSTART) + decalage.toMillis()
            val v =
                ContentValues().apply {
                    put(Events.TITLE, titre)
                    put(Events.DTSTART, debut)
                    if (avant.valeurs.getAsString(Events.RRULE).isNullOrBlank()) {
                        put(Events.DTEND, debut + duree.toMillis())
                    } else {
                        putNull(Events.DTEND)
                        put(Events.DURATION, "P${duree.seconds}S")
                    }
                }
            return appliquer("modification") { contexte.contentResolver.update(adresse(serieId), v, null, null) == 1 }
        }

        /** Une seule occurrence d'une série : crée une exception ; renvoie son identifiant (pour annuler). */
        suspend fun modifierOccurrence(
            serieId: Long,
            origineMs: Long,
            titre: String,
            debutMs: Long,
            finMs: Long,
        ): Long? =
            exception(serieId) {
                put(Events.ORIGINAL_INSTANCE_TIME, origineMs)
                put(Events.TITLE, titre)
                put(Events.DTSTART, debutMs)
                put(Events.DTEND, finMs)
            }

        /** Supprime une seule occurrence (exception « annulée ») ; renvoie son identifiant (pour annuler). */
        suspend fun supprimerOccurrence(
            serieId: Long,
            origineMs: Long,
        ): Long? =
            exception(serieId) {
                put(Events.ORIGINAL_INSTANCE_TIME, origineMs)
                put(Events.STATUS, Events.STATUS_CANCELED)
            }

        suspend fun supprimerTout(serieId: Long): Boolean =
            appliquer("suppression") { contexte.contentResolver.delete(adresse(serieId), null, null) == 1 }

        /** Annule une modification : remet les valeurs d'avant (sauf l'agenda, qui ne change pas). */
        suspend fun restaurer(
            serieId: Long,
            avant: Instantane,
        ): Boolean {
            val v = ContentValues(avant.valeurs).apply { remove(Events.CALENDAR_ID) }
            return appliquer("restauration") { contexte.contentResolver.update(adresse(serieId), v, null, null) == 1 }
        }

        /** Annule une suppression : recrée l'événement (nouvel identifiant) avec son rappel. */
        suspend fun recreer(avant: Instantane): Boolean =
            appliquer("recréation") {
                val uri = contexte.contentResolver.insert(Events.CONTENT_URI, avant.valeurs) ?: return@appliquer false
                avant.rappel?.let { rappels.enregistrer(RappelEvenementEntite(ContentUris.parseId(uri), it)) }
                true
            }

        /** Annule un changement d'une seule occurrence : l'exception disparaît, l'occurrence redevient normale. */
        suspend fun effacerException(id: Long): Boolean =
            appliquer("retour à la série") { contexte.contentResolver.delete(adresse(id), null, null) == 1 }

        private suspend fun exception(
            serieId: Long,
            valeurs: ContentValues.() -> Unit,
        ): Long? =
            withContext(Dispatchers.IO) {
                try {
                    val uri = ContentUris.withAppendedId(Events.CONTENT_EXCEPTION_URI, serieId)
                    contexte.contentResolver
                        .insert(uri, ContentValues().apply(valeurs))
                        ?.let(ContentUris::parseId)
                        ?.also { SynchronisationAgendas.demander() }
                } catch (e: SecurityException) {
                    Log.w(JOURNAL, "exception refusée : ${e.message}")
                    null
                } catch (e: IllegalArgumentException) {
                    Log.w(JOURNAL, "exception impossible : ${e.message}")
                    null
                }
            }

        private suspend fun appliquer(
            quoi: String,
            action: suspend () -> Boolean,
        ): Boolean =
            withContext(Dispatchers.IO) {
                try {
                    // Suppression, modification ou « Annuler » : Google Agenda est mis à jour tout de suite.
                    action().also { if (it) SynchronisationAgendas.demander() }
                } catch (e: SecurityException) {
                    Log.w(JOURNAL, "$quoi refusée : ${e.message}")
                    false
                } catch (e: IllegalArgumentException) {
                    Log.w(JOURNAL, "$quoi impossible : ${e.message}")
                    false
                }
            }

        private fun adresse(id: Long) = ContentUris.withAppendedId(Events.CONTENT_URI, id)

        private companion object {
            const val JOURNAL = "AgendaEdition"
            val COLONNES =
                arrayOf(
                    Events.CALENDAR_ID,
                    Events.TITLE,
                    Events.DESCRIPTION,
                    Events.EVENT_LOCATION,
                    Events.DTSTART,
                    Events.DTEND,
                    Events.DURATION,
                    Events.RRULE,
                    Events.RDATE,
                    Events.EXDATE,
                    Events.ALL_DAY,
                    Events.EVENT_TIMEZONE,
                    Events.AVAILABILITY,
                )
            val ENTIERS = setOf(Events.CALENDAR_ID, Events.DTSTART, Events.DTEND, Events.ALL_DAY, Events.AVAILABILITY)
        }
    }
