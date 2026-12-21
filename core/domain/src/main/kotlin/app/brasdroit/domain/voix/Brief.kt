package app.brasdroit.domain.voix

import app.brasdroit.domain.planning.NiveauCharge
import app.brasdroit.domain.planning.Phrases
import app.brasdroit.domain.planning.Plan
import app.brasdroit.domain.planning.Tache
import java.time.Instant
import java.time.ZoneId

/** Textes dits à voix haute. Tout vient du plan calculé : rien n'est inventé. */
object Brief {
    private const val MINUTES_PAR_HEURE = 60
    private const val MAX_CITEES = 3

    private data class Ligne(
        val titre: String,
        val debut: Instant,
        val fin: Instant,
        val estTache: Boolean,
    )

    fun dureeParlee(minutes: Long): String {
        val h = minutes / MINUTES_PAR_HEURE
        val m = minutes % MINUTES_PAR_HEURE
        return when {
            h == 0L -> "$m minutes"
            m == 0L -> "$h heure${if (h > 1) "s" else ""}"
            else -> "$h heure${if (h > 1) "s" else ""} $m"
        }
    }

    private fun lignes(plan: Plan): List<Ligne> =
        (
            plan.evenements.map { Ligne(it.titre, it.debut, it.fin, false) } +
                plan.placements.map { Ligne(it.tache.titre, it.creneau.debut, it.creneau.fin, true) }
        ).sortedBy { it.debut }

    private fun niveau(n: NiveauCharge) =
        when (n) {
            NiveauCharge.LEGERE -> "légère"
            NiveauCharge.NORMALE -> "normale"
            NiveauCharge.CHARGEE -> "chargée"
            NiveauCharge.SURCHARGE -> "en surcharge"
        }

    /** [maintenant] donné (« ma journée » en cours de journée) : on cite le prochain rendez-vous, pas le premier. */
    fun matin(
        plan: Plan,
        zone: ZoneId,
        maintenant: Instant? = null,
    ): String {
        val l = lignes(plan)
        val parties = mutableListOf("Bonjour.")
        plan.evenementsToutLaJournee
            .takeIf { it.isNotEmpty() }
            ?.let { parties += "Aujourd'hui : ${it.joinToString(", ") { e -> e.titre }}." }
        if (l.isEmpty() && plan.nonPlacees.isEmpty()) {
            parties += "Rien de prévu aujourd'hui."
            return parties.joinToString(" ")
        }
        val niveauDit = niveau(plan.charge.niveau)
        val nbEvt = plan.evenements.size
        val nbTaches = plan.placements.size
        parties +=
            "Journée $niveauDit : ${compte(nbEvt, "événement")}, ${compte(nbTaches, "tâche placée", "tâches placées")}."
        val suivant = plan.evenements.firstOrNull { maintenant == null || it.fin.isAfter(maintenant) }
        parties +=
            when {
                suivant == null -> "Plus de rendez-vous aujourd'hui."
                maintenant != null && !suivant.debut.isAfter(maintenant) ->
                    "En ce moment : ${suivant.titre}, jusqu'à ${Phrases.heure(suivant.fin, zone)}."
                suivant != plan.evenements.first() ->
                    "Prochain rendez-vous : ${suivant.titre} à ${Phrases.heure(suivant.debut, zone)}."
                else -> "Premier rendez-vous : ${suivant.titre} à ${Phrases.heure(suivant.debut, zone)}."
            }
        if (plan.conflits.isNotEmpty()) parties += "Attention, ${compte(plan.conflits.size, "conflit")} dans l'agenda."
        if (plan.nonPlacees.isNotEmpty()) {
            parties +=
                "${compte(plan.nonPlacees.size, "tâche ne tient", "tâches ne tiennent")} pas aujourd'hui."
        }
        plan.propositions.firstOrNull()?.let { parties += it.phrase }
        return parties.joinToString(" ")
    }

    fun quoiMaintenant(
        plan: Plan,
        maintenant: Instant,
        zone: ZoneId,
    ): String {
        val l = lignes(plan)
        l.firstOrNull { !maintenant.isBefore(it.debut) && maintenant.isBefore(it.fin) }?.let {
            return "Vous êtes sur : ${it.titre}, jusqu'à ${Phrases.heure(it.fin, zone)}."
        }
        val suivante = l.firstOrNull { it.debut.isAfter(maintenant) }
        return if (suivante == null) {
            "Plus rien de prévu pour le reste de la journée."
        } else {
            val genre = if (suivante.estTache) "la tâche" else "l'événement"
            "Ensuite : $genre ${suivante.titre}, à ${Phrases.heure(suivante.debut, zone)}."
        }
    }

    /** [faitesAujourdhui] est `null` quand le nombre n'est pas connu : on ne l'invente pas. */
    fun bilan(
        faitesAujourdhui: Int?,
        restantes: List<Tache>,
    ): String {
        val fait =
            when (faitesAujourdhui) {
                null -> "Bilan de la journée."
                0 -> "Aucune tâche terminée aujourd'hui."
                1 -> "Une tâche terminée aujourd'hui."
                else -> "$faitesAujourdhui tâches terminées aujourd'hui."
            }
        if (restantes.isEmpty()) return "$fait Il ne reste rien d'urgent."
        val noms = restantes.take(MAX_CITEES).joinToString(", ") { it.titre }
        val reste = restantes.size - MAX_CITEES
        val suite = if (reste > 0) " et $reste autre(s)" else ""
        return "$fait Il reste ${restantes.size} : $noms$suite. Je peux les reporter à demain."
    }

    private fun compte(
        n: Int,
        un: String,
        plusieurs: String = "${un}s",
    ) = if (n > 1) "$n $plusieurs" else "$n $un"
}
