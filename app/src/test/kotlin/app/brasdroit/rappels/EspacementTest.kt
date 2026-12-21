package app.brasdroit.rappels

import app.brasdroit.domain.rappels.Rappel
import app.brasdroit.domain.rappels.TypeRappel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Duration
import java.time.Instant

class EspacementTest {
    private val t0 = Instant.parse("2026-12-19T13:00:00Z")
    private val demiHeure = Duration.ofMinutes(30)

    private fun heure(
        id: Long,
        quand: Instant,
    ) = Rappel(quand, TypeRappel.A_LHEURE, "Tâche $id", "tache-$id-${quand.epochSecond}-heure")

    @Test
    fun `seules les taches placees sont reconnues`() {
        assertEquals("12", tachePlacee("tache-12-1797686100-heure"))
        assertNull(tachePlacee("tache-due-12-1797686100-heure"))
        assertNull(tachePlacee("evt-3-1797686100-avant"))
        assertNull(tachePlacee("brief-2026-12-19"))
    }

    @Test
    fun `une tache annoncee revient trente minutes apres`() {
        val glissee = heure(4, t0.plusSeconds(300))
        val avant = Rappel(t0, TypeRappel.ANTICIPE, "Tâche 4", "tache-4-${t0.epochSecond}-avant", 15)
        val r = espacerTaches(listOf(avant, glissee), mapOf("4" to t0), demiHeure)
        assertEquals(1, r.size)
        assertEquals(t0.plus(demiHeure), r[0].quand)
        assertEquals(TypeRappel.A_LHEURE, r[0].type)
    }

    @Test
    fun `une tache jamais annoncee ou un evenement ne bougent pas`() {
        val tache = heure(5, t0.plusSeconds(300))
        val evt = Rappel(t0.plusSeconds(60), TypeRappel.A_LHEURE, "Cours", "evt-1-${t0.epochSecond}-heure")
        assertEquals(listOf(evt, tache), espacerTaches(listOf(tache, evt), mapOf("4" to t0), demiHeure))
    }

    @Test
    fun `apres l'intervalle la tache garde son heure`() {
        val tard = heure(4, t0.plus(Duration.ofMinutes(45)))
        assertEquals(listOf(tard), espacerTaches(listOf(tard), mapOf("4" to t0), demiHeure))
    }
}

class TacheDeTest {
    @Test
    fun `la tache d'un rappel est retrouvee`() {
        assertEquals(12L, tacheDe("tache-12-1797686100-heure"))
        assertEquals(7L, tacheDe("tache-due-7-1797686100-avant"))
        assertNull(tacheDe("evt-3-1797686100-heure"))
        assertNull(tacheDe("fin-3-1797686100"))
    }
}
