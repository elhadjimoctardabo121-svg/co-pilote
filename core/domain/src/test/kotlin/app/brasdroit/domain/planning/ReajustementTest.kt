package app.brasdroit.domain.planning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ReajustementTest {
    private fun plan(
        taches: List<Tache>,
        evenements: List<Evenement> = emptyList(),
    ) = Planificateur.planifier(JOUR, taches, evenements, PARAMS, MAINTENANT)

    @Test
    fun `un evenement qui deborde repousse la tache`() {
        val taches = listOf(dueAujourdhui(1, duree = 60))
        val avant = plan(taches)
        val (apres, changements) =
            Reajustement.replanifier(avant, taches, listOf(evt(1, h(7), h(9))), PARAMS, MAINTENANT)
        assertEquals(
            h(9),
            apres.placements
                .single()
                .creneau.debut,
        )
        assertEquals(listOf(Changement.Deplacee(taches[0], h(7), h(9))), changements)
    }

    @Test
    fun `rien ne change rien n'est annonce`() {
        val taches = listOf(dueAujourdhui(1), dueAujourdhui(2))
        assertTrue(Reajustement.comparer(plan(taches), plan(taches)).isEmpty())
    }

    @Test
    fun `une nouvelle tache est annoncee comme ajoutee`() {
        val a = dueAujourdhui(1, importance = 5)
        val b = dueAujourdhui(2, importance = 1)
        val changements = Reajustement.comparer(plan(listOf(a)), plan(listOf(a, b)))
        assertEquals(listOf(Changement.Ajoutee(b, h(7, 30))), changements)
    }

    @Test
    fun `une tache terminee disparait du plan`() {
        val a = dueAujourdhui(1)
        val changements = Reajustement.comparer(plan(listOf(a)), plan(listOf(a.copy(faite = true))))
        assertEquals(listOf(Changement.Retiree(a, null)), changements)
    }

    @Test
    fun `une tache urgente chasse une moins importante avec le motif`() {
        val a = dueAujourdhui(1, duree = 400, importance = 3)
        val b = dueAujourdhui(2, duree = 400, importance = 5)
        val changements = Reajustement.comparer(plan(listOf(a)), plan(listOf(a, b)))
        assertTrue(changements.contains(Changement.Retiree(a, MotifNonPlacee.PLUS_DE_PLACE)))
        assertTrue(changements.any { it is Changement.Ajoutee && it.tache.id == 2L })
    }

    @Test
    fun `seules les taches touchees sont annoncees`() {
        val a = dueAujourdhui(1, duree = 60, importance = 5)
        val b = dueAujourdhui(2, duree = 60, importance = 3)
        val avant = plan(listOf(a, b))
        val (_, changements) =
            Reajustement.replanifier(avant, listOf(a, b), listOf(evt(1, h(8), h(9))), PARAMS, MAINTENANT)
        assertEquals(listOf(Changement.Deplacee(b, h(8), h(9))), changements)
    }

    @Test
    fun `le replanning conserve la date du plan`() {
        val avant = plan(emptyList())
        val (apres, _) = Reajustement.replanifier(avant, emptyList(), emptyList(), PARAMS, MAINTENANT)
        assertEquals(JOUR, apres.date)
    }
}
