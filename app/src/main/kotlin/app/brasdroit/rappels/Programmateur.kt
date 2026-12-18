package app.brasdroit.rappels

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import app.brasdroit.domain.rappels.Insistance
import app.brasdroit.domain.rappels.Rappel
import app.brasdroit.domain.rappels.Rappels
import app.brasdroit.modes.ModeDepot
import app.brasdroit.reglages.ReglagesDepot
import dagger.hilt.android.qualifiers.ApplicationContext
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
                    Insistance.prochaines(maintenant, zone, jour.taches, evenements, actuels.regleRelances())
                } else {
                    emptyList()
                }
            val rappels =
                (
                    Rappels.prochains(maintenant, zone, evenements, jour.plan.placements, actuels.horaires()) +
                        relances
                ).sortedBy { it.quand }
            val anciennes = memoire.getStringSet(CLES, emptySet()).orEmpty()
            val nouvelles = rappels.map { it.cle }.toSet()
            (anciennes - nouvelles).forEach { annuler(it) }
            rappels.forEach { programmer(it) }
            memoire.edit().putStringSet(CLES, nouvelles).apply()
            modes.rafraichirWidget()
        }

        /** Les alarmes exactes demandent une autorisation ; sans elle, Android peut les décaler de quelques minutes. */
        fun alarmesExactesPermises(): Boolean =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmes.canScheduleExactAlarms()

        private fun intention(cle: String): Intent =
            Intent(contexte, AlarmeReceiver::class.java).setAction(ACTION_PREFIXE + cle)

        private fun programmer(r: Rappel) {
            val pending =
                PendingIntent.getBroadcast(
                    contexte,
                    r.cle.hashCode(),
                    intention(r.cle)
                        .putExtra(AlarmeReceiver.TYPE, r.type.name)
                        .putExtra(AlarmeReceiver.TITRE, r.titre)
                        .putExtra(AlarmeReceiver.CLE, r.cle)
                        .putExtra(AlarmeReceiver.QUAND, r.quand.toEpochMilli()),
                    PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                )
            val quand = r.quand.toEpochMilli()
            if (alarmesExactesPermises()) {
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
            const val ACTION_PREFIXE = "app.brasdroit.RAPPEL:"
        }
    }
