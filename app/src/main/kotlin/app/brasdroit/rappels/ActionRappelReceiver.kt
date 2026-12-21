package app.brasdroit.rappels

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.brasdroit.R
import app.brasdroit.data.taches.TacheRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/** Les boutons « Fait » et « Demain » d'un rappel de tâche : la tâche change sans ouvrir l'application. */
@AndroidEntryPoint
class ActionRappelReceiver : BroadcastReceiver() {
    @Inject lateinit var depot: TacheRepository

    @Inject lateinit var programmateur: Programmateur

    @Inject lateinit var plans: PlanDuJour

    override fun onReceive(
        contexte: Context,
        intent: Intent,
    ) {
        val action = intent.action?.takeIf { it == FAIT || it == DEMAIN } ?: return
        val tache = intent.getLongExtra(TACHE, -1L).takeIf { it > 0 } ?: return
        val notif = intent.getIntExtra(NOTIF, 0)
        val resultat = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val maintenant = Instant.now()
                if (action == FAIT) {
                    depot.terminer(tache, maintenant)
                } else {
                    depot.reporterADemain(tache, maintenant, plans.parametres.zone)
                }
                NotificationManagerCompat.from(contexte).cancel(notif)
                programmateur.reprogrammer(maintenant)
            } finally {
                resultat.finish()
            }
        }
    }

    companion object {
        private const val FAIT = "app.brasdroit.ACTION_FAIT"
        private const val DEMAIN = "app.brasdroit.ACTION_DEMAIN"
        private const val TACHE = "tache"
        private const val NOTIF = "notif"

        /** Les deux boutons d'un rappel de tâche. */
        fun pour(
            contexte: Context,
            tache: Long,
            notif: Int,
        ): List<NotificationCompat.Action> =
            listOf(FAIT to "Fait", DEMAIN to "Demain").mapIndexed { i, (action, libelle) ->
                val intention =
                    Intent(contexte, ActionRappelReceiver::class.java)
                        .setAction(action)
                        .putExtra(TACHE, tache)
                        .putExtra(NOTIF, notif)
                val enAttente =
                    PendingIntent.getBroadcast(
                        contexte,
                        notif * 2 + i,
                        intention,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                NotificationCompat.Action(R.drawable.ic_micro, libelle, enAttente)
            }
    }
}
