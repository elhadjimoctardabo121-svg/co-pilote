package app.brasdroit.data.agenda

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CalendarContract
import app.brasdroit.data.db.RappelEvenementDao
import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.JoursFeries
import app.brasdroit.domain.voix.AnalyseurCommande
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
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
        private val locaux: EvenementLocalRepository,
        private val rappels: RappelEvenementDao,
        private val comptes: ComptesAgenda,
    ) {
        /** Demande une synchronisation des agendas (sans réseau, Android attend qu'il revienne). */
        fun synchroniser() = SynchronisationAgendas.demander()

        /** À l'ouverture de l'application : seulement s'il reste un changement à envoyer, ou une fois par heure. */
        suspend fun synchroniserSiUtile() =
            withContext(Dispatchers.IO) { SynchronisationAgendas.demanderSiUtile(contexte) }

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
            val deLocal =
                locaux.entre(
                    date.minusDays(1).atStartOfDay(zone).toInstant(),
                    date.plusDays(2).atStartOfDay(zone).toInstant(),
                )
            if (!autorise()) return (deLocal + feries(date, zone, emptyList())).sortedBy { it.debut }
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

            val voulus = rappels.tous().associate { it.eventId to it.minutes }
            val masques = comptes.masques.value
            val resultat = deLocal.toMutableList()
            contexte.contentResolver.query(uri, PROJECTION, null, null, "begin ASC")?.use { c ->
                while (c.moveToNext()) {
                    // Agenda masqué dans « Mes comptes » : ni affiché, ni compté dans le plan et les rappels.
                    if (c.getLong(INDEX_AGENDA) !in masques) resultat += lire(c, zone, voulus)
                }
            }
            return (resultat + feries(date, zone, resultat)).sortedBy { it.debut }
        }

        /**
         * Jours du [mois] qui ont au moins un événement (agendas du téléphone et événements de CO-PILOTE), pour les
         * points de la grille du calendrier. Appel bloquant : à lancer hors du fil principal.
         */
        fun joursOccupes(
            mois: YearMonth,
            zone: ZoneId,
        ): Set<LocalDate> {
            val debut = mois.atDay(1).atStartOfDay(zone).toInstant()
            val fin =
                mois
                    .plusMonths(1)
                    .atDay(1)
                    .atStartOfDay(zone)
                    .toInstant()
            val tous = locaux.entre(debut, fin).toMutableList()
            if (autorise()) {
                val uri =
                    CalendarContract.Instances.CONTENT_URI
                        .buildUpon()
                        .also {
                            ContentUris.appendId(it, debut.toEpochMilli())
                            ContentUris.appendId(it, fin.toEpochMilli())
                        }.build()
                val masques = comptes.masques.value
                contexte.contentResolver.query(uri, PROJECTION, null, null, null)?.use { c ->
                    while (c.moveToNext()) {
                        if (c.getLong(INDEX_AGENDA) !in masques) tous += lire(c, zone, emptyMap())
                    }
                }
            }
            return tous.flatMap { joursCouverts(it, zone) }.filter { YearMonth.from(it) == mois }.toSet()
        }

        /**
         * Jours fériés et fêtes du Sénégal, calculés sur le téléphone. Un jour déjà présent dans l'agenda (agenda
         * « jours fériés » synchronisé) n'est pas doublé : on le reconnaît à son nom.
         */
        private fun feries(
            date: LocalDate,
            zone: ZoneId,
            deTelephone: List<Evenement>,
        ): List<Evenement> {
            val connus =
                deTelephone
                    .filter { it.toutLaJournee }
                    .map { it.debut.atZone(zone).toLocalDate() to AnalyseurCommande.normaliser(it.titre) }
            return (-1L..1L)
                .flatMap { JoursFeries.du(date.plusDays(it)) }
                .filterNot { f -> connus.any { (jour, titre) -> jour == f.date && f.motsCles.any { it in titre } } }
                .mapIndexed { rang, f ->
                    val debut = f.date.atStartOfDay(zone).toInstant()
                    Evenement(
                        id = -(ID_FERIES + f.date.toEpochDay() * ID_PAR_JOUR + rang),
                        titre = f.titre,
                        debut = debut,
                        fin =
                            f.date
                                .plusDays(1)
                                .atStartOfDay(zone)
                                .toInstant(),
                        toutLaJournee = true,
                    )
                }
        }

        /** Émet à chaque modification de l'agenda du téléphone ou des rendez-vous créés dans l'application. */
        fun changements(): Flow<Unit> = merge(agendaTelephone(), locaux.changements().map { }, comptes.masques.map { })

        private fun agendaTelephone(): Flow<Unit> =
            callbackFlow {
                val observateur =
                    object : ContentObserver(Handler(Looper.getMainLooper())) {
                        override fun onChange(selfChange: Boolean) {
                            trySend(Unit)
                        }
                    }
                // Garde-fou : sans la permission, Android lève une SecurityException qui ferait planter l'application.
                if (autorise()) {
                    contexte.contentResolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observateur)
                }
                awaitClose { contexte.contentResolver.unregisterContentObserver(observateur) }
            }

        private fun lire(
            c: android.database.Cursor,
            zone: ZoneId,
            voulus: Map<Long, Int>,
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
                rappelMinutes = voulus[eventId],
                couleur = c.getInt(INDEX_COULEUR),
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
            const val ID_FERIES = 1_000_000_000L
            const val ID_PAR_JOUR = 10L
            val PROJECTION =
                arrayOf(
                    CalendarContract.Instances.EVENT_ID,
                    CalendarContract.Instances.TITLE,
                    CalendarContract.Instances.BEGIN,
                    CalendarContract.Instances.END,
                    CalendarContract.Instances.ALL_DAY,
                    CalendarContract.Instances.CALENDAR_ID,
                    CalendarContract.Instances.DISPLAY_COLOR,
                )
            const val INDEX_EVENT_ID = 0
            const val INDEX_TITRE = 1
            const val INDEX_DEBUT = 2
            const val INDEX_FIN = 3
            const val INDEX_TOUTE_JOURNEE = 4
            const val INDEX_AGENDA = 5
            const val INDEX_COULEUR = 6
            const val MULTIPLICATEUR_ID = 1_000_003L
            const val MS_PAR_MINUTE = 60_000L
        }
    }

/** Les jours qu'un événement touche : un seul en général, plusieurs pour un congé ou un voyage. */
private fun joursCouverts(
    e: Evenement,
    zone: ZoneId,
): List<LocalDate> {
    val premier = e.debut.atZone(zone).toLocalDate()
    // La fin est exclue : un événement de 9 h à minuit, ou « toute la journée », ne marque pas le lendemain.
    val dernier =
        maxOf(
            premier,
            e.fin
                .minusMillis(1)
                .atZone(zone)
                .toLocalDate(),
        )
    return generateSequence(premier) { it.plusDays(1) }.takeWhile { !it.isAfter(dernier) }.take(JOURS_MAX).toList()
}

private const val JOURS_MAX = 62
