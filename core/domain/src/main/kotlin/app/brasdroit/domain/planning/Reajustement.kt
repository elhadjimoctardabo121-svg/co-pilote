package app.brasdroit.domain.planning

import java.time.Instant

/** Ce qui change entre deux plans : on n'annonce que cela. */
sealed interface Changement {
    val tache: Tache

    data class Deplacee(
        override val tache: Tache,
        val ancienDebut: Instant,
        val nouveauDebut: Instant,
    ) : Changement

    data class Ajoutee(
        override val tache: Tache,
        val debut: Instant,
    ) : Changement

    data class Retiree(
        override val tache: Tache,
        val motif: MotifNonPlacee?,
    ) : Changement
}

object Reajustement {
    fun comparer(
        avant: Plan,
        apres: Plan,
    ): List<Changement> {
        val anciens = avant.placements.associateBy { it.tache.id }
        val nouveaux = apres.placements.associateBy { it.tache.id }
        val motifs = apres.nonPlacees.associate { it.tache.id to it.motif }
        val changements = mutableListOf<Changement>()

        for ((id, nouveau) in nouveaux) {
            val ancien = anciens[id]
            when {
                ancien == null -> changements += Changement.Ajoutee(nouveau.tache, nouveau.creneau.debut)
                ancien.creneau.debut != nouveau.creneau.debut ->
                    changements +=
                        Changement.Deplacee(nouveau.tache, ancien.creneau.debut, nouveau.creneau.debut)
            }
        }
        for ((id, ancien) in anciens) {
            if (id !in nouveaux) changements += Changement.Retiree(ancien.tache, motifs[id])
        }
        return changements.sortedWith(compareBy({ it.tache.id }))
    }

    /** Recalcule le plan et renvoie le nouveau plan avec la liste de ce qui a changé. */
    fun replanifier(
        avant: Plan,
        taches: List<Tache>,
        evenements: List<Evenement>,
        p: Parametres,
        maintenant: Instant,
    ): Pair<Plan, List<Changement>> {
        val apres = Planificateur.planifier(avant.date, taches, evenements, p, maintenant)
        return apres to comparer(avant, apres)
    }
}
