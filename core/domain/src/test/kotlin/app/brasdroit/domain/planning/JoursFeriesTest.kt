package app.brasdroit.domain.planning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.temporal.ChronoUnit

class JoursFeriesTest {
    private fun ferie(
        annee: Int,
        nom: String,
    ) = JoursFeries.pour(annee).first { it.nom == nom }

    @Test
    fun `paques et les jours qui en dependent`() {
        assertEquals(LocalDate.of(2026, 4, 5), JoursFeries.paques(2026))
        assertEquals(LocalDate.of(2027, 3, 28), JoursFeries.paques(2027))
        assertEquals(LocalDate.of(2026, 4, 6), ferie(2026, "Lundi de Pâques").date)
        assertEquals(LocalDate.of(2026, 5, 14), ferie(2026, "Ascension").date)
        assertEquals(LocalDate.of(2026, 5, 25), ferie(2026, "Lundi de Pentecôte").date)
    }

    @Test
    fun `dates fixes`() {
        assertEquals(LocalDate.of(2026, 4, 4), ferie(2026, "Fête de l'Indépendance").date)
        assertEquals(LocalDate.of(2026, 12, 25), ferie(2026, "Noël").date)
        assertFalse(ferie(2026, "Noël").prevue)
        assertEquals("Noël (férié)", ferie(2026, "Noël").titre)
    }

    @Test
    fun `les fetes musulmanes sont prevues et proches des dates publiees pour 2026`() {
        // Dates publiées pour le Sénégal en 2026 : Korité 21/03, Tabaski 27/05, Tamkharit 26/06,
        // Magal 02/08, Maouloud 25/08.
        val publiees =
            mapOf(
                "Korité" to LocalDate.of(2026, 3, 21),
                "Tabaski" to LocalDate.of(2026, 5, 27),
                "Tamkharit" to LocalDate.of(2026, 6, 26),
                "Grand Magal de Touba" to LocalDate.of(2026, 8, 2),
                "Maouloud" to LocalDate.of(2026, 8, 25),
            )
        publiees.forEach { (nom, attendue) ->
            val f = ferie(2026, nom)
            val ecart = kotlin.math.abs(ChronoUnit.DAYS.between(f.date, attendue))
            assertTrue("$nom : calculé ${f.date}, publié $attendue", ecart <= 1)
            assertTrue(f.prevue)
            assertTrue(f.titre.endsWith("(férié, date prévue)"))
        }
    }

    @Test
    fun `chaque fete musulmane tombe une fois par an et la liste est triee`() {
        (2025..2028).forEach { an ->
            val liste = JoursFeries.pour(an)
            assertEquals(liste.sortedBy { it.date }, liste)
            listOf("Korité", "Tabaski", "Tamkharit", "Maouloud", "Grand Magal de Touba").forEach { nom ->
                assertEquals("$nom $an", 1, liste.count { it.nom == nom })
            }
            assertTrue(liste.all { it.date.year == an })
        }
    }

    @Test
    fun `les fetes non feriees le disent`() {
        val ramadan = ferie(2026, "Début du Ramadan")
        assertFalse(ramadan.ferie)
        assertEquals("Début du Ramadan (date prévue)", ramadan.titre)
    }

    @Test
    fun `du jour`() {
        assertEquals(listOf("Nouvel An"), JoursFeries.du(LocalDate.of(2027, 1, 1)).map { it.nom })
        assertTrue(JoursFeries.du(LocalDate.of(2026, 7, 14)).isEmpty())
    }
}
