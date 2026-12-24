package app.brasdroit.domain.rappels

import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.PlageProtegee
import app.brasdroit.domain.planning.Tache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class InsistanceTest {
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
        id: Long,
        importance: Int,
        titre: String = "Tâche $id",
        echeance: Instant? = null,
        faite: Boolean = false,
    ) = Tache(id, titre, "Travail", 30, importance, h(8), echeance = echeance, faite = faite)

    @Test
    fun `les relances tombent entre le brief et le bilan`() {
        val c = Insistance.creneaux(jour, zone, regle, emptyList())
        assertEquals(listOf(h(12), h(14), h(16), h(18)), c)
    }

    @Test
    fun `jamais plus de quatre par jour`() {
        val serree = regle.copy(intervalleMinutes = 30)
        assertEquals(4, Insistance.creneaux(jour, zone, serree, emptyList()).size)
    }

    @Test
    fun `une plage protegee supprime la relance qui y tombe`() {
        val dejeuner = PlageProtegee("Déjeuner", LocalTime.of(11, 30), LocalTime.of(14, 30))
        val c = Insistance.creneaux(jour, zone, regle.copy(plages = listOf(dejeuner)), emptyList())
        assertEquals(listOf(h(16), h(18)), c)
    }

    @Test
    fun `une plage qui passe minuit est respectee`() {
        val nuit = PlageProtegee("Sommeil", LocalTime.of(17, 0), LocalTime.of(6, 0))
        val c = Insistance.creneaux(jour, zone, regle.copy(plages = listOf(nuit)), emptyList())
        assertEquals(listOf(h(12), h(14), h(16)), c)
    }

    @Test
    fun `pas de relance pendant un evenement`() {
        val reunion = Evenement(1, "Réunion", h(13, 30), h(14, 30))
        val c = Insistance.creneaux(jour, zone, regle, listOf(reunion))
        assertEquals(listOf(h(12), h(16), h(18)), c)
    }

    @Test
    fun `un evenement sur toute la journee ne bloque rien`() {
        val ferie = Evenement(1, "Férié", h(0), h(23, 59), toutLaJournee = true)
        assertEquals(4, Insistance.creneaux(jour, zone, regle, listOf(ferie)).size)
    }

    @Test
    fun `hors de la journee de travail rien n'est relance`() {
        val courte = regle.copy(debutJournee = LocalTime.of(13, 0), finJournee = LocalTime.of(17, 0))
        assertEquals(listOf(h(14), h(16)), Insistance.creneaux(jour, zone, courte, emptyList()))
    }

    @Test
    fun `seules les taches importantes ou pressantes sont relancees`() {
        val taches =
            listOf(
                tache(1, 2),
                tache(2, 4),
                tache(3, 3),
                tache(4, 3, echeance = h(15)),
                tache(5, 5, faite = true),
            )
        assertEquals(listOf(4L, 2L), Insistance.concernees(taches, h(11), zone).map { it.id })
    }

    @Test
    fun `la plus pressante passe en premier`() {
        val taches = listOf(tache(1, 5), tache(2, 4, echeance = h(14)))
        assertEquals(2L, Insistance.concernees(taches, h(11), zone).first().id)
    }

    @Test
    fun `une tache datee sans heure ne sonne jamais la veille au soir`() {
        // Cas réel du 24/12/2026 : à 13 h, tâche de demain 18 h (heure par défaut, aucune heure choisie).
        val demain =
            jour
                .plusDays(1)
                .atTime(18, 0)
                .atZone(zone)
                .toInstant()
        val r = Insistance.prochaines(h(13), zone, listOf(tache(1, 3, echeance = demain)), emptyList(), regle)
        assertTrue(r.isNotEmpty())
        assertTrue(r.all { it.quand.atZone(zone).toLocalDate() == jour.plusDays(1) })
        assertNull(Insistance.phrase("relance-2026-12-21-4-4", listOf(tache(1, 3, echeance = demain)), h(20), zone))
    }

    @Test
    fun `jour tranquille silence complet`() {
        val r = Insistance.prochaines(h(6), zone, listOf(tache(1, 2)), emptyList(), regle)
        assertTrue(r.isEmpty())
    }

    @Test
    fun `les relances passees ne sont pas reprogrammees`() {
        val r = Insistance.prochaines(h(13), zone, listOf(tache(1, 5)), emptyList(), regle)
        assertEquals(h(14), r.first().quand)
        assertTrue(r.all { it.type == TypeRappel.RELANCE })
        assertEquals("relance-2026-12-21-2-4", r.first().cle)
    }

    @Test
    fun `la cle porte le rang et le total`() {
        assertEquals(2 to 4, Insistance.lireCle("relance-2026-12-21-2-4"))
        assertNull(Insistance.lireCle("brief-2026-12-21"))
        assertNull(Insistance.lireCle("relance-2026-12-21-5-4"))
        assertNull(Insistance.lireCle("relance-2026-12-21-x-4"))
    }

    @Test
    fun `le ton monte puis la derniere relance propose de reporter`() {
        val taches = listOf(tache(1, 5, "Rapport"))
        val premiere = Insistance.phrase("relance-2026-12-21-1-4", taches, h(12), zone)
        val derniere = Insistance.phrase("relance-2026-12-21-4-4", taches, h(18), zone)
        assertTrue(premiere!!.startsWith("Rappel : la tâche « Rapport »"))
        assertTrue(derniere!!.contains("Dernière relance") && derniere.contains("reportez-la à demain"))
    }

    @Test
    fun `une tache faite entre temps ne declenche plus rien`() {
        val taches = listOf(tache(1, 5, faite = true))
        assertNull(Insistance.phrase("relance-2026-12-21-2-4", taches, h(14), zone))
    }

    @Test
    fun `l'echeance depassee ou proche est dite`() {
        val depassee = Insistance.phrase("relance-2026-12-21-1-4", listOf(tache(1, 5, echeance = h(9))), h(12), zone)
        val proche = Insistance.phrase("relance-2026-12-21-1-4", listOf(tache(1, 5, echeance = h(17))), h(12), zone)
        assertTrue(depassee!!.contains("L'échéance est dépassée."))
        assertTrue(proche!!.contains("Échéance à 17:00."))
    }

    @Test
    fun `les autres taches sont comptees sans etre toutes lues`() {
        val taches = listOf(tache(1, 5, "A"), tache(2, 5, "B"), tache(3, 4, "C"))
        val p = Insistance.phrase("relance-2026-12-21-2-4", taches, h(14), zone)
        assertNotNull(p)
        assertTrue(p!!.endsWith("2 autres tâches importantes attendent aussi."))
        assertTrue(!p.contains("« B »") && !p.contains("« C »"))
    }
}
