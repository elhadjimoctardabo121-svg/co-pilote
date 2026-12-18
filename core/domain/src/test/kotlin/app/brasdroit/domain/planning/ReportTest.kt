package app.brasdroit.domain.planning

import org.junit.Assert.assertEquals
import org.junit.Test

class ReportTest {
    @Test
    fun `sans echeance la tache passe a demain 18 h`() {
        assertEquals(h(18, date = JOUR.plusDays(1)), Report.nouvelleEcheance(null, h(10), DAKAR))
    }

    @Test
    fun `l'echeance garde son heure et passe a demain`() {
        val r = Report.nouvelleEcheance(h(14, 30), h(10), DAKAR)
        assertEquals(h(14, 30, date = JOUR.plusDays(1)), r)
    }

    @Test
    fun `une tache en retard est ramenee a demain et non a aujourd'hui`() {
        val r = Report.nouvelleEcheance(h(9, date = JOUR.minusDays(2)), h(10), DAKAR)
        assertEquals(h(9, date = JOUR.plusDays(1)), r)
    }

    @Test
    fun `tard le soir demain reste le jour suivant la date locale`() {
        val r = Report.nouvelleEcheance(null, h(23, 30, zone = PARIS), PARIS)
        assertEquals(h(18, date = JOUR.plusDays(1), zone = PARIS), r)
    }
}
