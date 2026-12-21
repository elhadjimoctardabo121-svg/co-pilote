package app.brasdroit.domain.voix

import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Tache
import app.brasdroit.domain.rappels.Rappels
import app.brasdroit.domain.rappels.TypeRappel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class EvenementsTest {
    private fun a(texte: String) = AnalyseurCommande.analyser(texte)

    private fun evt(texte: String) = a(texte) as Commande.AjouterEvenement

    private fun tache(texte: String) = a(texte) as Commande.AjouterTache

    private val zone = ZoneId.of("Africa/Dakar")
    private val midi = Instant.parse("2026-12-18T12:00:00Z")

    @Test
    fun `un rendez-vous avec toutes ses precisions`() {
        val c = evt("ajoute un rendez-vous avec le directeur demain de 10 h à 11 h 30 salle B rappel 1 heure avant")
        assertEquals("Rendez-vous avec le directeur", c.titre)
        assertEquals(EcheanceDite.DEMAIN, c.jour)
        assertEquals(LocalTime.of(10, 0), c.heure)
        assertEquals(90, c.dureeMinutes)
        assertEquals("salle B", c.lieu)
        assertEquals(60, c.rappelMinutes)
    }

    @Test
    fun `duree dite avec pendant`() {
        val c = evt("planifie une réunion RH vendredi à 14 h pendant 2 heures")
        assertEquals(120, c.dureeMinutes)
        assertEquals(EcheanceDite.VENDREDI, c.jour)
        assertEquals("Réunion RH", c.titre)
        assertEquals(30, evt("ajoute une visite demain à 9 h pendant une demi heure").dureeMinutes)
        assertEquals(90, evt("ajoute un cours demain à 8 h pendant 1 h 30").dureeMinutes)
    }

    @Test
    fun `phrase sans verbe`() {
        val c = evt("réunion de service demain à 10 heures")
        assertEquals("Réunion de service", c.titre)
        assertEquals(LocalTime.of(10, 0), c.heure)
        assertTrue(a("j'ai un rendez-vous chez le dentiste lundi à 16 h") is Commande.AjouterEvenement)
    }

    @Test
    fun `sans heure ce n'est pas un evenement`() {
        assertTrue(a("ajoute une réunion demain") is Commande.AjouterTache)
        assertTrue(a("ajoute appeler le directeur demain à 10 h") is Commande.AjouterTache)
    }

    @Test
    fun `rappel sur une tache`() {
        val c = tache("rappelle-moi d'appeler Awa demain à 14 h rappel 15 minutes avant")
        assertEquals("appeler Awa", c.titre)
        assertEquals(15, c.rappelMinutes)
        assertEquals(0, tache("ajoute payer la facture demain à 9 h rappel à l'heure").rappelMinutes)
        assertNull(tache("ajoute payer la facture demain à 9 h").rappelMinutes)
    }

    @Test
    fun `une note avec une heure devient un evenement de son jour`() {
        val jour = LocalDate.of(2026, 12, 21)
        val e = Evenements.depuisNote("Réunion avec les parents d'élèves à 17 h 30 salle 3", jour)!!
        assertEquals(LocalTime.of(17, 30), e.heure)
        assertEquals(jour, e.date)
        assertEquals("salle 3", e.lieu)
        assertEquals("Réunion avec les parents d'élèves", e.titre)
        assertNull(Evenements.depuisNote("Penser à la réunion", jour))
    }

    @Test
    fun `la confirmation dit tout`() {
        val q =
            Confirmation.question(
                evt("ajoute un rendez-vous demain à 10 h pendant 2 heures salle B rappel 30 minutes avant"),
            )
        assertTrue(q, q.startsWith("J'ajoute l'événement « Rendez-vous »"))
        assertTrue(q, q.contains("demain à 10 h"))
        assertTrue(q, q.contains("2 heures"))
        assertTrue(q, q.contains("salle B"))
        assertTrue(q, q.contains("rappel 30 minutes avant"))
    }

    @Test
    fun `rappel choisi pour un evenement remplace celui des reglages`() {
        val debut = midi.plusSeconds(4 * 3600)
        val evt = Evenement(-1, "Conseil", debut, debut.plusSeconds(3600), rappelMinutes = 60)
        val r = Rappels.prochains(midi, zone, listOf(evt), emptyList()).filter { it.cle.startsWith("evt") }
        val avant = r.first { it.type == TypeRappel.ANTICIPE }
        assertEquals(debut.minusSeconds(3600), avant.quand)
        assertEquals(60L, avant.avanceMinutes)
        assertTrue(Rappels.phrase(avant, zone, debut = debut).startsWith("Dans 1 heure"))
    }

    @Test
    fun `rappel choisi pour une tache`() {
        val echeance = midi.plusSeconds(5 * 3600)
        val t = Tache(7, "Appeler Awa", "Personnel", 30, 3, midi, echeance = echeance, rappelMinutes = 15)
        val r = Rappels.prochains(midi, zone, emptyList(), emptyList(), taches = listOf(t))
        val dus = r.filter { it.cle.startsWith("tache-due") }
        assertEquals(setOf(echeance.minusSeconds(900), echeance), dus.map { it.quand }.toSet())
        val sans =
            Rappels.prochains(
                midi,
                zone,
                emptyList(),
                emptyList(),
                taches = listOf(t.copy(rappelMinutes = null)),
            )
        assertTrue(sans.none { it.cle.startsWith("tache-due") })
    }

    @Test
    fun `point de controle complet`() {
        val maintenant = Instant.parse("2026-12-18T14:00:00Z")
        val reunion = Evenement(1, "Réunion RH", maintenant.plusSeconds(3600), maintenant.plusSeconds(7200))
        val fete = journee(2, "Tabaski", "2026-12-18")
        val ferie = journee(3, "Jour férié", "2026-12-19")
        val retard = Tache(1, "Rapport", "Études", 30, 3, maintenant, echeance = maintenant.minusSeconds(60))
        val dit = PointDeControle.phrase(maintenant, zone, listOf(reunion, fete), listOf(ferie), listOf(retard), 2, 3)
        assertTrue(dit, dit.contains("3 e-mails non lus"))
        assertTrue(dit, dit.contains("Aujourd'hui : Tabaski"))
        assertTrue(dit, dit.contains("Prochain rendez-vous : Réunion RH à 15:00"))
        assertTrue(dit, dit.contains("1 tâche en attente, dont 1 en retard : Rapport"))
        assertTrue(dit, dit.contains("Demain : Jour férié"))
        assertTrue(dit, dit.contains("2 notes pour aujourd'hui"))
        assertTrue(dit, dit.endsWith("par oubli ? Touchez le micro et dites par exemple : ajoute, suivi de la tâche."))
    }

    @Test
    fun `point de controle sans donnees`() {
        val dit = PointDeControle.phrase(midi, zone, emptyList(), emptyList(), emptyList(), 0, null)
        assertTrue(dit, dit.contains("Rien de particulier"))
        assertTrue(dit, !dit.contains("e-mail"))
    }

    private fun journee(
        id: Long,
        titre: String,
        jour: String,
    ): Evenement {
        val debut = LocalDate.parse(jour).atStartOfDay(zone).toInstant()
        return Evenement(id, titre, debut, debut.plusSeconds(86_400), toutLaJournee = true)
    }
}
