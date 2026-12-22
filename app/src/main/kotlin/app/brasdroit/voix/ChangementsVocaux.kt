package app.brasdroit.voix

import app.brasdroit.data.agenda.AgendaModification
import app.brasdroit.data.agenda.AgendaRepository
import app.brasdroit.data.agenda.Modifiable
import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.voix.ChangementsAgenda
import app.brasdroit.domain.voix.Commande
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * « Annule la réunion de jeudi », « déplace le conseil de classe à 18 h » : cherche le rendez-vous dans l'agenda et
 * compose la question de confirmation. Rien n'est changé avant le « oui ».
 */
@Singleton
class ChangementsVocaux
    @Inject
    constructor(
        private val agenda: AgendaRepository,
        private val modification: AgendaModification,
    ) {
        /** Le changement prêt à confirmer, ou une phrase qui dit ce qui manque ([Commande.Incomplet]). */
        suspend fun resoudre(
            c: Commande,
            ctx: ContexteVocal,
        ): Commande {
            val cible =
                when (c) {
                    is Commande.AnnulerEvenement -> c.cible
                    is Commande.DeplacerEvenement -> c.cible
                    else -> return c
                }
            if (!agenda.autorise()) return Commande.Incomplet("Je n'ai pas accès à l'agenda du téléphone.")
            val aujourdhui = ctx.maintenant.atZone(ctx.zone).toLocalDate()
            val jourDit = cible.quand.jourVise(aujourdhui)
            val jours =
                if (jourDit !=
                    null
                ) {
                    listOf(jourDit)
                } else {
                    (0L until JOURS_CHERCHES).map { aujourdhui.plusDays(it) }
                }
            val tous = lire(jours, ctx)
            val trouves = ChangementsAgenda.trouver(cible, tous, ctx.maintenant, ctx.zone)
            val serie = trouves.distinctBy { it.serieId }
            return when {
                trouves.isEmpty() && c is Commande.DeplacerEvenement && c.reporte -> Commande.Reporter(cible.mots)
                trouves.isEmpty() -> Commande.Incomplet("Je ne trouve pas « ${cible.mots} » dans l'agenda.")
                serie.size > 1 -> Commande.Incomplet(ChangementsAgenda.lequel(trouves, ctx.zone))
                else -> preparer(c, trouves.first(), ctx, aujourdhui)
            }
        }

        private suspend fun preparer(
            c: Commande,
            e: Evenement,
            ctx: ContexteVocal,
            aujourdhui: LocalDate,
        ): Commande {
            val serieId = e.serieId ?: return Commande.Incomplet(INTROUVABLE.format(e.titre))
            refus(serieId, e.titre)?.let { return Commande.Incomplet(it) }
            return if (c is Commande.DeplacerEvenement) {
                deplacement(c, e, serieId, ctx, aujourdhui)
            } else {
                val question = ChangementsAgenda.questionSuppression(e, ctx.zone)
                Commande.ChangerEvenement(serieId, e.titre, e.debut, e.fin, null, question)
            }
        }

        /** Pourquoi on ne peut pas toucher à ce rendez-vous ; `null` si on le peut. */
        private suspend fun refus(
            serieId: Long,
            titre: String,
        ): String? =
            when (withContext(Dispatchers.IO) { modification.etat(serieId) }) {
                Modifiable.OUI -> null
                Modifiable.REPETITIF ->
                    "« $titre » se répète : je ne modifie pas encore une série. Changez-la dans Google Agenda."
                Modifiable.LECTURE_SEULE -> "« $titre » est dans un agenda que vous ne pouvez pas modifier."
                Modifiable.SANS_AUTORISATION ->
                    "Autorisez d'abord CO-PILOTE à modifier l'agenda, avec la carte de l'écran Aujourd'hui."
                Modifiable.ABSENT -> INTROUVABLE.format(titre)
            }

        private suspend fun deplacement(
            c: Commande.DeplacerEvenement,
            e: Evenement,
            serieId: Long,
            ctx: ContexteVocal,
            aujourdhui: LocalDate,
        ): Commande {
            if (e.toutLaJournee) {
                return Commande.Incomplet(
                    "« ${e.titre} » dure toute la journée : je ne le déplace pas.",
                )
            }
            val nouveau =
                ChangementsAgenda.nouveauDebut(e, c.vers, aujourdhui, ctx.zone)
                    ?: return Commande.Incomplet(
                        "Dites où déplacer « ${e.titre} », par exemple : à vendredi 10 heures.",
                    )
            val autres = lire(listOf(nouveau.atZone(ctx.zone).toLocalDate()), ctx)
            val genes = ChangementsAgenda.genes(e, nouveau, autres)
            val question = ChangementsAgenda.questionDeplacement(e, nouveau, genes, ctx.zone)
            return Commande.ChangerEvenement(serieId, e.titre, e.debut, e.fin, nouveau, question)
        }

        /**
         * Chemin sans écran de confirmation : un changement confirmé est appliqué ; un changement seulement trouvé est
         * décrit, jamais appliqué.
         */
        suspend fun traiter(
            c: Commande,
            ctx: ContexteVocal,
        ): String {
            if (c is Commande.ChangerEvenement) return appliquer(c, ctx)
            return when (val r = resoudre(c, ctx)) {
                is Commande.ChangerEvenement ->
                    r.question.removeSuffix(" Confirmez-vous ?") +
                        " Redites-le depuis l'écran Aujourd'hui pour confirmer."
                is Commande.Incomplet -> r.phrase
                else -> "Je ne trouve pas ce rendez-vous dans l'agenda."
            }
        }

        /** Applique un changement confirmé. */
        suspend fun appliquer(
            c: Commande.ChangerEvenement,
            ctx: ContexteVocal,
        ): String {
            val nouveau = c.nouveauDebut
            if (nouveau == null) {
                val ok = modification.supprimer(c.serieId)
                // Modification dictée : Google Agenda est mis à jour tout de suite (synchronisation demandée).
                agenda.synchroniser()
                return if (ok) "C'est fait : « ${c.titre} » est supprimé de l'agenda." else ECHEC
            }
            val ok = modification.deplacer(c.serieId, nouveau, nouveau.plus(Duration.between(c.debut, c.fin)))
            agenda.synchroniser()
            return if (ok) {
                "C'est fait : « ${c.titre} » est déplacé au ${ChangementsAgenda.quandDit(
                    nouveau,
                    ctx.zone,
                )}."
            } else {
                ECHEC
            }
        }

        private suspend fun lire(
            jours: List<LocalDate>,
            ctx: ContexteVocal,
        ): List<Evenement> =
            withContext(Dispatchers.IO) {
                jours.flatMap { agenda.evenements(it, ctx.zone) }.distinctBy { it.id to it.debut }
            }

        private companion object {
            const val JOURS_CHERCHES = 45L
            const val INTROUVABLE = "« %s » n'est pas dans l'agenda du téléphone : je ne peux pas le modifier."
            const val ECHEC = "Le changement n'a pas pu être enregistré dans l'agenda. Rien n'a été modifié."
        }
    }
