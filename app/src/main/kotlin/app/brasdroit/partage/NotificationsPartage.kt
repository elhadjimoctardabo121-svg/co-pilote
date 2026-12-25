package app.brasdroit.partage

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import app.brasdroit.R
import app.brasdroit.domain.partage.EtatPartage
import app.brasdroit.domain.partage.Nouvelle
import app.brasdroit.domain.partage.Partage
import app.brasdroit.domain.partage.PhrasesPartage
import app.brasdroit.domain.partage.Sens
import app.brasdroit.domain.planning.Parametres
import app.brasdroit.domain.planning.Phrases
import app.brasdroit.rappels.Notifications
import dagger.hilt.android.AndroidEntryPoint
import java.time.Instant
import javax.inject.Inject

/** Annonce ce qu'a rapporté le facteur. Une tâche à accepter porte les boutons « Accepter » et « Refuser ». */
object NotificationsPartage {
    private const val BASE = 7_100_000
    private const val PLAGE = 100_000L

    fun annoncer(
        contexte: Context,
        n: Nouvelle,
    ) {
        val (titre, texte) = PhrasesPartage.annonce(n) { quand(it) }
        val p =
            when (n) {
                is Nouvelle.Proposee -> n.partage
                is Nouvelle.Changee -> n.partage
                else -> null
            }
        val id = p?.let { numero(it.id) } ?: (BASE - 1 - (n.nom.hashCode() and 0xFFFF))
        val aAccepter = p != null && p.sens == Sens.RECUE && p.etat == EtatPartage.PROPOSEE
        val boutons = if (aAccepter) ReponsePartageReceiver.boutons(contexte, checkNotNull(p).id, id) else emptyList()
        Notifications.afficher(contexte, id, titre, texte, boutons)
    }

    fun retirer(
        contexte: Context,
        partageId: Long,
    ) = NotificationManagerCompat.from(contexte).cancel(numero(partageId))

    /** « demain à 10:00 », ou « sans date ». */
    fun quand(p: Partage): String =
        p.contenu.echeance
            ?.let { Phrases.echeance(it, Instant.now(), Parametres().zone).replaceFirstChar(Char::lowercase) }
            ?: "sans date"

    private fun numero(partageId: Long): Int = BASE + (partageId % PLAGE).toInt()
}

/** « Accepter » ou « Refuser » depuis la notification, sans ouvrir l'application. */
@AndroidEntryPoint
class ReponsePartageReceiver : BroadcastReceiver() {
    @Inject lateinit var reponses: ReponsesPartage

    override fun onReceive(
        contexte: Context,
        intent: Intent,
    ) {
        val accepte = (intent.action ?: return) == ACCEPTER
        val partage = intent.getLongExtra(PARTAGE, -1L).takeIf { it > 0 } ?: return
        patienter { reponses.repondre(partage, accepte).join() }
    }

    companion object {
        private const val ACCEPTER = "app.brasdroit.PARTAGE_ACCEPTER"
        private const val REFUSER = "app.brasdroit.PARTAGE_REFUSER"
        private const val PARTAGE = "partage"

        fun boutons(
            contexte: Context,
            partageId: Long,
            notif: Int,
        ): List<NotificationCompat.Action> =
            listOf(ACCEPTER to "Accepter", REFUSER to "Refuser").map { (action, libelle) ->
                val intention =
                    Intent(contexte, ReponsePartageReceiver::class.java).setAction(action).putExtra(PARTAGE, partageId)
                val enAttente =
                    PendingIntent.getBroadcast(
                        contexte,
                        notif,
                        intention,
                        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
                    )
                NotificationCompat.Action(R.drawable.ic_micro, libelle, enAttente)
            }
    }
}
