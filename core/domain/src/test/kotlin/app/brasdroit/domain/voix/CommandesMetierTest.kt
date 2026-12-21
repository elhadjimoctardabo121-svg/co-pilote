package app.brasdroit.domain.voix

import app.brasdroit.domain.planning.Creneau
import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Tache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

class CommandesMetierTest {
    private fun a(texte: String) = AnalyseurCommande.analyser(texte)

    private val zone = ZoneId.of("Africa/Dakar")
    private val midi = Instant.parse("2026-12-18T12:00:00Z")

    @Test
    fun `agenda d'un autre jour`() {
        assertEquals(Commande.AgendaDe(EcheanceDite.DEMAIN), a("qu'est-ce que j'ai demain"))
        assertEquals(Commande.AgendaDe(EcheanceDite.DEMAIN), a("Dis-moi mon agenda de demain"))
        assertEquals(Commande.AgendaDe(EcheanceDite.APRES_DEMAIN), a("j'ai quoi après-demain"))
        assertEquals(Commande.AgendaDe(EcheanceDite.LUNDI), a("mes cours lundi"))
        assertEquals(Commande.AgendaDe(EcheanceDite.DEMAIN), a("ma journée de demain"))
    }

    @Test
    fun `l'agenda du jour reste ma journee`() {
        assertEquals(Commande.MaJournee, a("mon agenda"))
        assertEquals(Commande.MaJournee, a("qu'est-ce que j'ai aujourd'hui"))
        assertEquals(Commande.MaJournee, a("mes réunions"))
    }

    @Test
    fun `un ajout qui parle de cours ou d'agenda n'est pas une question`() {
        val c = a("ajoute préparer mes cours demain")
        assertTrue("obtenu : $c", c is Commande.AjouterTache)
        assertTrue(a("ajoute vérifier mon agenda demain") is Commande.AjouterTache)
    }

    @Test
    fun `questions sur la journee et les taches`() {
        assertEquals(Commande.Prochain, a("c'est quand mon prochain rendez-vous"))
        assertEquals(Commande.Prochain, a("mon prochain cours"))
        assertEquals(Commande.TempsLibre, a("combien de temps libre"))
        assertEquals(Commande.TempsLibre, a("ai-je du temps libre"))
        assertEquals(Commande.MesTaches, a("mes tâches"))
        assertEquals(Commande.MesTaches, a("combien de tâches"))
        assertEquals(Commande.TachesEnRetard, a("mes tâches en retard"))
        assertEquals(Commande.Aide, a("aide"))
        assertEquals(Commande.Aide, a("que sais-tu faire"))
    }

    @Test
    fun `lire les notes`() {
        assertEquals(Commande.LireNotes(EcheanceDite.AUCUNE), a("lis mes notes"))
        assertEquals(Commande.LireNotes(EcheanceDite.DEMAIN), a("lis-moi mes notes de demain"))
        assertTrue(a("prends note que la réunion est déplacée") is Commande.Noter)
    }

    @Test
    fun `heure dite dans un ajout`() {
        assertEquals(
            Commande.AjouterTache("appeler le directeur", EcheanceDite.DEMAIN, null, heure = LocalTime.of(14, 30)),
            a("ajoute appeler le directeur demain à 14 h 30"),
        )
        assertEquals(
            Commande.AjouterEvenement("Réunion des chefs de service", EcheanceDite.AUCUNE, LocalTime.of(9, 0)),
            a("ajoute réunion des chefs de service à 9h"),
        )
        assertEquals(LocalTime.NOON, (a("rappelle-moi d'appeler Awa à midi") as Commande.AjouterTache).heure)
        assertNull((a("ajoute appeler le directeur") as Commande.AjouterTache).heure)
    }

    @Test
    fun `une heure absurde est ignoree`() {
        assertNull((a("ajoute appeler Awa à 27 h") as Commande.AjouterTache).heure)
    }

    @Test
    fun `urgence dite dans un ajout`() {
        assertEquals(
            Commande.AjouterTache("corriger les copies", EcheanceDite.DEMAIN, null, importance = 5),
            a("ajoute corriger les copies urgent demain"),
        )
        assertEquals(4, (a("ajoute préparer le budget important") as Commande.AjouterTache).importance)
        assertEquals(2, (a("ajoute ranger le bureau quand j'ai le temps") as Commande.AjouterTache).importance)
        assertNull((a("ajoute ranger le bureau") as Commande.AjouterTache).importance)
    }

    @Test
    fun `categorie dite explicitement`() {
        val c = a("ajoute vérifier les contrats catégorie hôpital") as Commande.AjouterTache
        assertEquals("vérifier les contrats", c.titre)
        assertEquals("Hôpital / Administration", c.categorie)
    }

    @Test
    fun `categories d'apres les mots du titre`() {
        assertEquals("Construction", Domaines.categorieDe("appeler le maçon"))
        assertEquals("Enseignement", Domaines.categorieDe("corriger les copies de la 5e"))
        assertEquals("Études", Domaines.categorieDe("réviser le cours d'évaluation d'impact"))
        assertEquals("Mémoire", Domaines.categorieDe("relire la bibliographie du mémoire"))
        assertEquals("Élevage", Domaines.categorieDe("nourrir les poules"))
        assertEquals("Hôpital / Administration", Domaines.categorieDe("planning des gardes des infirmiers"))
        assertEquals("Projets / Entreprise", Domaines.categorieDe("envoyer le devis au client"))
        assertEquals("Personnel", Domaines.categorieDe("acheter un cadeau pour l'anniversaire"))
        assertNull(Domaines.categorieDe("acheter du pain"))
        assertEquals("Hôpital / Administration", Domaines.categorieNommee("hôpital"))
        assertNull(Domaines.categorieNommee("jardinage"))
    }

    @Test
    fun `la confirmation nomme la categorie et l'heure`() {
        val c = a("ajoute appeler le maçon demain à 8 h") as Commande.AjouterTache
        val q = Confirmation.question(c)
        assertTrue(q, q.contains("à 8 h"))
        assertTrue(q, q.contains("catégorie Construction"))
        assertTrue(Confirmation.necessaire(c))
        assertEquals(false, Confirmation.necessaire(Commande.AgendaDe(EcheanceDite.DEMAIN)))
    }

    @Test
    fun `reponse agenda`() {
        val cours =
            Evenement(
                1,
                "Cours 5e Histoire",
                Instant.parse("2026-12-19T08:00:00Z"),
                Instant.parse("2026-12-19T09:00:00Z"),
            )
        val dit = Reponses.agenda(EcheanceDite.DEMAIN, true, listOf(cours), 2, zone)
        assertTrue(dit, dit.contains("1 événement : Cours 5e Histoire à 08:00"))
        assertTrue(dit, dit.contains("2 tâches"))
        assertTrue(Reponses.agenda(EcheanceDite.DEMAIN, true, emptyList(), 0, zone).startsWith("Rien dans l'agenda"))
        assertTrue(Reponses.agenda(EcheanceDite.DEMAIN, false, emptyList(), 0, zone).contains("pas accès"))
    }

    @Test
    fun `reponse prochain rendez-vous`() {
        val passe = Evenement(1, "Cours", midi.minusSeconds(7200), midi.minusSeconds(3600))
        val suivant = Evenement(2, "Réunion RH", midi.plusSeconds(5400), midi.plusSeconds(9000))
        val dit = Reponses.prochain(listOf(passe, suivant), midi, zone)
        assertTrue(dit, dit.contains("Réunion RH à 13:30"))
        assertTrue(dit, dit.contains("1 heure 30"))
        assertEquals("Plus aucun rendez-vous aujourd'hui.", Reponses.prochain(listOf(passe), midi, zone))
        val enCours = Evenement(3, "Conseil de classe", midi.minusSeconds(600), midi.plusSeconds(600))
        assertTrue(Reponses.prochain(listOf(enCours), midi, zone).startsWith("En ce moment : Conseil de classe"))
    }

    @Test
    fun `reponse temps libre ne compte que l'avenir`() {
        val creneaux =
            listOf(
                Creneau(midi.minusSeconds(3600), midi.plusSeconds(1800)),
                Creneau(midi.plusSeconds(7200), midi.plusSeconds(10800)),
            )
        val dit = Reponses.tempsLibre(creneaux, midi, zone)
        assertTrue(dit, dit.contains("1 heure 30 de temps libre"))
        assertTrue(Reponses.tempsLibre(emptyList(), midi, zone).contains("plus de temps libre"))
    }

    @Test
    fun `reponses taches`() {
        val enRetard =
            Tache(
                1,
                "Rapport RH",
                "Hôpital / Administration",
                30,
                3,
                midi.minusSeconds(86400),
                echeance = midi.minusSeconds(3600),
            )
        val avenir =
            Tache(2, "Copies 5e", "Enseignement", 60, 4, midi.minusSeconds(86400), echeance = midi.plusSeconds(86400))
        assertTrue(
            Reponses
                .mesTaches(
                    listOf(avenir, enRetard),
                ).startsWith("Vous avez 2 tâches en attente. Les premières : Rapport RH"),
        )
        assertEquals("Aucune tâche en attente.", Reponses.mesTaches(emptyList()))
        assertEquals(
            "1 tâche en retard. Les premières : Rapport RH.",
            Reponses.enRetard(listOf(avenir, enRetard), midi),
        )
        assertEquals("Aucune tâche en retard.", Reponses.enRetard(listOf(avenir), midi))
    }

    @Test
    fun `reponse notes`() {
        assertEquals("Aucune note pour demain.", Reponses.notes(EcheanceDite.DEMAIN, emptyList()))
        assertEquals("2 notes pour aujourd'hui : a ; b.", Reponses.notes(EcheanceDite.AUCUNE, listOf("a", "b")))
    }
}
