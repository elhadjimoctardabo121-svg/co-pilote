package app.brasdroit.rappels

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.database.sqlite.SQLiteException
import android.util.Log
import app.brasdroit.abonnement.AbonnementDepot
import app.brasdroit.data.notes.NoteRepository
import app.brasdroit.domain.modes.Modes
import app.brasdroit.domain.rappels.Insistance
import app.brasdroit.domain.rappels.Rappel
import app.brasdroit.domain.rappels.Rappels
import app.brasdroit.domain.rappels.TypeRappel
import app.brasdroit.domain.voix.Brief
import app.brasdroit.domain.voix.PointDeControle
import app.brasdroit.domain.voix.Secretaire
import app.brasdroit.gmail.CourrielsAnnonces
import app.brasdroit.gmail.GmailClient
import app.brasdroit.modes.ModeDepot
import app.brasdroit.reglages.ReglagesDepot
import app.brasdroit.voix.Voix
import app.brasdroit.voix.restantesDuJour
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Instant
import javax.inject.Inject

/** Sonnerie d'un rappel : compose la phrase avec les données du moment, notifie, parle, puis reprogramme. */
@AndroidEntryPoint
class AlarmeReceiver : BroadcastReceiver() {
    @Inject lateinit var plans: PlanDuJour

    @Inject lateinit var abonnement: AbonnementDepot

    @Inject lateinit var programmateur: Programmateur

    @Inject lateinit var voix: Voix

    @Inject lateinit var reglages: ReglagesDepot

    @Inject lateinit var modes: ModeDepot

    @Inject lateinit var gmail: GmailClient

    @Inject lateinit var annonces: CourrielsAnnonces

    @Inject lateinit var notes: NoteRepository

    override fun onReceive(
        contexte: Context,
        intent: Intent,
    ) {
        val type = intent.getStringExtra(TYPE)?.let { TypeRappel.valueOf(it) } ?: return
        val rappel =
            Rappel(
                Instant.ofEpochMilli(intent.getLongExtra(QUAND, 0L)),
                type,
                intent.getStringExtra(TITRE).orEmpty(),
                intent.getStringExtra(CLE).orEmpty(),
                intent.getLongExtra(AVANCE, -1L).takeIf { it >= 0 },
            )
        // Une alarme exacte autorise un service au premier plan : on relance la veille si Android l'avait arrêtée.
        ServicePresence.demarrer(contexte)
        val resultat = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val maintenant = Instant.now()
                Log.i("AlarmeReceiver", "Sonnerie ${rappel.type} ${rappel.cle}")
                val mode = modes.effectif(maintenant)
                val politique = Modes.politique(mode, rappel.type)
                val phrase = if (politique.notifier) composer(rappel, maintenant) else null
                if (phrase == null) {
                    Log.i("AlarmeReceiver", "Rien à dire pour ${rappel.cle} (mode $mode, ou tâche faite/reportée)")
                } else {
                    val id = rappel.cle.hashCode()
                    val boutons = tacheDe(rappel.cle)?.let { ActionRappelReceiver.pour(contexte, it, id) }.orEmpty()
                    val notifiee = Notifications.afficher(contexte, id, titreDe(rappel), phrase, boutons)
                    if (!notifiee) Log.w("AlarmeReceiver", "Notification refusée : autorisation absente")
                    programmateur.noterAnnonce(rappel.cle)
                    // La fin d'un rendez-vous ne se dit pas : on peut être encore en salle. Elle s'affiche seulement.
                    val parler = politique.parler && rappel.type != TypeRappel.FIN
                    val voixDite = if (parler) dire(contexte, phrase) else "non dite"
                    Log.i("AlarmeReceiver", "Rappel ${rappel.type} : voix $voixDite")
                }
            } catch (e: IllegalStateException) {
                Log.e("AlarmeReceiver", "Échec du rappel ${rappel.cle} : ${e.message}")
            } catch (e: SQLiteException) {
                Log.e("AlarmeReceiver", "Base illisible pour ${rappel.cle} : ${e.message}")
            } finally {
                // Même après un échec, on reprogramme : sinon la chaîne d'alarmes s'arrête en silence.
                try {
                    programmateur.reprogrammer(Instant.now())
                } catch (e: SQLiteException) {
                    Log.e("AlarmeReceiver", "Reprogrammation impossible : ${e.message}")
                } finally {
                    resultat.finish()
                }
            }
        }
    }

    /**
     * La voix part dans un service au premier plan (Android coupe un récepteur au bout de quelques secondes) ;
     * s'il est refusé, on parle ici comme avant.
     */
    private suspend fun dire(
        contexte: Context,
        phrase: String,
    ): String =
        when {
            app.brasdroit.voix.ServiceAnnonce
                .dire(contexte, phrase) -> "confiée au service"
            voix.direEtAttendre(phrase) -> "dite"
            else -> "non dite"
        }

    private suspend fun composer(
        rappel: Rappel,
        maintenant: Instant,
    ): String? {
        // E-mails, point de contrôle et fin de rendez-vous relèvent de Gmail et du mode secrétaire : réservés aux
        // abonnés. Les rappels de rendez-vous, de tâches et de notes sonnent toujours.
        if (rappel.type in RESERVES && !abonnement.actif()) return null
        val zone = plans.parametres.zone
        val avance = reglages.actuels.horaires().avanceMinutes
        return when (rappel.type) {
            TypeRappel.BRIEF -> Brief.matin(plans.calculer(maintenant).plan, zone)
            TypeRappel.BILAN -> {
                val jour = plans.calculer(maintenant)
                Brief.bilan(jour.faitesAujourdhui, restantesDuJour(jour.taches, maintenant, zone)) +
                    Secretaire.alerteDemain(jour.evenementsDemain, zone)
            }
            TypeRappel.VERIFICATION -> pointDeControle(maintenant)
            TypeRappel.COURRIEL -> phraseCourriels()
            TypeRappel.RELANCE -> Insistance.phrase(rappel.cle, plans.calculer(maintenant).taches, maintenant, zone)
            else ->
                Rappels.phrase(
                    rappel,
                    zone,
                    avanceMinutes = avance,
                    debut = rappel.quand.plusSeconds((rappel.avanceMinutes ?: avance) * SECONDES),
                )
        }
    }

    /** Tour d'horizon de toutes les N heures : e-mails, agenda (fêtes comprises), tâches, notes, puis les oublis. */
    private suspend fun pointDeControle(maintenant: Instant): String {
        val jour = plans.calculer(maintenant)
        val zone = plans.parametres.zone
        val date = maintenant.atZone(zone).toLocalDate()
        val nonLus =
            try {
                gmail.nonLusIds().size
            } catch (e: IOException) {
                Log.w("AlarmeReceiver", "E-mails non lus inconnus : ${e.message}")
                null
            }
        val nbNotes = notes.entre(date, date).first().size
        return PointDeControle.phrase(
            maintenant,
            zone,
            jour.plan.evenements + jour.plan.evenementsToutLaJournee,
            jour.evenementsDemain,
            jour.taches,
            nbNotes,
            nonLus,
        )
    }

    /** Dit seulement qu'il y a du nouveau, jamais de quoi il s'agit. Silence si rien, ou si Gmail n'est pas prêt. */
    private suspend fun phraseCourriels(): String? =
        try {
            when (val n = annonces.nouveaux(gmail.nonLusIds())) {
                0 -> null
                1 -> "Vous avez un nouvel e-mail."
                else -> "Vous avez $n nouveaux e-mails."
            }
        } catch (e: IOException) {
            Log.w("AlarmeReceiver", "Vérification des e-mails impossible : ${e.message}")
            null
        }

    private fun titreDe(rappel: Rappel) =
        when (rappel.type) {
            TypeRappel.BRIEF -> "Brief du matin"
            TypeRappel.BILAN -> "Bilan du soir"
            TypeRappel.ANTICIPE -> "Dans ${rappel.avanceMinutes ?: reglages.actuels.avanceMinutes} minutes"
            TypeRappel.A_LHEURE -> "C'est l'heure"
            TypeRappel.RELANCE -> "Relance"
            TypeRappel.VERIFICATION -> "Point de contrôle"
            TypeRappel.COURRIEL -> "Nouvel e-mail"
            TypeRappel.FIN -> "Rendez-vous terminé"
            TypeRappel.NOTE -> "Note"
        }

    companion object {
        const val TYPE = "type"
        const val TITRE = "titre"
        const val CLE = "cle"
        const val QUAND = "quand"
        const val AVANCE = "avance"
        private const val SECONDES = 60L
        private val RESERVES = setOf(TypeRappel.COURRIEL, TypeRappel.VERIFICATION, TypeRappel.FIN)
    }
}
