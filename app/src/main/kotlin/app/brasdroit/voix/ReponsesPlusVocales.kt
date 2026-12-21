package app.brasdroit.voix

import app.brasdroit.data.agenda.AgendaRepository
import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.voix.AgendaPeriode
import app.brasdroit.domain.voix.ChangementsAgenda
import app.brasdroit.domain.voix.Charge
import app.brasdroit.domain.voix.Chercher
import app.brasdroit.domain.voix.Cible
import app.brasdroit.domain.voix.Commande
import app.brasdroit.domain.voix.CreneauLibre
import app.brasdroit.domain.voix.HeuresDe
import app.brasdroit.domain.voix.Journee
import app.brasdroit.domain.voix.Moment
import app.brasdroit.domain.voix.Periode
import app.brasdroit.domain.voix.PremierDernier
import app.brasdroit.domain.voix.Preparer
import app.brasdroit.domain.voix.Prioriser
import app.brasdroit.domain.voix.QuelleDate
import app.brasdroit.domain.voix.QuestionOuverte
import app.brasdroit.domain.voix.Reponses
import app.brasdroit.domain.voix.ReponsesAgenda
import app.brasdroit.domain.voix.ReponsesDates
import app.brasdroit.domain.voix.ReponsesPeriodes
import app.brasdroit.domain.voix.ReponsesTaches
import app.brasdroit.domain.voix.Secretaire
import app.brasdroit.domain.voix.TachesChoisies
import app.brasdroit.reglages.ReglagesDepot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Va chercher dans l'agenda et les tâches de quoi répondre aux questions de la phase C ; rien n'est modifié. */
@Singleton
class ReponsesPlusVocales
    @Inject
    constructor(
        private val agenda: AgendaRepository,
        private val reglages: ReglagesDepot,
        private val ouvertes: ReponsesOuvertes,
    ) {
        suspend fun repondre(
            q: Commande.QuestionPlus,
            ctx: ContexteVocal,
        ): String {
            val aujourdhui = ctx.maintenant.atZone(ctx.zone).toLocalDate()
            return when (q) {
                is QuelleDate -> ReponsesDates.quelleDate(q, aujourdhui)
                is TachesChoisies -> ReponsesTaches.choisies(q, ctx.taches, ctx.maintenant, ctx.zone)
                Prioriser -> Secretaire.prioriser(ctx.taches, ctx.maintenant, ctx.zone)
                is QuestionOuverte -> ouvertes.repondre(q, ctx)
                else -> if (agenda.autorise()) agendaRequis(q, ctx, aujourdhui) else Reponses.SANS_ACCES
            }
        }

        private suspend fun agendaRequis(
            q: Commande.QuestionPlus,
            ctx: ContexteVocal,
            aujourdhui: LocalDate,
        ): String =
            when (q) {
                is AgendaPeriode -> periode(q, ctx, aujourdhui)
                is Preparer -> {
                    val jour = q.jour.date(aujourdhui) ?: aujourdhui.plusDays(1)
                    val dues = ctx.taches.filter { it.echeance?.atZone(ctx.zone)?.toLocalDate() == jour }
                    val libelle =
                        if (jour ==
                            aujourdhui.plusDays(1)
                        ) {
                            "pour demain"
                        } else {
                            "pour ${ReponsesAgenda.jourDit(jour)}"
                        }
                    Secretaire.preparer(libelle, lire(listOf(jour), ctx), dues, ctx.zone)
                }
                is CreneauLibre -> creneau(q, ctx, aujourdhui)
                is PremierDernier -> {
                    val jour = q.date?.resoudre(aujourdhui) ?: q.jour.date(aujourdhui) ?: aujourdhui
                    val libelle = if (jour == aujourdhui) "aujourd'hui" else ReponsesAgenda.jourDit(jour)
                    ReponsesPeriodes.premierDernier(q.premier, libelle, lire(listOf(jour), ctx), ctx.zone)
                }
                is Charge -> {
                    val jours = jours(q.periode, aujourdhui)
                    ReponsesPeriodes.charge(q.periode.libelle, jours, lire(jours, ctx), ctx.zone)
                }
                is HeuresDe ->
                    ReponsesPeriodes.heuresDe(
                        q.nom,
                        q.periode.libelle,
                        lire(jours(q.periode, aujourdhui), ctx),
                    )
                is Chercher -> {
                    val tous = lire((0L until JOURS_CHERCHES).map { aujourdhui.plusDays(it) }, ctx)
                    val trouves = ChangementsAgenda.trouver(Cible(q.mots, Moment()), tous, ctx.maintenant, ctx.zone)
                    ReponsesPeriodes.chercher(q.mots, trouves, ctx.zone)
                }
                else -> ""
            }

        private suspend fun periode(
            q: AgendaPeriode,
            ctx: ContexteVocal,
            aujourdhui: LocalDate,
        ): String {
            val date = q.date?.resoudre(aujourdhui)
            val jours = date?.let { listOf(it) } ?: jours(q.periode, aujourdhui)
            val libelle = date?.let { "le ${ReponsesAgenda.jourDit(it)}" } ?: q.periode.libelle
            return ReponsesPeriodes.agenda(libelle, lire(jours, ctx), ctx.zone)
        }

        private suspend fun creneau(
            q: CreneauLibre,
            ctx: ContexteVocal,
            aujourdhui: LocalDate,
        ): String {
            val jours = q.jour.date(aujourdhui)?.let { listOf(it) } ?: jours(q.periode, aujourdhui)
            val journee = Journee(reglages.actuels.debutJournee, reglages.actuels.finJournee)
            return ReponsesPeriodes.creneaux(
                q.dureeMinutes,
                jours,
                lire(jours, ctx),
                journee,
                q.partie,
                ctx.maintenant,
                ctx.zone,
            )
        }

        private fun jours(
            p: Periode,
            aujourdhui: LocalDate,
        ): List<LocalDate> {
            val (debut, fin) = p.bornes(aujourdhui)
            return generateSequence(debut) { it.plusDays(1) }.takeWhile { it.isBefore(fin) }.toList()
        }

        private suspend fun lire(
            jours: List<LocalDate>,
            ctx: ContexteVocal,
        ): List<Evenement> =
            withContext(Dispatchers.IO) {
                jours
                    .flatMap { j ->
                        val debut = j.atStartOfDay(ctx.zone).toInstant()
                        val fin = j.plusDays(1).atStartOfDay(ctx.zone).toInstant()
                        agenda.evenements(j, ctx.zone).filter { it.debut >= debut && it.debut < fin }
                    }.distinctBy { it.id to it.debut }
            }

        private companion object {
            const val JOURS_CHERCHES = 60L
        }
    }
