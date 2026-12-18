package app.brasdroit.domain.planning

import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/**
 * Planificateur déterministe : à entrées identiques, plan identique, et chaque choix se justifie.
 *
 * Règles :
 * 1. Les tâches dont l'échéance tombe aujourd'hui (ou est dépassée) passent d'abord, par score décroissant ;
 *    les autres (échéance sous 7 jours, ou sans échéance mais importance >= 4) comblent ce qui reste.
 * 2. Seul le temps libre moins le tampon est utilisable.
 * 3. Une tâche exigeante prend le premier créneau libre (le matin) ; une tâche légère préfère l'après-midi.
 * 4. Dans un même créneau, les tâches de même catégorie sont regroupées.
 * 5. Une tâche dont une dépendance n'est pas faite n'est pas placée.
 */
object Planificateur {
    private const val JOURS_ANTICIPATION = 7L
    private const val IMPORTANCE_MIN_SANS_ECHEANCE = 4
    private const val IMPORTANCE_CRITIQUE = 4
    private const val IMPORTANCE_FAIBLE = 2

    fun planifier(
        date: LocalDate,
        taches: List<Tache>,
        evenements: List<Evenement>,
        p: Parametres,
        maintenant: Instant,
    ): Plan {
        val aujourdhui = maintenant.atZone(p.zone).toLocalDate()
        val libres = Creneaux.libres(date, evenements, p, apres = if (date == aujourdhui) maintenant else null)
        val minutesLibres = libres.sumOf { it.minutes }
        val minutesUtilisables = minutesLibres * (100 - p.tamponPourcent) / 100

        val selection = Selection(date, taches, p, maintenant)
        val cases = libres.map(::Case)
        val remplissage = remplir(selection, cases, p, minutesUtilisables)

        val charge =
            Charge(
                minutesLibres,
                minutesUtilisables,
                selection.duesDebloquees.sumOf { it.dureeMinutes }.toLong(),
                remplissage.minutesUtilisees,
            )
        return Plan(
            date = date,
            evenements = Creneaux.evenementsHoraires(date, evenements, p.zone),
            evenementsToutLaJournee = Creneaux.evenementsToutLaJournee(date, evenements, p.zone),
            conflits = Creneaux.conflits(date, evenements, p.zone),
            placements = cases.flatMap { it.placements(selection.scores) }.sortedBy { it.creneau.debut },
            nonPlacees = remplissage.nonPlacees,
            propositions = proposer(remplissage.nonPlacees),
            creneauxLibres = cases.mapNotNull { it.reste(p.dureeMinimaleCreneauMin) },
            charge = charge,
        )
    }

    private class Remplissage(
        val nonPlacees: List<NonPlacee>,
        val minutesUtilisees: Long,
    )

    private fun remplir(
        selection: Selection,
        cases: List<Case>,
        p: Parametres,
        minutesUtilisables: Long,
    ): Remplissage {
        val plusGrand = cases.maxOfOrNull { it.creneau.minutes } ?: 0L
        val nonPlacees =
            selection.duesBloquees
                .map {
                    NonPlacee(
                        it,
                        MotifNonPlacee.BLOQUEE_PAR_DEPENDANCE,
                    )
                }.toMutableList()
        var utilise = 0L

        for (t in selection.duesDebloquees + selection.optionnelles) {
            val place = choisirCase(t, cases, p, utilise, minutesUtilisables)
            if (place != null) {
                place.ajouter(t)
                utilise += t.dureeMinutes
            } else if (selection.dueAujourdhui(t)) {
                val tropLongue = plusGrand > 0 && t.dureeMinutes > plusGrand
                val motif = if (tropLongue) MotifNonPlacee.TROP_LONGUE else MotifNonPlacee.PLUS_DE_PLACE
                nonPlacees += NonPlacee(t, motif)
            }
        }
        return Remplissage(nonPlacees, utilise)
    }

    private fun choisirCase(
        t: Tache,
        cases: List<Case>,
        p: Parametres,
        utilise: Long,
        utilisable: Long,
    ): Case? {
        if (utilise + t.dureeMinutes > utilisable) return null
        val candidates = cases.filter { it.restantMin >= t.dureeMinutes }
        return if (t.energie == Energie.FAIBLE) {
            candidates.firstOrNull { it.debutCurseur.atZone(p.zone).toLocalTime() >= p.finDeMatinee }
                ?: candidates.firstOrNull()
        } else {
            candidates.firstOrNull()
        }
    }

    private fun proposer(nonPlacees: List<NonPlacee>): List<Proposition> =
        nonPlacees.mapNotNull { (t, motif) ->
            when {
                motif == MotifNonPlacee.BLOQUEE_PAR_DEPENDANCE -> null
                motif == MotifNonPlacee.TROP_LONGUE ->
                    Proposition(
                        t,
                        ActionProposee.DECOUPER,
                        "« ${t.titre} » est plus longue que tout créneau libre : découpez-la en étapes.",
                    )
                t.importance >= IMPORTANCE_CRITIQUE ->
                    Proposition(
                        t,
                        ActionProposee.DECIDER,
                        "« ${t.titre} » est importante et ne tient pas : déléguez-la ou libérez du temps.",
                    )
                t.importance <= IMPORTANCE_FAIBLE ->
                    Proposition(
                        t,
                        ActionProposee.DELEGUER_OU_SUPPRIMER,
                        "« ${t.titre} » a peu d'importance : déléguez-la ou supprimez-la.",
                    )
                else ->
                    Proposition(
                        t,
                        ActionProposee.REPORTER,
                        "« ${t.titre} » ne tient pas aujourd'hui : reportez-la à demain.",
                    )
            }
        }

    /** Quelles tâches sont candidates ce jour-là, dans quel ordre, avec quel score. */
    private class Selection(
        date: LocalDate,
        taches: List<Tache>,
        p: Parametres,
        maintenant: Instant,
    ) {
        private val jour = Creneaux.jourComplet(date, p.zone)
        private val horizon = jour.fin.plus(Duration.ofDays(JOURS_ANTICIPATION))
        private val parId = taches.associateBy { it.id }
        private val actives = taches.filter { !it.faite }
        private val dependants =
            actives.flatMap { t -> t.dependDe.map { it to t.id } }.groupBy({ it.first }, { it.second })

        val scores: Map<Long, Score> =
            actives.associate {
                it.id to ScorePriorite.calculer(it, maxOf(maintenant, jour.debut), dependants[it.id]?.size ?: 0)
            }

        private val ordre =
            compareByDescending<Tache> { scores.getValue(it.id).valeur }
                .thenBy { it.echeance ?: Instant.MAX }
                .thenBy { it.id }

        private val dues = actives.filter(::dueAujourdhui)
        val duesBloquees: List<Tache> = dues.filter(::bloquee).sortedWith(ordre)
        val duesDebloquees: List<Tache> = dues.filter { !bloquee(it) }.sortedWith(ordre)
        val optionnelles: List<Tache> = actives.filter { optionnelle(it) && !bloquee(it) }.sortedWith(ordre)

        fun dueAujourdhui(t: Tache): Boolean = t.echeance != null && t.echeance < jour.fin

        private fun bloquee(t: Tache): Boolean = t.dependDe.any { parId[it]?.faite == false }

        private fun optionnelle(t: Tache): Boolean {
            if (dueAujourdhui(t)) return false
            val echeance = t.echeance
            return if (echeance != null) echeance < horizon else t.importance >= IMPORTANCE_MIN_SANS_ECHEANCE
        }
    }

    /** Un créneau libre en cours de remplissage. */
    private class Case(
        val creneau: Creneau,
    ) {
        private var curseurMin: Long = 0
        private val taches = mutableListOf<Tache>()

        val restantMin: Long get() = creneau.minutes - curseurMin
        val debutCurseur: Instant get() = creneau.debut.plus(Duration.ofMinutes(curseurMin))

        fun ajouter(t: Tache) {
            taches += t
            curseurMin += t.dureeMinutes
        }

        /** Regroupe par catégorie (ordre de première apparition) puis enchaîne les tâches. */
        fun placements(scores: Map<Long, Score>): List<Placement> {
            var debut = creneau.debut
            return taches.groupBy { it.categorie }.values.flatten().map { t ->
                val fin = debut.plus(Duration.ofMinutes(t.dureeMinutes.toLong()))
                Placement(t, Creneau(debut, fin), scores.getValue(t.id).explication).also { debut = fin }
            }
        }

        fun reste(minimumMin: Int): Creneau? = Creneau(debutCurseur, creneau.fin).takeIf { it.minutes >= minimumMin }
    }
}
