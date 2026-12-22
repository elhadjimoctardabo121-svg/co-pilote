package app.brasdroit.domain.voix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test
    fun `il manque le jour et l'heure, on les demande puis on complete`() {
        val b = Brouillons.pourAgenda("réunion avec le proviseur", auj, auj)
        assertEquals(listOf(Manque.JOUR, Manque.HEURE), Brouillons.manques(b))
        val avecJour = Brouillons.completer(b, Manque.JOUR, "jeudi", auj)
        assertEquals(LocalDate.of(2026, 12, 24), avecJour.date)
        val complet = Brouillons.completer(avecJour, Manque.HEURE, "à 15 h 30", auj)
        assertEquals(LocalTime.of(15, 30), complet.heure)
        assertEquals(emptyList<Manque>(), Brouillons.manques(complet))
    }

    @Test
    fun `une phrase complete ne pose aucune question`() {
        val b = Brouillons.pourAgenda("réunion RH demain à 10 h", auj, auj)
        assertEquals(emptyList<Manque>(), Brouillons.manques(b))
    }

    @Test
    fun `phrases telles que les ecrit la reconnaissance d'Android`() {
        val cas =
            mapOf(
                "Réunion avec le proviseur jeudi à 10h" to java.time.LocalTime.of(10, 0),
                "rendez-vous chez le dentiste demain à 15h30" to java.time.LocalTime.of(15, 30),
                "réunion demain à 10:00" to java.time.LocalTime.of(10, 0),
                "réunion demain à dix heures" to java.time.LocalTime.of(10, 0),
                "Conseil de classe demain à 17 heures" to java.time.LocalTime.of(17, 0),
                "rendez-vous banque lundi prochain à 9 h 30" to java.time.LocalTime.of(9, 30),
            )
        cas.forEach { (phrase, heure) ->
            val b = Brouillons.pourAgenda(phrase, auj, auj)
            assertEquals(phrase, heure, b.heure)
            assertTrue(phrase, Brouillons.manques(b).isEmpty())
        }
    }
}
