package app.brasdroit.domain.planning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ScorePrioriteTest {
    private fun score(
        t: Tache,
        dependants: Int = 0,
    ) = ScorePriorite.calculer(t, MAINTENANT, dependants)

    @Test
    fun `une tache en retard a l'urgence maximale`() {
        val s = score(tache(1, echeance = h(5)))
        assertEquals(1.0, s.urgence, 1e-9)
        assertTrue(s.explication.contains("En retard"))
    }

    @Test
    fun `echeance dans 3 heures`() {
        assertEquals(0.9, score(tache(1, echeance = h(9))).urgence, 1e-9)
    }

    @Test
    fun `echeance dans 30 heures`() {
        assertEquals(0.7, score(tache(1, echeance = h(12, date = JOUR.plusDays(1)))).urgence, 1e-9)
    }

    @Test
    fun `echeance lointaine et absence d'echeance`() {
        assertEquals(0.1, score(tache(1, echeance = h(10, date = JOUR.plusDays(10)))).urgence, 1e-9)
        assertEquals(0.05, score(tache(1)).urgence, 1e-9)
    }

    @Test
    fun `valeur exacte pour une tache simple`() {
        val t = tache(1, importance = 3, creeLe = MAINTENANT)
        assertEquals(0.2, score(t).valeur, 1e-9)
    }

    @Test
    fun `l'importance fait monter le score`() {
        assertTrue(score(tache(1, importance = 5)).valeur > score(tache(2, importance = 1)).valeur)
    }

    @Test
    fun `a importance egale la plus urgente passe devant`() {
        val proche = tache(1, echeance = h(12))
        val loin = tache(2, echeance = h(12, date = JOUR.plusDays(5)))
        assertTrue(score(proche).valeur > score(loin).valeur)
    }

    @Test
    fun `le risque est plafonne a 1 quand la duree depasse le temps utilisable`() {
        val s = score(tache(1, duree = 120, echeance = h(9)))
        assertEquals(1.0, s.risque, 1e-9)
    }

    @Test
    fun `le risque est faible pour une courte tache lointaine`() {
        val s = score(tache(1, duree = 30, echeance = h(10, date = JOUR.plusDays(10))))
        assertTrue(s.risque < 0.05)
    }

    @Test
    fun `l'anciennete est plafonnee a 14 jours`() {
        assertEquals(1.0, score(tache(1, creeLe = h(6, date = JOUR.minusDays(20)))).anciennete, 1e-9)
        assertEquals(0.0, score(tache(2, creeLe = MAINTENANT)).anciennete, 1e-9)
    }

    @Test
    fun `chaque tache debloquee ajoute 0,05 avec un plafond de 0,10`() {
        val t = tache(1, creeLe = MAINTENANT)
        val base = score(t).valeur
        assertEquals(0.05, score(t, dependants = 1).valeur - base, 1e-9)
        assertEquals(0.10, score(t, dependants = 5).valeur - base, 1e-9)
    }

    @Test
    fun `l'explication cite l'importance, l'attente et les dependances`() {
        val s = score(tache(1, importance = 4, creeLe = h(6, date = JOUR.minusDays(5))), dependants = 2)
        assertTrue(s.explication.contains("importance 4/5"))
        assertTrue(s.explication.contains("en attente depuis 5 j"))
        assertTrue(s.explication.contains("débloque 2 tâche(s)"))
    }
}
