package app.brasdroit.domain.voix

import app.brasdroit.domain.planning.DAKAR
import app.brasdroit.domain.planning.JOUR
import app.brasdroit.domain.planning.PARAMS
import app.brasdroit.domain.planning.Plan
import app.brasdroit.domain.planning.Planificateur
import app.brasdroit.domain.planning.dueAujourdhui
import app.brasdroit.domain.planning.evt
import app.brasdroit.domain.planning.h
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class BriefTest {
    private fun plan(
        taches: List<app.brasdroit.domain.planning.Tache> = emptyList(),
        evenements: List<app.brasdroit.domain.planning.Evenement> = emptyList(),
    ): Plan = Planificateur.planifier(JOUR, taches, evenements, PARAMS, h(6))

    @Test
    fun `duree parlee`() {
        assertEquals("45 minutes", Brief.dureeParlee(45))
        assertEquals("1 heure", Brief.dureeParlee(60))
        assertEquals("2 heures 30", Brief.dureeParlee(150))
    }

    @Test
    fun `journee vide ne promet rien`() {
        assertEquals("Bonjour. Rien de prévu aujourd'hui.", Brief.matin(plan(), DAKAR))
    }

    @Test
    fun `matin cite le premier rendez-vous et les conflits`() {
        val p = plan(evenements = listOf(evt(1, h(10), h(11)), evt(2, h(10, 30), h(11, 30))))
        val texte = Brief.matin(p, DAKAR)
        assertTrue(texte, "Premier rendez-vous : Événement 1 à 10:00." in texte)
        assertTrue(texte, "2 événements" in texte)
        assertTrue(texte, "1 conflit dans" in texte)
    }

    @Test
    fun `quoi maintenant pendant un evenement`() {
        val p = plan(evenements = listOf(evt(1, h(10), h(11))))
        assertEquals(
            "Vous êtes sur : Événement 1, jusqu'à 11:00.",
            Brief.quoiMaintenant(p, h(10, 30), DAKAR),
        )
    }

    @Test
    fun `quoi maintenant annonce la suite`() {
        val p = plan(evenements = listOf(evt(1, h(14), h(15))))
        assertEquals(
            "Ensuite : l'événement Événement 1, à 14:00.",
            Brief.quoiMaintenant(p, h(12), DAKAR),
        )
    }

    @Test
    fun `quoi maintenant sans rien apres`() {
        val p = plan(evenements = listOf(evt(1, h(8), h(9))))
        assertEquals("Plus rien de prévu pour le reste de la journée.", Brief.quoiMaintenant(p, h(12), DAKAR))
    }

    @Test
    fun `quoi maintenant propose une tache placee`() {
        val p = plan(taches = listOf(dueAujourdhui(1, duree = 60)))
        val texte = Brief.quoiMaintenant(p, h(6), DAKAR)
        assertTrue(texte, texte.startsWith("Ensuite : la tâche Tâche 1, à "))
    }

    @Test
    fun `bilan sans reste`() {
        assertEquals("2 tâches terminées aujourd'hui. Il ne reste rien d'urgent.", Brief.bilan(2, emptyList()))
        assertEquals("Aucune tâche terminée aujourd'hui. Il ne reste rien d'urgent.", Brief.bilan(0, emptyList()))
    }

    @Test
    fun `bilan avec reste borne la liste citee`() {
        val reste = (1L..5L).map { dueAujourdhui(it) }
        val texte = Brief.bilan(1, reste)
        assertTrue(texte, "Il reste 5 : Tâche 1, Tâche 2, Tâche 3 et 2 autre(s)." in texte)
    }

    @Test
    fun `le premier rendez-vous est un evenement, jamais une tache`() {
        val p = plan(taches = listOf(dueAujourdhui(1, duree = 30)), evenements = listOf(evt(1, h(14), h(15))))
        val texte = Brief.matin(p, DAKAR)
        assertTrue(texte, "Premier rendez-vous : Événement 1 à 14:00." in texte)
    }
}
