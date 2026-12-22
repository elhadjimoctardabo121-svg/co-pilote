package app.brasdroit.rappels

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import app.brasdroit.abonnement.AbonnementDepot
import app.brasdroit.data.notes.NoteRepository
import app.brasdroit.domain.rappels.Insistance
import app.brasdroit.domain.rappels.NoteARappeler
import app.brasdroit.domain.rappels.Rappel
import app.brasdroit.domain.rappels.Rappels
import app.brasdroit.domain.rappels.TypeRappel
import app.brasdroit.domain.voix.Secretaire
import app.brasdroit.modes.ModeDepot
import app.brasdroit.reglages.ReglagesDepot
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Recalcule les prochains rappels et les confie à AlarmManager. Appelé à l'ouverture de l'application, quand
 * l'agenda ou les tâches changent, après chaque sonnerie et après un redémarrage du téléphone.
 */
@Singleton
class Programmateur
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
        private val plans: PlanDuJour,
        private val reglages: ReglagesDepot,
        private val modes: ModeDepot,
        private val notes: NoteRepository,
        private val abonnement: AbonnementDepot,
    ) {
        private val alarmes = contexte.getSystemService(AlarmManager::class.java)
        private val memoire = contexte.getSharedPreferences("rappels", Context.MODE_PRIVATE)

        suspend fun reprogrammer(maintenant: Instant = Instant.now()) {
            val jour = plans.calculer(maintenant)
            val zone = plans.parametres.zone
            val actuels = reglages.actuels
            val evenements = jour.plan.evenements + jour.evenementsDemain
            val relances =
                if (actuels.relances) {
                    actuels.horaires().filtrerNuit(
                        Insistance.prochaines(maintenant, zone, jour.taches, evenements, actuels.regleRelances()),
                        zone,
                    )
                } else {
                    emptyList()
                }
            val tous =
                (
                    Rappels.prochains(
                        maintenant,
                        zone,
                        evenements,
                        jour.plan.placements,
                        actuels.horaires(),
                        jour.taches,
                        notes.aRappeler(maintenant).mapNotNull { n ->
                            n.rappel?.let { NoteARappeler(n.id, n.texte, it) }
                        },
                    ) +
                        relances
                ).sortedBy { it.quand }
            // Une tâche sans heure fixe glisse avec le temps : elle revient toutes les 30 minutes jusqu'à « fait ».
            val rappels = espacerTaches(tous, dernieresAnnonces(), INTERVALLE_TACHES)
            val anciennes = memoire.getStringSet(CLES, emptySet()).orEmpty()
            val nouvelles = rappels.map { it.cle }.toSet()
            (anciennes - nouvelles).forEach { annuler(it) }
            rappels.forEach { programmer(it) }
            memoire.edit().putStringSet(CLES, nouvelles).apply()
            modes.rafraichirWidget()
            val resume =
                if (actuels.resume &&
                    abonnement.actif()
                ) {
                    Secretaire.resume(evenements, jour.taches, maintenant, zone)
                } else {
                    null
                }
            Notifications.resume(contexte, resume)
        }

        /** Note l'heure à laquelle une tâche placée vient d'être annoncée ; on oublie au-delà d'un jour. */
        fun noterAnnonce(
            cle: String,
            maintenant: Instant = Instant.now(),
        ) {
            val id = tachePlacee(cle) ?: return
            val gardees =
                dernieresAnnonces().filter { (autre, quand) -> autre != id && quand.isAfter(maintenant.minus(UN_JOUR)) }
            val lignes =
                gardees.map { (autre, quand) -> "$autre|${quand.epochSecond}" } + "$id|${maintenant.epochSecond}"
            memoire.edit().putStringSet(ANNONCEES, lignes.toSet()).apply()
        }

        private fun dernieresAnnonces(): Map<String, Instant> =
            memoire
                .getStringSet(ANNONCEES, emptySet())
                .orEmpty()
                .mapNotNull { ligne ->
                    val (id, secondes) = ligne.split('|').takeIf { it.size == 2 } ?: return@mapNotNull null
                    secondes.toLongOrNull()?.let { id to Instant.ofEpochSecond(it) }
                }.toMap()

        /** Les alarmes exactes demandent une autorisation ; sans elle, Android peut les décaler de quelques minutes. */
        fun alarmesExactesPermises(): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmes.canScheduleExactAlarms()

        private fun ouvrirApplication(): PendingIntent =
            PendingIntent.getActivity(
                contexte,
                0,
                Intent(contexte, app.brasdroit.MainActivity::class.java),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        private fun intention(cle: String): Intent =
            Intent(contexte, AlarmeReceiver::class.java).setAction(ACTION_PREFIXE + cle)

        /** Rappel d'essai dans une minute, par le même chemin qu'un vrai : alarme, notification, voix. */
        fun essai(maintenant: Instant = Instant.now()) {
            programmer(Rappel(maintenant.plusSeconds(ESSAI_S), TypeRappel.NOTE, PHRASE_ESSAI, "essai-voix"))
        }

        private fun programmer(r: Rappel) {
            val pending =
                PendingIntent.getBroadcast(
                    contexte,
                    r.cle.hashCode(),
                    intention(r.cle)
                        .putExtra(AlarmeReceiver.TYPE, r.type.name)
                        .putExtra(AlarmeReceiver.TITRE, r.titre)
                        .putExtra(AlarmeReceiver.CLE, r.cle)
                        .putExtra(AlarmeReceiver.QUAND, r.quand.toEpochMilli())
                        .putExtra(AlarmeReceiver.AVANCE, r.avanceMinutes ?: -1L),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            val quand = r.quand.toEpochMilli()
            if (alarmesExactesPermises() && r.type in PRIORITAIRES) {
                // Réveil « horloge » : la plus haute priorité d'Android, jamais retardé par la mise en veille.
                alarmes.setAlarmClock(AlarmManager.AlarmClockInfo(quand, ouvrirApplication()), pending)
            } else if (alarmesExactesPermises()) {
                alarmes.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quand, pending)
            } else {
                alarmes.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, quand, pending)
            }
        }

        private fun annuler(cle: String) {
            val pending =
                PendingIntent.getBroadcast(
                    contexte,
                    cle.hashCode(),
                    intention(cle),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_NO_CREATE,
                )
            pending?.let {
                alarmes.cancel(it)
                it.cancel()
            }
        }

        private companion object {
            const val CLES = "cles"

            /** Rappels de rendez-vous, de tâches et de notes : réveil « horloge », jamais retardé. */
            val PRIORITAIRES =
                setOf(TypeRappel.ANTICIPE, TypeRappel.A_LHEURE, TypeRappel.NOTE, TypeRappel.RELANCE, TypeRappel.BRIEF)
            const val ESSAI_S = 60L
            const val PHRASE_ESSAI = "Ceci est un essai. C'est ainsi que CO-PILOTE vous dira vos rappels."
            const val ANNONCEES = "taches_annoncees"
            val INTERVALLE_TACHES: Duration = Duration.ofMinutes(30)
            val UN_JOUR: Duration = Duration.ofDays(1)
            const val ACTION_PREFIXE = "app.brasdroit.RAPPEL:"
        }
    }

/** L'identifiant d'une tâche placée par le planning (« tache-12-… »), `null` pour tout autre rappel. */
internal fun tachePlacee(cle: String): String? =
    cle.split('-').takeIf { it.size >= 2 && it[0] == "tache" && it[1].all(Char::isDigit) }?.get(1)

/**
 * Une tâche placée déjà annoncée ne revient qu'après [intervalle] : son rappel « à l'heure » est repoussé à la
 * dernière annonce + [intervalle], et son rappel d'avance est retiré (il n'a de sens qu'avant la première annonce).
 */
internal fun espacerTaches(
    rappels: List<Rappel>,
    dernieres: Map<String, Instant>,
    intervalle: Duration,
): List<Rappel> =
    rappels
        .mapNotNull { r ->
            val prochaine = tachePlacee(r.cle)?.let { dernieres[it] }?.plus(intervalle)
            when {
                prochaine == null -> r
                r.type == TypeRappel.ANTICIPE -> null
                !r.quand.isBefore(prochaine) -> r
                else -> r.copy(quand = prochaine, cle = "tache-${tachePlacee(r.cle)}-${prochaine.epochSecond}-heure")
            }
        }.distinctBy { it.cle }
        .sortedBy { it.quand }

/** La tâche d'un rappel de tâche, placée (« tache-12-… ») ou à échéance (« tache-due-12-… ») ; sinon `null`. */
internal fun tacheDe(cle: String): Long? {
    val parties = cle.split('-')
    return when {
        parties.size >= 3 && parties[0] == "tache" && parties[1] == "due" -> parties[2].toLongOrNull()
        else -> tachePlacee(cle)?.toLongOrNull()
    }
}
