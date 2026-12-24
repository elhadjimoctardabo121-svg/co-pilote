package app.brasdroit.data.agenda

import android.Manifest
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract
import android.util.Log
import app.brasdroit.data.db.RappelEvenementDao
import app.brasdroit.data.db.RappelEvenementEntite
import app.brasdroit.domain.voix.Frequence
import app.brasdroit.domain.voix.Repetition
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import javax.inject.Singleton

/** Un agenda du téléphone dans lequel on peut écrire. */
data class AgendaChoix(
    val id: Long,
    val nom: String,
    val compte: String,
    /** Vrai si l'agenda est celui d'un compte Google : il se synchronise alors avec Google Agenda. */
    val google: Boolean,
    /** Vrai si c'est l'agenda principal de son compte (celui qui porte le nom du compte). */
    val principal: Boolean = false,
)

/** Où l'événement a été enregistré. */
enum class Destination { GOOGLE_AGENDA, AGENDA_TELEPHONE, CO_PILOTE }

/**
 * Écrit les événements dans l'agenda du téléphone. Pour un compte Google, le téléphone les synchronise lui-même avec
 * Google Agenda : l'application n'ouvre aucune connexion et ne garde aucun jeton pour cela. Sans l'autorisation
 * d'écriture, l'événement reste dans CO-PILOTE, puis part dans l'agenda dès que l'autorisation est donnée.
 */
@Singleton
class AgendaEcriture
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
        private val locaux: EvenementLocalRepository,
        private val rappels: RappelEvenementDao,
    ) {
        private val memoire = contexte.getSharedPreferences("agenda-ecriture", Context.MODE_PRIVATE)

        fun peutEcrire(): Boolean =
            accorde(Manifest.permission.WRITE_CALENDAR) && accorde(Manifest.permission.READ_CALENDAR)

        private fun accorde(permission: String) =
            contexte.checkSelfPermission(permission) == PackageManager.PERMISSION_GRANTED

        /** Appel bloquant : les agendas visibles où l'on peut ajouter des événements. */
        fun agendas(): List<AgendaChoix> {
            if (!peutEcrire()) return emptyList()
            val resultat = mutableListOf<AgendaChoix>()
            val niveau = CalendarContract.Calendars.CALENDAR_ACCESS_LEVEL
            val selection = "$niveau >= ? AND ${CalendarContract.Calendars.VISIBLE} = 1"
            contexte.contentResolver
                .query(
                    CalendarContract.Calendars.CONTENT_URI,
                    PROJECTION_AGENDAS,
                    selection,
                    arrayOf(CalendarContract.Calendars.CAL_ACCESS_CONTRIBUTOR.toString()),
                    "${CalendarContract.Calendars._ID} ASC",
                )?.use { c ->
                    while (c.moveToNext()) {
                        val compte = c.getString(INDEX_COMPTE).orEmpty()
                        val google = c.getString(INDEX_TYPE) == TYPE_GOOGLE
                        val nom = c.getString(INDEX_NOM)?.takeIf { it.isNotBlank() } ?: compte
                        val principal = c.getString(INDEX_PROPRIETAIRE) == compte
                        resultat += AgendaChoix(c.getLong(INDEX_ID), nom, compte, google, principal)
                    }
                }
            return resultat
        }

        /** L'agenda choisi ; à défaut, un agenda principal Google, puis tout agenda Google, puis un autre. */
        fun cible(): AgendaChoix? {
            val liste = agendas()
            val voulu = memoire.getLong(CLE_AGENDA, -1L)
            return liste.firstOrNull { it.id == voulu }
                ?: liste.firstOrNull { it.google && it.principal }
                ?: liste.firstOrNull { it.google }
                ?: liste.firstOrNull()
        }

        fun choisir(id: Long) = memoire.edit().putLong(CLE_AGENDA, id).apply()

        fun choisi(): Long = memoire.getLong(CLE_AGENDA, -1L)

        /** Crée l'événement dans l'agenda du téléphone, ou dans CO-PILOTE si l'écriture est impossible. */
        suspend fun creer(
            titre: String,
            debut: Instant,
            fin: Instant,
            lieu: String?,
            rappelMinutes: Int?,
            zone: ZoneId,
            maintenant: Instant,
            repetition: Repetition? = null,
            /** Ajouté à la description (« urgence 4/5 ») ; l'agenda n'a pas de champ d'urgence. */
            precision: String? = null,
            /** Agenda choisi pour cet événement (enregistreur) ; `null` : l'agenda par défaut. */
            agendaId: Long? = null,
        ): Destination =
            withContext(Dispatchers.IO) {
                val agenda = agendaId?.let { id -> agendas().firstOrNull { it.id == id } } ?: cible()
                val envoye =
                    agenda != null &&
                        try {
                            ecrire(
                                agenda,
                                titre,
                                debut,
                                fin,
                                lieu,
                                rappelMinutes,
                                zone,
                                repetition?.let { regle(it, debut, zone, maintenant) },
                                precision,
                            )
                        } catch (e: SecurityException) {
                            Log.w(TAG, "Écriture refusée par Android : ${e.message}")
                            false
                        }
                if (envoye && agenda != null) {
                    if (agenda.google) Destination.GOOGLE_AGENDA else Destination.AGENDA_TELEPHONE
                } else {
                    garderIci(titre, debut, fin, lieu, rappelMinutes, zone, maintenant, repetition)
                    Destination.CO_PILOTE
                }
            }

        /** Sans permission d'écriture : l'événement (ou les premières occurrences de sa série) reste dans CO-PILOTE. */
        private suspend fun garderIci(
            titre: String,
            debut: Instant,
            fin: Instant,
            lieu: String?,
            rappelMinutes: Int?,
            zone: ZoneId,
            maintenant: Instant,
            repetition: Repetition?,
        ) {
            if (repetition == null) {
                locaux.ajouter(titre, debut, fin, lieu, rappelMinutes, maintenant)
                return
            }
            val premiere = debut.atZone(zone).toLocalDate()
            val derniere = repetition.jusqua?.resoudre(maintenant.atZone(zone).toLocalDate())
            val duree = Duration.between(debut, fin)
            for (jour in repetition.dates(premiere, derniere, OCCURRENCES_LOCALES)) {
                val d = jour.atTime(debut.atZone(zone).toLocalTime()).atZone(zone).toInstant()
                locaux.ajouter(titre, d, d.plus(duree), lieu, rappelMinutes, maintenant)
            }
        }

        /** La règle de répétition d'Android (RFC 5545) : « FREQ=WEEKLY;BYDAY=TU;UNTIL=… ». */
        private fun regle(
            r: Repetition,
            debut: Instant,
            zone: ZoneId,
            maintenant: Instant,
        ): String {
            val premier = debut.atZone(zone)
            val base =
                when (r.frequence) {
                    Frequence.JOUR -> "FREQ=DAILY"
                    Frequence.MOIS -> "FREQ=MONTHLY"
                    Frequence.SEMAINE -> {
                        val jours = r.jours.ifEmpty { setOf(premier.dayOfWeek) }.sorted()
                        "FREQ=WEEKLY;BYDAY=" + jours.joinToString(",") { CODES_JOURS[it.value - 1] }
                    }
                }
            val fin = r.jusqua?.resoudre(maintenant.atZone(zone).toLocalDate())
            val jusqua =
                fin?.let {
                    val dernierInstant =
                        it
                            .plusDays(1)
                            .atStartOfDay(zone)
                            .toInstant()
                            .minusSeconds(1)
                    ";UNTIL=" + FORMAT_UTC.format(dernierInstant)
                }
            return base + jusqua.orEmpty()
        }

        private suspend fun ecrire(
            agenda: AgendaChoix,
            titre: String,
            debut: Instant,
            fin: Instant,
            lieu: String?,
            rappelMinutes: Int?,
            zone: ZoneId,
            regle: String? = null,
            precision: String? = null,
        ): Boolean {
            val valeurs =
                ContentValues().apply {
                    put(CalendarContract.Events.CALENDAR_ID, agenda.id)
                    put(CalendarContract.Events.TITLE, titre)
                    put(CalendarContract.Events.DTSTART, debut.toEpochMilli())
                    if (regle == null) {
                        put(CalendarContract.Events.DTEND, fin.toEpochMilli())
                    } else {
                        // Une série n'a pas de fin : Android veut une durée (en secondes, format RFC 5545).
                        put(CalendarContract.Events.RRULE, regle)
                        put(CalendarContract.Events.DURATION, "P${Duration.between(debut, fin).seconds}S")
                    }
                    put(CalendarContract.Events.EVENT_TIMEZONE, zone.id)
                    put(
                        CalendarContract.Events.DESCRIPTION,
                        "Créé avec CO-PILOTE" + precision?.let { " · $it" }.orEmpty(),
                    )
                    put(CalendarContract.Events.HAS_ALARM, if (rappelMinutes != null) 1 else 0)
                    lieu?.let { put(CalendarContract.Events.EVENT_LOCATION, it) }
                }
            val uri = contexte.contentResolver.insert(CalendarContract.Events.CONTENT_URI, valeurs) ?: return false
            val eventId = ContentUris.parseId(uri)
            if (rappelMinutes != null) {
                val rappel =
                    ContentValues().apply {
                        put(CalendarContract.Reminders.EVENT_ID, eventId)
                        put(CalendarContract.Reminders.MINUTES, rappelMinutes)
                        put(CalendarContract.Reminders.METHOD, CalendarContract.Reminders.METHOD_ALERT)
                    }
                contexte.contentResolver.insert(CalendarContract.Reminders.CONTENT_URI, rappel)
                rappels.enregistrer(RappelEvenementEntite(eventId, rappelMinutes))
            }
            SynchronisationAgendas.demander()
            return true
        }

        /** Envoie dans l'agenda les rendez-vous gardés dans CO-PILOTE faute d'autorisation ; renvoie leur nombre. */
        suspend fun pousserLocaux(
            zone: ZoneId,
            maintenant: Instant,
        ): Int =
            withContext(Dispatchers.IO) {
                val agenda = cible() ?: return@withContext 0
                var envoyes = 0
                for (e in locaux.avenir(maintenant)) {
                    val ok =
                        try {
                            ecrire(
                                agenda,
                                e.titre,
                                Instant.ofEpochMilli(e.debutMs),
                                Instant.ofEpochMilli(e.finMs),
                                e.lieu,
                                e.rappelMinutes,
                                zone,
                            )
                        } catch (ex: SecurityException) {
                            Log.w(TAG, "Envoi refusé : ${ex.message}")
                            false
                        }
                    if (ok) {
                        locaux.supprimer(-e.id)
                        envoyes++
                    }
                }
                envoyes
            }

        private companion object {
            const val TAG = "AgendaEcriture"
            const val OCCURRENCES_LOCALES = 40
            val CODES_JOURS = listOf("MO", "TU", "WE", "TH", "FR", "SA", "SU")
            val FORMAT_UTC: DateTimeFormatter =
                DateTimeFormatter
                    .ofPattern(
                        "yyyyMMdd'T'HHmmss'Z'",
                    ).withZone(ZoneOffset.UTC)
            const val CLE_AGENDA = "agenda"
            const val TYPE_GOOGLE = "com.google"
            const val INDEX_ID = 0
            const val INDEX_NOM = 1
            const val INDEX_COMPTE = 2
            const val INDEX_TYPE = 3
            const val INDEX_PROPRIETAIRE = 4
            val PROJECTION_AGENDAS =
                arrayOf(
                    CalendarContract.Calendars._ID,
                    CalendarContract.Calendars.CALENDAR_DISPLAY_NAME,
                    CalendarContract.Calendars.ACCOUNT_NAME,
                    CalendarContract.Calendars.ACCOUNT_TYPE,
                    CalendarContract.Calendars.OWNER_ACCOUNT,
                )
        }
    }
