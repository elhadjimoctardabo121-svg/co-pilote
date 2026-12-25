package app.brasdroit.rappels

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TacheDeTest {
    @Test
    fun `seules les taches sans heure sont reconnues`() {
        assertEquals("12", tachePlacee("tache-12-1797686100-heure"))
        assertNull(tachePlacee("tache-due-12-1797686100-heure"))
        assertNull(tachePlacee("evt-3-1797686100-avant"))
        assertNull(tachePlacee("brief-2026-12-19"))
    }

    @Test
    fun `la tache d'un rappel est retrouvee`() {
        assertEquals(12L, tacheDe("tache-12-1797686100-heure"))
        assertEquals(7L, tacheDe("tache-due-7-1797686100-avant"))
        assertNull(tacheDe("evt-3-1797686100-heure"))
        assertNull(tacheDe("fin-3-1797686100"))
    }
}
