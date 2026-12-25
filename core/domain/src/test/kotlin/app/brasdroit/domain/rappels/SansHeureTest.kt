package app.brasdroit.domain.rappels

import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.PlageProtegee
import app.brasdroit.domain.planning.Tache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** « Les tâches sans heure fixe doivent être annoncées toutes les 30 minutes jusqu'à leur prise en charge. » */
class SansHeureTest {
    private val zone = ZoneId.of("Africa/Dakar")
    private val jour = LocalDate.of(2026, 12, 21)
    private val regle =
        RegleRelances(
            120,
            LocalTime.of(10, 0),
            LocalTime.of(20, 0),
            LocalTime.of(7, 0),
            LocalTime.of(21, 0),
            emptyList(),
        )

    private fun h(
        heure: Int,
        minute: Int = 0,
        j: LocalDate = jour,
    ): Instant = j.atTime(heure, minute).atZone(zone).toInstant()

    private fun tache(
        id: Long = 1,
        creeLe: Instant = h(8),
        importance: Int = 3,
    ) = Tache(id, "Tâche $id", "Travail", 30, importance, creeLe)

    private fun prochain(
        maintenant: Instant,
        taches: List<Tache>,
        evenements: List<Evenement> = emptyList(),
        regle: RegleRelances = this.regle,
    ): Map<Long, Instant> =
        SansHeure.prochains(maintenant, zone, taches, evenements, regle).associate {
            it.cle.split('-')[1].toLong() to it.quand
        }

    @Test
    fun `une tache sans date sonne toutes les 30 minutes, quelle que soit son importance`() {
        for (importance in 1..5) {
            val t = listOf(tache(importance = importance))
            val heures = generateSequence(h(8)) { prochain(it, t).getValue(1) }.drop(1).take(4).toList()
            assertEquals(listOf(h(8, 30), h(9), h(9, 30), h(10)), heures)
        }
    }

    @Test
    fun `les autres taches et les recalculs ne la repoussent jamais`() {
        val autres = (2L..6L).map { tache(it, importance = 5).copy(echeance = h(18), rappelMinutes = 60) }
        val toutes = autres + tache()
        // Recalcul chaque minute, comme quand on ouvre l'application ou que l'agenda change : l'heure ne bouge pas.
        for (minute in 0..29) assertEquals(h(8, 30), prochain(h(8, minute), toutes)[1])
        assertEquals(setOf(1L), prochain(h(8), toutes).keys)
    }

    @Test
    fun `jamais la nuit, ni pendant un rendez-vous ou une plage protegee`() {
        val demain = jour.plusDays(1)
        assertEquals(h(7, j = demain), prochain(h(20, 45), listOf(tache()))[1])
        val cours = Evenement(1, "Cours", h(8, 30), h(9, 30))
        assertEquals(h(9, 30), prochain(h(8), listOf(tache()), listOf(cours))[1])
        val ferie = Evenement(2, "Férié", h(0), h(23), toutLaJournee = true)
        assertEquals(h(8, 30), prochain(h(8), listOf(tache()), listOf(ferie))[1])
        val pause = regle.copy(plages = listOf(PlageProtegee("Déjeuner", LocalTime.of(13, 0), LocalTime.of(14, 0))))
        assertEquals(h(14), prochain(h(12, 45), listOf(tache()), regle = pause)[1])
    }

    @Test
    fun `une tache faite, a heure fixee, sans rappel ou en attente d'une autre ne sonne pas`() {
        val faite = tache(1).copy(faite = true)
        val fixee = tache(2).copy(echeance = h(18), rappelMinutes = 60)
        val muette = tache(3).copy(echeance = h(18), rappelMinutes = Rappels.AUCUN_RAPPEL)
        val bloquee = tache(4).copy(dependDe = setOf(2))
        val debloquee = tache(5).copy(dependDe = setOf(1, 99))
        assertEquals(setOf(5L), prochain(h(8), listOf(faite, fixee, muette, bloquee, debloquee)).keys)
    }

    @Test
    fun `une tache datee sans heure attend son jour`() {
        val demain = jour.plusDays(1)
        val t = tache().copy(echeance = h(23, 59, j = demain))
        assertEquals(h(7, j = demain), prochain(h(9), listOf(t))[1])
        assertTrue(prochain(h(9), listOf(t.copy(echeance = h(23, 59, j = jour.plusDays(5))))).isEmpty())
    }
}
