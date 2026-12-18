package app.brasdroit.voix

import app.brasdroit.data.notes.NoteRepository
import app.brasdroit.data.taches.NouvelleTache
import app.brasdroit.data.taches.TacheRepository
import app.brasdroit.domain.langage.Interpretation
import app.brasdroit.domain.langage.Interprete
import app.brasdroit.domain.planning.Energie
import app.brasdroit.domain.planning.Plan
import app.brasdroit.domain.planning.Tache
import app.brasdroit.domain.voix.AnalyseurCommande
import app.brasdroit.domain.voix.Brief
import app.brasdroit.domain.voix.Commande
import app.brasdroit.domain.voix.EcheanceDite
import app.brasdroit.langage.MoteurLocal
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Ce que l'exécuteur sait de la journée au moment de la commande. */
class ContexteVocal(
    val plan: Plan,
    val taches: List<Tache>,
    val maintenant: Instant,
    val zone: ZoneId,
)

/** Tâches à échéance avant la fin de la journée en cours. */
fun restantesDuJour(
    taches: List<Tache>,
    maintenant: Instant,
    zone: ZoneId,
): List<Tache> {
    val fin =
        maintenant
            .atZone(zone)
            .toLocalDate()
            .plusDays(1)
            .atStartOfDay(zone)
            .toInstant()
    return taches.filter { t -> t.echeance?.isBefore(fin) == true }
}

/** Applique une commande, parle et renvoie la phrase dite (affichée aussi à l'écran). */
@Singleton
class ExecuteurCommande
    @Inject
    constructor(
        private val voix: Voix,
        private val depot: TacheRepository,
        private val moteur: MoteurLocal,
        private val notes: NoteRepository,
    ) {
        /** Règles d'abord, puis modèle local s'il est disponible. La source est renvoyée pour pouvoir le dire. */
        suspend fun comprendre(texte: String): Interpretation = Interprete.interpreter(texte, moteur)

        suspend fun executer(
            texte: String,
            ctx: ContexteVocal,
        ): String = executer(comprendre(texte).commande, ctx)

        suspend fun executer(
            commande: Commande,
            ctx: ContexteVocal,
        ): String {
            val reponse =
                when (val c = commande) {
                    Commande.QuoiMaintenant -> Brief.quoiMaintenant(ctx.plan, ctx.maintenant, ctx.zone)
                    Commande.MaJournee -> Brief.matin(ctx.plan, ctx.zone)
                    Commande.Bilan -> bilan(ctx)
                    Commande.Repeter -> return repeter()
                    Commande.Silence -> return silence()
                    is Commande.Fait -> fait(c.titre, ctx)
                    is Commande.Reporter -> reporter(c.titre, ctx)
                    is Commande.AjouterTache -> ajouter(c, ctx)
                    is Commande.Noter -> noter(c, ctx)
                    is Commande.Inconnue -> INCOMPRIS
                }
            voix.parler(reponse)
            return reponse
        }

        private suspend fun bilan(ctx: ContexteVocal): String =
            Brief.bilan(
                depot.termineesAujourdhui(ctx.maintenant, ctx.zone),
                restantesDuJour(ctx.taches, ctx.maintenant, ctx.zone),
            )

        private suspend fun noter(
            c: Commande.Noter,
            ctx: ContexteVocal,
        ): String {
            val aujourdhui = ctx.maintenant.atZone(ctx.zone).toLocalDate()
            val jour = if (c.jour == EcheanceDite.DEMAIN) aujourdhui.plusDays(1) else aujourdhui
            notes.ajouter(c.texte, jour, ctx.maintenant)
            val quand = if (c.jour == EcheanceDite.DEMAIN) "demain" else "aujourd'hui"
            return "Note enregistrée pour $quand : ${c.texte}."
        }

        private fun repeter(): String {
            voix.repeter()
            return "Je répète."
        }

        private fun silence(): String {
            voix.silence()
            return "D'accord, silence."
        }

        /** Une tâche n'est désignée que si un seul titre correspond : sinon on le dit au lieu de deviner. */
        private fun trouver(
            titre: String,
            ctx: ContexteVocal,
        ): Pair<Tache?, String?> {
            if (titre.isBlank()) return null to "Dites le nom de la tâche."
            val cherche = AnalyseurCommande.normaliser(titre)
            val trouvees = ctx.taches.filter { AnalyseurCommande.normaliser(it.titre).contains(cherche) }
            return when (trouvees.size) {
                0 -> null to "Je ne trouve aucune tâche « $titre »."
                1 -> trouvees.first() to null
                else -> null to "Plusieurs tâches correspondent à « $titre ». Précisez le nom."
            }
        }

        private suspend fun fait(
            titre: String,
            ctx: ContexteVocal,
        ): String {
            val (tache, erreur) = trouver(titre, ctx)
            if (tache == null) return erreur.orEmpty()
            depot.terminer(tache.id, ctx.maintenant)
            return "Tâche terminée : ${tache.titre}."
        }

        private suspend fun reporter(
            titre: String,
            ctx: ContexteVocal,
        ): String {
            val (tache, erreur) = trouver(titre, ctx)
            if (tache == null) return erreur.orEmpty()
            depot.reporterADemain(tache.id, ctx.maintenant, ctx.zone)
            return "Reportée à demain : ${tache.titre}."
        }

        private suspend fun ajouter(
            c: Commande.AjouterTache,
            ctx: ContexteVocal,
        ): String {
            val aujourdhui = ctx.maintenant.atZone(ctx.zone).toLocalDate()
            val jour =
                when (c.echeance) {
                    EcheanceDite.AUCUNE -> null
                    EcheanceDite.AUJOURDHUI -> aujourdhui
                    EcheanceDite.DEMAIN -> aujourdhui.plusDays(1)
                }
            val echeance = jour?.atTime(LocalTime.of(HEURE_ECHEANCE, 0))?.atZone(ctx.zone)?.toInstant()
            depot.ajouter(
                NouvelleTache(
                    c.titre,
                    null,
                    echeance,
                    c.dureeMinutes ?: DUREE_DEFAUT,
                    IMPORTANCE_DEFAUT,
                    Energie.MOYENNE,
                ),
                ctx.maintenant,
            )
            val quand = jour?.let { if (it == aujourdhui) ", pour aujourd'hui" else ", pour demain" }.orEmpty()
            return "Ajouté : ${c.titre}$quand."
        }

        private companion object {
            const val INCOMPRIS = "Je n'ai pas compris. Essayez : quoi maintenant, ma journée, ou ajoute une tâche."
            const val HEURE_ECHEANCE = 18
            const val DUREE_DEFAUT = 30
            const val IMPORTANCE_DEFAUT = 3
        }
    }
