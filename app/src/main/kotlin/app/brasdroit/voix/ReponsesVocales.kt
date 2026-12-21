package app.brasdroit.voix

import android.util.Log
import app.brasdroit.aide.AideEnLigne
import app.brasdroit.data.agenda.AgendaRepository
import app.brasdroit.data.notes.NoteRepository
import app.brasdroit.domain.langage.Conversation
import app.brasdroit.domain.voix.Commande
import app.brasdroit.domain.voix.EcheanceDite
import app.brasdroit.domain.voix.Reponses
import app.brasdroit.domain.voix.ReponsesAgenda
import app.brasdroit.gmail.GmailClient
import app.brasdroit.langage.MoteurLocal
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Va chercher ce qu'il faut (agenda du téléphone, notes) pour répondre aux questions : rien n'est modifié. */
@Singleton
class ReponsesVocales
    @Inject
    constructor(
        private val agenda: AgendaRepository,
        private val notes: NoteRepository,
        private val moteur: MoteurLocal,
        private val gmail: GmailClient,
        private val voix: Voix,
        private val plus: ReponsesPlusVocales,
        private val aide: AideEnLigne,
    ) {
        suspend fun repondre(
            question: Commande.Question,
            ctx: ContexteVocal,
        ): String =
            when (question) {
                is Commande.AgendaDe -> agendaDe(question.jour, ctx)
                Commande.Prochain -> Reponses.prochain(ctx.plan.evenements, ctx.maintenant, ctx.zone)
                Commande.TempsLibre -> Reponses.tempsLibre(ctx.plan.creneauxLibres, ctx.maintenant, ctx.zone)
                Commande.MesTaches -> Reponses.mesTaches(ctx.taches)
                Commande.TachesEnRetard -> Reponses.enRetard(ctx.taches, ctx.maintenant)
                is Commande.LireNotes -> lireNotes(question.jour, ctx)
                Commande.Aide -> aide.texte()
                is Commande.Compter -> compter(question, ctx)
                is Commande.Disponible -> disponible(question, ctx)
                is Commande.Fete -> ReponsesAgenda.fete(question.motCle, aujourdhui(ctx))
                is Commande.Incomplet -> question.phrase
                is Commande.QuestionPlus -> plus.repondre(question, ctx)
                is Commande.Libre -> libre(question.question, ctx)
            }

        private suspend fun compter(
            c: Commande.Compter,
            ctx: ContexteVocal,
        ): String {
            if (!agenda.autorise()) return Reponses.SANS_ACCES
            val (debut, fin) = c.periode.bornes(aujourdhui(ctx))
            val evenements =
                withContext(Dispatchers.IO) {
                    generateSequence(debut) { it.plusDays(1) }
                        .takeWhile { it.isBefore(fin) }
                        .flatMap { agenda.evenements(it, ctx.zone) }
                        .toList()
                }.distinctBy { it.id to it.debut }
                    .filter {
                        it.debut >= debut.atStartOfDay(ctx.zone).toInstant() &&
                            it.debut < fin.atStartOfDay(ctx.zone).toInstant()
                    }
            return Reponses.compter(c.nom, c.periode, evenements, ctx.zone, ctx.maintenant)
        }

        private suspend fun disponible(
            q: Commande.Disponible,
            ctx: ContexteVocal,
        ): String {
            if (!agenda.autorise()) return Reponses.SANS_ACCES
            val aujourdhui = aujourdhui(ctx)
            val date = q.date?.resoudre(aujourdhui) ?: q.jour.date(aujourdhui) ?: aujourdhui
            val debutJour = date.atStartOfDay(ctx.zone).toInstant()
            val finJour = date.plusDays(1).atStartOfDay(ctx.zone).toInstant()
            val evenements =
                withContext(Dispatchers.IO) { agenda.evenements(date, ctx.zone) }
                    .filter { it.debut < finJour && it.fin > debutJour }
            return ReponsesAgenda.disponible(date, q.heure, evenements, ctx.zone)
        }

        private fun aujourdhui(ctx: ContexteVocal): LocalDate = ctx.maintenant.atZone(ctx.zone).toLocalDate()

        private suspend fun agendaDe(
            jour: EcheanceDite,
            ctx: ContexteVocal,
        ): String {
            val date = jour.date(aujourdhui(ctx)) ?: aujourdhui(ctx)
            val debutJour = date.atStartOfDay(ctx.zone).toInstant()
            val finJour = date.plusDays(1).atStartOfDay(ctx.zone).toInstant()
            val evenements =
                withContext(Dispatchers.IO) { agenda.evenements(date, ctx.zone) }
                    .filter { it.debut.isBefore(finJour) && it.fin.isAfter(debutJour) }
            val nbTaches = ctx.taches.count { t -> t.echeance?.let { it >= debutJour && it < finJour } == true }
            return Reponses.agenda(jour, agenda.autorise(), evenements, nbTaches, ctx.zone)
        }

        /** Question libre : le modèle lit un résumé de vos données et répond. Il ne peut rien modifier. */
        private suspend fun libre(
            question: String,
            ctx: ContexteVocal,
        ): String {
            if (!moteur.disponible) return Conversation.SANS_MODELE
            voix.parler("Je regarde vos données.")
            val aujourdhui = aujourdhui(ctx)
            val evenements =
                withContext(
                    Dispatchers.IO,
                ) { (0L until JOURS_VUS).flatMap { agenda.evenements(aujourdhui.plusDays(it), ctx.zone) } }
                    .distinctBy { it.id to it.debut }
            val besoins = Conversation.besoins(question)
            val notesVues =
                if (besoins.notes) {
                    notes
                        .entre(
                            aujourdhui,
                            aujourdhui.plusDays(JOURS_VUS),
                        ).first()
                } else {
                    emptyList()
                }
            val nonLus =
                if (!besoins.courriels) {
                    null
                } else {
                    withTimeoutOrNull(DELAI_COURRIELS_MS) {
                        try {
                            gmail.nonLusIds().size
                        } catch (e: IOException) {
                            Log.w("ReponsesVocales", "E-mails non lus inconnus : ${e.message}")
                            null
                        }
                    }
                }
            val contexte =
                Conversation.contexte(
                    ctx.maintenant,
                    ctx.zone,
                    evenements,
                    if (besoins.taches) ctx.taches else emptyList(),
                    notesVues,
                    if (besoins.creneaux) ctx.plan.creneauxLibres else emptyList(),
                    nonLus,
                )
            return Conversation.lire(moteur.repondre(Conversation.invite(question, contexte)))
                ?: Conversation.SANS_REPONSE
        }

        private companion object {
            const val JOURS_VUS = 7L
            const val DELAI_COURRIELS_MS = 4_000L
        }

        private suspend fun lireNotes(
            jour: EcheanceDite,
            ctx: ContexteVocal,
        ): String {
            val date = jour.date(aujourdhui(ctx)) ?: aujourdhui(ctx)
            val textes = notes.entre(date, date).first().map { it.texte }
            return Reponses.notes(jour, textes)
        }
    }
