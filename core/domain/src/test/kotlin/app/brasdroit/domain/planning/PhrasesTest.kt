package app.brasdroit.domain.planning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PhrasesTest {
    private fun rebours(
        maintenant: java.time.Instant,
        debut: java.time.Instant = h(7),
        fin: java.time.Instant = h(8),
    ) = Phrases.compteARebours(maintenant, debut, fin, DAKAR)

    @Test
    fun `dans 25 minutes`() = assertEquals("dans 25 min", rebours(h(6, 35)))

    @Test
    fun `dans une heure et demie`() = assertEquals("dans 1 h 30", rebours(h(5, 30)))

    @Test
    fun `dans deux heures pile`() = assertEquals("dans 2 h", rebours(h(5)))

    @Test
    fun `les secondes sont arrondies a la minute superieure`() =
        assertEquals("dans 1 min", Phrases.compteARebours(h(6, 59).plusSeconds(30), h(7), h(8), DAKAR))

    @Test
    fun `evenement en cours`() = assertEquals("en cours, fin à 08:00", rebours(h(7, 30)))

    @Test
    fun `evenement termine`() = assertEquals("terminé", rebours(h(8)))

    @Test
    fun `echeance absente`() = assertEquals("Sans échéance", Phrases.echeance(null, h(10), DAKAR))

    @Test
    fun `echeance aujourd'hui et demain`() {
        assertEquals("Aujourd'hui à 18:00", Phrases.echeance(h(18), h(10), DAKAR))
        assertEquals("Demain à 18:00", Phrases.echeance(h(18, date = JOUR.plusDays(1)), h(10), DAKAR))
    }

    @Test
    fun `echeance plus lointaine`() {
        assertEquals("24 déc. à 18:00", Phrases.echeance(h(18, date = JOUR.plusDays(3)), h(10), DAKAR))
    }

    @Test
    fun `echeance depassee`() {
        assertTrue(Phrases.echeance(h(9), h(10), DAKAR).startsWith("En retard"))
    }

    @Test
    fun `chaque motif de non placement a une phrase`() {
        MotifNonPlacee.entries.forEach { assertTrue(it.name, Phrases.motif(it).isNotBlank()) }
        assertEquals("plus de place aujourd'hui", Phrases.motif(MotifNonPlacee.PLUS_DE_PLACE))
    }
}
