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
import app.brasdroit.domain.voix.Confirmation
import app.brasdroit.domain.voix.DateDite
import app.brasdroit.domain.voix.Domaines
import app.brasdroit.domain.voix.EcheanceDite
import app.brasdroit.domain.voix.Secretariat
import app.brasdroit.langage.MoteurLocal
import kotlinx.coroutines.flow.first
import java.time.Instant
import java.time.LocalDate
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

private const val HEURE_PAR_DEFAUT = 18

/**
 * L'instant visé par « demain à 14 h » : [date] ou, à défaut, le jour dit ; sans jour, aujourd'hui si l'heure est à
 * venir, sinon demain. Sans jour ni heure, `null` : rien n'est daté.
 */
internal fun instantDit(
    jour: EcheanceDite,
    date: LocalDate?,
    heure: LocalTime?,
    maintenant: Instant,
    zone: ZoneId,
    dateDite: DateDite? = null,
): Instant? {
    val aujourdhui = maintenant.atZone(zone).toLocalDate()
    val precise = date ?: dateDite?.resoudre(aujourdhui)
    val visee = precise ?: jour.date(aujourdhui) ?: if (heure != null) aujourdhui else return null
    val voulue = visee.atTime(heure ?: LocalTime.of(HEURE_PAR_DEFAUT, 0)).atZone(zone).toInstant()
    val dejaPassee = precise == null && jour == EcheanceDite.AUCUNE && !voulue.isAfter(maintenant)
    return if (dejaPassee) voulue.plusSeconds(SECONDES_PAR_JOUR) else voulue
}

internal fun echeanceDite(
    c: Commande.AjouterTache,
    maintenant: Instant,
    zone: ZoneId,
): Instant? =
    c.dansMinutes?.let { maintenant.plusSeconds(it * SECONDES_PAR_MINUTE) }
        ?: instantDit(c.echeance, null, c.heure, maintenant, zone, c.date)

private const val SECONDES_PAR_JOUR = 86_400L
private const val SECONDES_PAR_MINUTE = 60L

/** Applique une commande, parle et renvoie la phrase dite (affichée aussi à l'écran). */
@Singleton
class ExecuteurCommande
    @Inject
    constructor(
        private val voix: Voix,
        private val depot: TacheRepository,
        private val moteur: MoteurLocal,
        private val notes: NoteRepository,
        private val reponses: ReponsesVocales,
        private val evenements: EvenementsVocaux,
        private val changements: ChangementsVocaux,
        private val secretariat: SecretariatVocal,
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
                    Commande.MaJournee -> Brief.matin(ctx.plan, ctx.zone, ctx.maintenant)
                    Commande.Bilan -> bilan(ctx)
                    Commande.Repeter -> return repeter()
                    Commande.Silence -> return silence()
                    is Commande.Fait -> fait(c.titre, ctx)
                    is Commande.Reporter -> reporter(c.titre, ctx)
                    is Commande.AjouterTache -> ajouter(c, ctx)
                    is Commande.AjouterEvenement -> evenements.creer(c, ctx)
                    is Commande.ChangerEvenement, is Commande.AnnulerEvenement, is Commande.DeplacerEvenement ->
                        changements.traiter(c, ctx)
                    is Commande.Noter, is Secretariat -> secretariat.executer(c, ctx)
                    is Commande.Question -> reponses.repondre(c, ctx)
                    is Commande.Inconnue -> reponses.repondre(Commande.Libre(c.texte), ctx)
                }
            voix.parler(reponse)
            return reponse
        }

        private suspend fun bilan(ctx: ContexteVocal): String =
            Brief.bilan(
                depot.termineesAujourdhui(ctx.maintenant, ctx.zone),
                restantesDuJour(ctx.taches, ctx.maintenant, ctx.zone),
            )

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
            val echeance = echeanceDite(c, ctx.maintenant, ctx.zone)
            val categorie = c.categorie ?: Domaines.categorieDe(c.titre)
            val categorieId =
                categorie?.let { nom ->
                    depot
                        .categories()
                        .first()
                        .firstOrNull { it.nom == nom }
                        ?.id
                }
            depot.ajouter(
                NouvelleTache(
                    c.titre,
                    categorieId,
                    echeance,
                    c.dureeMinutes ?: DUREE_DEFAUT,
                    c.importance ?: IMPORTANCE_DEFAUT,
                    Energie.MOYENNE,
                    c.rappelMinutes,
                ),
                ctx.maintenant,
            )
            val delai = c.dansMinutes
            val precise = c.date
            val quand =
                when {
                    echeance == null -> ""
                    delai != null -> ", dans ${Brief.dureeParlee(delai.toLong())}"
                    precise != null -> ", pour ${precise.dit()}"
                    else -> ", pour ${c.echeance.libelle.ifEmpty { "aujourd'hui" }}"
                }
            val heure = c.heure?.let { " à ${Confirmation.heureDite(it)}" }.orEmpty()
            val rangee = if (categorieId != null) ", catégorie $categorie" else ""
            val rappel =
                c.rappelMinutes?.let {
                    ", rappel ${if (it == 0) "à l'heure" else Brief.dureeParlee(it.toLong()) + " avant"}"
                }
            return "Ajouté : ${c.titre}$quand$heure$rangee${rappel.orEmpty()}."
        }

        private companion object {
            const val DUREE_DEFAUT = 30
            const val IMPORTANCE_DEFAUT = 3
        }
    }
