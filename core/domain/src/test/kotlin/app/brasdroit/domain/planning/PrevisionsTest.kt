package app.brasdroit.domain.planning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PrevisionsTest {
    private fun prevoir(
        taches: List<Tache>,
        evenements: List<Evenement> = emptyList(),
        maintenant: java.time.Instant = MAINTENANT,
    ) = Previsions7Jours.calculer(JOUR, taches, evenements, PARAMS, maintenant)

    private fun jour(n: Long) = JOUR.plusDays(n)

    @Test
    fun `sept jours consecutifs a partir de la date de debut`() {
        val r = prevoir(emptyList())
        assertEquals((0L..6L).map(::jour), r.jours.map { it.date })
        assertTrue(r.jours.all { it.minutesUtilisables == 714L })
    }

    @Test
    fun `une echeance est comptee le jour qui la porte`() {
        val r = prevoir(listOf(tache(1, duree = 90, echeance = h(10, date = jour(2)))))
        assertEquals(90, r.jours[2].minutesDues)
        assertEquals(1, r.jours[2].nbEcheances)
        assertEquals(0, r.jours[1].minutesDues)
    }

    @Test
    fun `le retard est compte sur le premier jour et mesure`() {
        val r = prevoir(listOf(tache(1, duree = 60, echeance = h(5, date = jour(-3)))))
        assertEquals(60, r.jours[0].minutesDues)
        assertEquals(1, r.nbEnRetard)
        assertEquals(3, r.retardMaxJours)
    }

    @Test
    fun `un jour presque plein est critique`() {
        val r = prevoir(listOf(tache(1, duree = 700, echeance = h(10, date = jour(1)))))
        assertEquals(listOf(jour(1)), r.joursCritiques)
    }

    @Test
    fun `un jour leger n'est pas critique`() {
        val r = prevoir(listOf(tache(1, duree = 120, echeance = h(10, date = jour(1)))))
        assertTrue(r.joursCritiques.isEmpty())
    }

    @Test
    fun `trois echeances le meme jour sont regroupees`() {
        val taches = (1L..3L).map { tache(it, echeance = h(8 + it.toInt(), date = jour(4))) }
        assertEquals(listOf(jour(4)), prevoir(taches).joursEcheancesRegroupees)
    }

    @Test
    fun `une tache faite est ignoree`() {
        val r = prevoir(listOf(tache(1, echeance = h(10, date = jour(1)), faite = true)))
        assertTrue(r.jours.all { it.minutesDues == 0L })
        assertEquals(0, r.nbEnRetard)
    }

    @Test
    fun `un jour sans temps libre avec des echeances est critique`() {
        val bloque = evt(1, h(7, date = jour(2)), h(21, date = jour(2)))
        val r = prevoir(listOf(tache(1, echeance = h(10, date = jour(2)))), listOf(bloque))
        assertEquals(0, r.jours[2].minutesUtilisables)
        assertEquals(listOf(jour(2)), r.joursCritiques)
    }

    @Test
    fun `une echeance au-dela de la semaine est ignoree`() {
        val r = prevoir(listOf(tache(1, echeance = h(10, date = jour(10)))))
        assertTrue(r.jours.all { it.minutesDues == 0L })
    }

    @Test
    fun `le jour en cours tient compte de l'heure qu'il est`() {
        val r = prevoir(emptyList(), maintenant = h(10, 2))
        assertEquals(556, r.jours[0].minutesUtilisables)
        assertEquals(714, r.jours[1].minutesUtilisables)
    }
}
