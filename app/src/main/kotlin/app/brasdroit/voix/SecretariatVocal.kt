package app.brasdroit.voix

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.util.Log
import app.brasdroit.data.agenda.AgendaRepository
import app.brasdroit.data.notes.NoteRepository
import app.brasdroit.data.taches.TacheRepository
import app.brasdroit.domain.voix.ChangementsAgenda
import app.brasdroit.domain.voix.Commande
import app.brasdroit.domain.voix.CompteRendu
import app.brasdroit.domain.voix.EcheanceDite
import app.brasdroit.domain.voix.Message
import app.brasdroit.domain.voix.ReporterTout
import app.brasdroit.domain.voix.Secretaire
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Les gestes de secrétariat. Rien ne part à l'extérieur : un message est seulement proposé au partage d'Android,
 * l'utilisateur choisit l'application et le destinataire et l'envoie lui-même.
 */
@Singleton
class SecretariatVocal
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
        private val notes: NoteRepository,
        private val taches: TacheRepository,
        private val agenda: AgendaRepository,
    ) {
        /** Une note dictée ou un geste de secrétariat ; toute autre commande est ignorée. */
        suspend fun executer(
            c: Commande,
            ctx: ContexteVocal,
        ): String =
            when (c) {
                is Commande.Noter -> noter(c, ctx)
                is CompteRendu -> compteRendu(c, ctx)
                is Message -> message(c, ctx)
                ReporterTout -> reporterTout(ctx)
                else -> ""
            }

        private suspend fun noter(
            c: Commande.Noter,
            ctx: ContexteVocal,
        ): String {
            val aujourdhui = ctx.maintenant.atZone(ctx.zone).toLocalDate()
            val jour = c.jour.date(aujourdhui) ?: aujourdhui
            notes.ajouter(c.texte, jour, ctx.maintenant)
            val quand = if (c.jour == EcheanceDite.AUCUNE) "aujourd'hui" else c.jour.libelle
            return "Note enregistrée pour $quand : ${c.texte}."
        }

        private suspend fun compteRendu(
            c: CompteRendu,
            ctx: ContexteVocal,
        ): String {
            notes.ajouter("Compte rendu : ${c.texte}", ctx.maintenant.atZone(ctx.zone).toLocalDate(), ctx.maintenant)
            val actions = Secretaire.actions(c.texte)
            if (actions.isEmpty()) return "Compte rendu gardé dans les notes du jour, sans action à suivre."
            val liste = actions.joinToString(" ; ")
            val combien = if (actions.size > 1) "${actions.size} actions" else "1 action"
            return "Compte rendu gardé dans les notes du jour. J'y relève $combien : $liste. " +
                "Dites « ajoute … » pour en faire des tâches."
        }

        private suspend fun message(
            c: Message,
            ctx: ContexteVocal,
        ): String {
            if (!agenda.autorise()) return "Je n'ai pas accès à l'agenda du téléphone."
            val aujourdhui = ctx.maintenant.atZone(ctx.zone).toLocalDate()
            val jourDit = c.cible.quand.jourVise(aujourdhui)
            val jours =
                if (jourDit !=
                    null
                ) {
                    listOf(jourDit)
                } else {
                    (0L until JOURS_CHERCHES).map { aujourdhui.plusDays(it) }
                }
            val tous = withContext(Dispatchers.IO) { jours.flatMap { agenda.evenements(it, ctx.zone) } }
            val e =
                ChangementsAgenda.trouver(c.cible, tous, ctx.maintenant, ctx.zone).firstOrNull()
                    ?: return "Je ne trouve pas « ${c.cible.mots} » dans l'agenda : je ne peux pas préparer le message."
            val texte = Secretaire.message(e, ctx.zone)
            val partage =
                Intent(Intent.ACTION_SEND)
                    .setType("text/plain")
                    .putExtra(Intent.EXTRA_SUBJECT, e.titre)
                    .putExtra(Intent.EXTRA_TEXT, texte)
            return try {
                contexte.startActivity(
                    Intent.createChooser(partage, "Envoyer le message").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                )
                "Voici un brouillon pour « ${e.titre} ». Choisissez l'application et le destinataire : " +
                    "rien ne part sans vous."
            } catch (ex: ActivityNotFoundException) {
                Log.w("SecretariatVocal", "Partage impossible : ${ex.message}")
                "Aucune application de messagerie trouvée pour envoyer le brouillon."
            }
        }

        private suspend fun reporterTout(ctx: ContexteVocal): String {
            val aujourdhui = ctx.maintenant.atZone(ctx.zone).toLocalDate()
            val dues =
                ctx.taches.filter {
                    it.echeance
                        ?.atZone(ctx.zone)
                        ?.toLocalDate()
                        ?.let { d -> !d.isAfter(aujourdhui) } ==
                        true
                }
            if (dues.isEmpty()) return "Aucune tâche prévue aujourd'hui : rien à reporter."
            dues.forEach { taches.reporterADemain(it.id, ctx.maintenant, ctx.zone) }
            val combien = if (dues.size > 1) "${dues.size} tâches reportées" else "1 tâche reportée"
            return "C'est fait : $combien à demain : ${dues.joinToString(", ") { it.titre }}."
        }

        private companion object {
            const val JOURS_CHERCHES = 45L
        }
    }
