package app.brasdroit.domain.voix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class EnregistreurTest {
    private val auj = LocalDate.of(2026, 12, 21)

    @Test
    fun `l'agenda nomme est retenu et retire du titre`() {
        val b = Brouillons.pourAgenda("réunion avec le proviseur demain à 10 h dans l'agenda travail", auj, auj)
        assertEquals("travail", b.agenda)
        assertEquals(TypeActivite.RENDEZ_VOUS, b.type)
        assertEquals(auj.plusDays(1), b.date)
        assertEquals(LocalTime.of(10, 0), b.heure)
        assertEquals(false, b.titre.contains("agenda"))
    }

    @Test
    fun `une tache dictee devient un evenement de l'agenda`() {
        val b = Brouillons.pourAgenda("appeler le maçon demain à 15 h", auj, auj)
        assertEquals(TypeActivite.RENDEZ_VOUS, b.type)
        assertNull(b.agenda)
        assertEquals(LocalTime.of(15, 0), b.heure)
    }
}
