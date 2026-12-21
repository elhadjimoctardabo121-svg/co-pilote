package app.brasdroit.domain.voix

import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Phrases
import app.brasdroit.domain.planning.Tache
import java.time.Instant
import java.time.ZoneId

/**
 * Le point de contrôle de toutes les N heures : un tour d'horizon parlé (e-mails, rendez-vous, fêtes
 * et jours fériés de l'agenda, tâches, notes), puis la question des oublis. Rien n'est inventé.
 */
object PointDeControle {
    private const val MAX_TITRES = 2
    private const val QUESTION =
        "Avez-vous un événement, une tâche ou autre chose à enregistrer, par oubli ? " +
            "Touchez le micro et dites par exemple : ajoute, suivi de la tâche."

    /** [nonLus] vaut `null` quand Gmail n'est pas connecté ou injoignable : on n'en parle alors pas. */
    fun phrase(
        maintenant: Instant,
        zone: ZoneId,
        evenementsAujourdhui: List<Evenement>,
        evenementsDemain: List<Evenement>,
        taches: List<Tache>,
        notesDuJour: Int,
        nonLus: Int?,
    ): String {
        val heure = Phrases.heure(maintenant, zone)
        val aujourdhui = maintenant.atZone(zone).toLocalDate()
        val demain = aujourdhui.plusDays(1)

        fun jour(e: Evenement) = e.debut.atZone(zone).toLocalDate()
        val fetes =
            evenementsAujourdhui.filter {
                it.toutLaJournee &&
                    jour(it) <= aujourdhui &&
                    dernierJour(it, zone) >= aujourdhui
            }
        val prochains =
            evenementsAujourdhui.filter { !it.toutLaJournee && it.fin.isAfter(maintenant) }.sortedBy { it.debut }
        val fetesDemain = evenementsDemain.filter { it.toutLaJournee && jour(it) == demain }
        val demainDates = evenementsDemain.filter { !it.toutLaJournee && jour(it) == demain }
        val retard = taches.filter { it.echeance?.isBefore(maintenant) == true }
        val parties =
            listOfNotNull(
                nonLus?.let { courriels(it) },
                fetes.takeIf { it.isNotEmpty() }?.let { "Aujourd'hui : ${titres(it)}." },
                rendezVous(prochains, zone),
                taches(taches.size, retard),
                demainDit(demainDates, fetesDemain),
                notesDuJour.takeIf { it > 0 }?.let { "${nombre(it, "note")} pour aujourd'hui." },
            )
        val corps = if (parties.isEmpty()) "Rien de particulier dans vos données." else parties.joinToString(" ")
        return "Point de contrôle de $heure. $corps $QUESTION"
    }

    /** Un événement « toute la journée » finit à minuit : son dernier jour est la veille de sa fin. */
    private fun dernierJour(
        evenement: Evenement,
        zone: ZoneId,
    ) = evenement.fin
        .minusSeconds(1)
        .atZone(zone)
        .toLocalDate()

    private fun nombre(
        n: Int,
        mot: String,
    ) = if (n > 1) "$n ${mot}s" else "$n $mot"

    private fun courriels(n: Int) =
        when (n) {
            0 -> "Aucun e-mail non lu."
            1 -> "Un e-mail non lu."
            else -> "$n e-mails non lus."
        }

    private fun titres(evenements: List<Evenement>): String {
        val dits = evenements.take(MAX_TITRES).joinToString(", ") { it.titre }
        val reste = evenements.size - MAX_TITRES
        return if (reste > 0) "$dits et ${nombre(reste, "autre")}" else dits
    }

    private fun rendezVous(
        prochains: List<Evenement>,
        zone: ZoneId,
    ): String? {
        val premier = prochains.firstOrNull() ?: return null
        val suite = if (prochains.size > 1) ", puis ${nombre(prochains.size - 1, "autre")} aujourd'hui" else ""
        return "Prochain rendez-vous : ${premier.titre} à ${Phrases.heure(premier.debut, zone)}$suite."
    }

    private fun taches(
        total: Int,
        retard: List<Tache>,
    ): String? {
        if (total == 0) return null
        val enRetard =
            if (retard.isEmpty()) "" else ", dont ${retard.size} en retard : ${titresTaches(retard)}"
        return "${nombre(total, "tâche")} en attente$enRetard."
    }

    private fun titresTaches(taches: List<Tache>) = taches.take(MAX_TITRES).joinToString(", ") { it.titre }

    private fun demainDit(
        rendezVous: List<Evenement>,
        fetes: List<Evenement>,
    ): String? {
        val parties =
            listOfNotNull(
                rendezVous.takeIf { it.isNotEmpty() }?.let { nombre(it.size, "rendez-vous") },
                fetes.takeIf { it.isNotEmpty() }?.let { titres(it) },
            )
        return parties.takeIf { it.isNotEmpty() }?.let { "Demain : ${it.joinToString(", ")}." }
    }
}
