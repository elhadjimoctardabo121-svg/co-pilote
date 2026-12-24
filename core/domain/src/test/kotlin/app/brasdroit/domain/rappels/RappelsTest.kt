package app.brasdroit.domain.rappels

import app.brasdroit.domain.planning.Creneau
import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Placement
import app.brasdroit.domain.planning.Tache
import app.brasdroit.domain.voix.AnalyseurCommande
import app.brasdroit.domain.voix.Commande
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class RappelsTest {
    private val zone = ZoneId.of("Africa/Dakar")
    private val jour = LocalDate.of(2026, 12, 21)

    private fun h(
        heure: Int,
        minute: Int = 0,
        j: LocalDate = jour,
    ): Instant = j.atTime(heure, minute).atZone(zone).toInstant()

    private fun evt(
        id: Long,
        debut: Instant,
        titre: String = "Réunion",
    ) = Evenement(id, titre, debut, debut.plusSeconds(3600))

    @Test
    fun `brief et bilan viennent aux heures fixees`() {
        val r = Rappels.prochains(h(6), zone, emptyList(), emptyList())
        assertEquals(h(10), r.first { it.type == TypeRappel.BRIEF }.quand)
        assertEquals(h(20), r.first { it.type == TypeRappel.BILAN }.quand)
    }

    @Test
    fun `apres 10h le brief est pour demain`() {
        val r = Rappels.prochains(h(11), zone, emptyList(), emptyList())
        assertEquals(h(10, j = jour.plusDays(1)), r.first { it.type == TypeRappel.BRIEF }.quand)
        assertEquals(h(20), r.first { it.type == TypeRappel.BILAN }.quand)
    }

    @Test
    fun `un evenement est rappele 1 h avant puis toutes les 30 minutes jusqu'a l'heure`() {
        val r = Rappels.prochains(h(6), zone, listOf(evt(1, h(14))), emptyList())
        val e = r.filter { it.titre == "Réunion" }
        assertEquals(listOf(h(13), h(13, 30), h(14)), e.map { it.quand })
        assertEquals(listOf(TypeRappel.ANTICIPE, TypeRappel.ANTICIPE, TypeRappel.A_LHEURE), e.map { it.type })
        assertEquals(listOf(60L, 30L, null), e.map { it.avanceMinutes })
    }

    @Test
    fun `un rappel deja passe n'est pas reprogramme`() {
        val r = Rappels.prochains(h(13, 45), zone, listOf(evt(1, h(14))), emptyList())
        assertEquals(listOf(TypeRappel.A_LHEURE), r.filter { it.titre == "Réunion" }.map { it.type })
    }

    @Test
    fun `un evenement termine ne produit rien`() {
        val r = Rappels.prochains(h(15), zone, listOf(evt(1, h(14))), emptyList())
        assertTrue(r.none { it.titre == "Réunion" })
    }

    @Test
    fun `les evenements de toute la journee n'ont pas de rappel`() {
        val tout = Evenement(2, "Férié", h(0), h(0).plusSeconds(86_400), toutLaJournee = true)
        val r = Rappels.prochains(h(6), zone, listOf(tout), emptyList())
        assertTrue(r.none { it.titre == "Férié" })
    }

    @Test
    fun `une tache placee est rappelee comme un evenement`() {
        val t = Tache(7, "Corriger les copies", "Travail", 60, 3, h(5))
        val p = Placement(t, Creneau(h(16), h(17)), "raison")
        val r = Rappels.prochains(h(6), zone, emptyList(), listOf(p))
        assertEquals(listOf(h(15, 30), h(16)), r.filter { it.titre == "Corriger les copies" }.map { it.quand })
    }

    @Test
    fun `une tache a heure fixee n'a que ses propres rappels, jamais les jours d'avant`() {
        // Le 28 à 10 h, urgente, rappel 2 h avant : placée aujourd'hui par le planificateur, elle ne doit rien sonner.
        val le28 = LocalDate.of(2026, 12, 28)
        val t = Tache(9, "Dossier", "Travail", 30, 5, h(5), echeance = h(10, j = le28), rappelMinutes = 120)
        val p = Placement(t, Creneau(h(16), h(16, 30)), "raison")
        val r = Rappels.prochains(h(6), zone, emptyList(), listOf(p), taches = listOf(t))
        assertEquals(emptyList<Instant>(), r.filter { it.titre == "Dossier" }.map { it.quand })
        // La veille, ils sont déjà programmés, mais rien ne sonne avant 8 h le 28 (2 h avant).
        val veille = Rappels.prochains(h(9, j = le28.minusDays(1)), zone, emptyList(), emptyList(), taches = listOf(t))
        assertTrue(veille.filter { it.titre == "Dossier" }.all { !it.quand.isBefore(h(8, j = le28)) })
        val jourJ = Rappels.prochains(h(7, j = le28), zone, emptyList(), emptyList(), taches = listOf(t))
        assertEquals(
            listOf(h(8, j = le28), h(8, 30, j = le28), h(9, j = le28), h(9, 30, j = le28), h(10, j = le28)),
            jourJ.filter { it.titre == "Dossier" }.map { it.quand },
        )
    }

    @Test
    fun `chaque avance est respectee a la minute, et « Non » ne sonne jamais`() {
        for (importance in 1..5) {
            for (avance in listOf(120, 90, 60, 30, 15, 0)) {
                val t = Tache(9, "Dossier", "Travail", 30, importance, h(5), echeance = h(18), rappelMinutes = avance)
                val q = Rappels.prochains(h(6), zone, emptyList(), emptyList(), taches = listOf(t))
                assertEquals(h(18).minusSeconds(avance * 60L), q.first { it.titre == "Dossier" }.quand)
                assertEquals(h(18), q.last { it.titre == "Dossier" }.quand)
            }
            val non = Tache(9, "Dossier", "Travail", 30, importance, h(5), echeance = h(18), rappelMinutes = -1)
            val place = Placement(non, Creneau(h(9), h(9, 30)), "raison")
            val q = Rappels.prochains(h(6), zone, emptyList(), listOf(place), taches = listOf(non))
            assertTrue(q.none { it.titre == "Dossier" })
            assertTrue(Insistance.concernees(listOf(non), h(12), zone).isEmpty())
            assertTrue(Insistance.concernees(listOf(non), h(20), zone).isEmpty())
        }
    }

    @Test
    fun `une tache dictee garde un rappel conforme a ce qui est dit`() {
        fun rappel(phrase: String) = (AnalyseurCommande.analyser(phrase) as Commande.AjouterTache).rappelRetenu
        assertEquals(0, rappel("rappelle-moi dans 2 heures de relancer le client"))
        assertEquals(null, rappel("ajoute ranger le bureau"))
    }

    @Test
    fun `une tache datee sans heure n'est annoncee que le jour meme`() {
        val demain = jour.plusDays(1)
        val t = Tache(8, "Courrier", "Travail", 30, 3, h(5), echeance = h(23, 59, j = demain))
        val aujourdhui = Placement(t, Creneau(h(16), h(16, 30)), "raison")
        val leJour = Placement(t, Creneau(h(9, j = demain), h(9, 30, j = demain)), "raison")
        val r = Rappels.prochains(h(6), zone, emptyList(), listOf(aujourdhui, leJour))
        assertEquals(
            listOf(h(8, 30, j = demain), h(9, j = demain)),
            r.filter { it.titre == "Courrier" }.map { it.quand },
        )
    }

    @Test
    fun `la liste est triee et les cles sont uniques et stables`() {
        val evts = listOf(evt(1, h(14)), evt(2, h(9), "Cours"))
        val a = Rappels.prochains(h(6), zone, evts, emptyList())
        val b = Rappels.prochains(h(6), zone, evts, emptyList())
        assertEquals(a, b)
        assertEquals(a.map { it.quand }, a.map { it.quand }.sorted())
        assertEquals(a.size, a.map { it.cle }.toSet().size)
    }

    @Test
    fun `rien au-dela de l'horizon`() {
        val loin = evt(3, h(10, j = jour.plusDays(5)), "Lointain")
        assertFalse(Rappels.prochains(h(6), zone, listOf(loin), emptyList()).any { it.titre == "Lointain" })
    }

    @Test
    fun `phrases des rappels`() {
        val r = Rappel(h(13, 30), TypeRappel.ANTICIPE, "Réunion", "k", 30)
        assertEquals("Dans 30 minutes : Réunion à 14:00.", Rappels.phrase(r, zone, debut = h(14)))
        assertEquals("C'est l'heure : Réunion.", Rappels.phrase(r.copy(type = TypeRappel.A_LHEURE), zone))
    }

    @Test
    fun `un point de controle toutes les 3 heures entre le brief et le bilan`() {
        val r = Rappels.prochains(h(6), zone, emptyList(), emptyList()).filter { it.type == TypeRappel.VERIFICATION }
        assertEquals(listOf(h(13), h(16), h(19)), r.filter { it.quand < h(23) }.map { it.quand })
        val deux = Horaires(verificationHeures = 2)
        val r2 =
            Rappels.prochains(h(6), zone, emptyList(), emptyList(), deux).filter {
                it.type ==
                    TypeRappel.VERIFICATION
            }
        assertEquals(listOf(h(12), h(14), h(16), h(18)), r2.filter { it.quand < h(23) }.map { it.quand })
        val quatre = Horaires(verificationHeures = 4)
        val r4 =
            Rappels.prochains(h(6), zone, emptyList(), emptyList(), quatre).filter {
                it.type ==
                    TypeRappel.VERIFICATION
            }
        assertEquals(listOf(h(14), h(18)), r4.filter { it.quand < h(23) }.map { it.quand })
        assertTrue(r.all { it.cle.startsWith("verif-") })
    }

    @Test
    fun `le point de controle se coupe avec zero heure`() {
        val horaires = Horaires(verificationHeures = 0)
        val r = Rappels.prochains(h(6), zone, emptyList(), emptyList(), horaires)
        assertTrue(r.none { it.type == TypeRappel.VERIFICATION })
    }

    @Test
    fun `la verification des courriels donne un seul creneau, le prochain, dans la journee`() {
        val horaires = Horaires(courrielMinutes = 30)
        val a = Rappels.prochains(h(9, 10), zone, emptyList(), emptyList(), horaires)
        assertEquals(listOf(h(9, 30)), a.filter { it.type == TypeRappel.COURRIEL }.map { it.quand })
        val nuit = Rappels.prochains(h(22), zone, emptyList(), emptyList(), horaires)
        assertEquals(
            listOf(h(7, j = jour.plusDays(1))),
            nuit.filter { it.type == TypeRappel.COURRIEL }.map { it.quand },
        )
        val coupe = Rappels.prochains(h(9), zone, emptyList(), emptyList())
        assertTrue(coupe.none { it.type == TypeRappel.COURRIEL })
    }

    @Test
    fun `la nuit de silence fait taire le point de controle mais pas les rendez-vous`() {
        val nuit =
            Horaires(
                brief = java.time.LocalTime.of(6, 0),
                bilan = java.time.LocalTime.of(23, 30),
                verificationHeures = 1,
            )
        val r = Rappels.prochains(h(5), zone, emptyList(), emptyList(), nuit)
        val controles =
            r
                .filter {
                    it.type == TypeRappel.VERIFICATION && it.quand < h(23, 59)
                }.map { it.quand.atZone(zone).hour }
        assertTrue(controles.toString(), controles.isNotEmpty() && controles.all { it in 6..21 })
        assertTrue(nuit.enSilence(java.time.LocalTime.of(23, 0)) && nuit.enSilence(java.time.LocalTime.of(5, 59)))
        assertTrue(!nuit.enSilence(java.time.LocalTime.of(6, 0)) && !nuit.enSilence(java.time.LocalTime.of(21, 59)))
    }

    @Test
    fun `une note est rappelee une seule fois a l'heure choisie`() {
        val n = NoteARappeler(7, "Demander les bulletins", h(17))
        val r =
            Rappels.prochains(h(6), zone, emptyList(), emptyList(), notes = listOf(n)).filter {
                it.type ==
                    TypeRappel.NOTE
            }
        assertEquals(listOf(h(17)), r.map { it.quand })
        assertEquals("Note : Demander les bulletins", Rappels.phrase(r.single(), zone))
    }

    @Test
    fun `l'avance choisie est respectee, 2 h proposees par defaut pour une tache importante`() {
        assertEquals(60, Rappels.avanceDeTache(5, 60))
        assertEquals(120, Rappels.avanceDeTache(5, 120))
        assertEquals(0, Rappels.avanceDeTache(5, 0))
        assertEquals(120, Rappels.avanceParDefaut(5))
        assertEquals(60, Rappels.avanceParDefaut(3))
    }
}
