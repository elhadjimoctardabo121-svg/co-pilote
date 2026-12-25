package app.brasdroit.domain.partage

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant

/** Moussa et Awa, deux téléphones complets et un serveur, sans Android ni réseau. */
class EchangeTest {
    private val serveur = FauxServeur()
    private val moussa = TelephoneSimule("Moussa", serveur)
    private val awa = TelephoneSimule("Awa", serveur)
    private var heure = Instant.parse("2026-12-25T09:00:00Z")
    private val rapport = Contenu("Envoyer le rapport", Instant.parse("2026-12-26T10:00:00Z"), 30, 4, "MOYENNE", 60)

    private suspend fun passages(vararg qui: TelephoneSimule): List<Nouvelle> =
        qui.flatMap {
            heure = heure.plusSeconds(300)
            it.passage(heure).nouvelles
        }

    private suspend fun lier() {
        val code = checkNotNull(moussa.liaisons.inviter("Awa N.", heure))
        assertEquals(Entree.Faite, awa.liaisons.entrer("Voici : $code", heure))
        assertEquals(listOf(Nouvelle.Liee("Awa N."), Nouvelle.Liee("Moussa")), passages(awa, moussa, awa))
    }

    /** Moussa confie, Awa voit la proposition ; renvoie l'identifiant de la tâche chez Moussa. */
    private suspend fun confier(c: Contenu = rapport): Long {
        val id = moussa.carnet.ajouter(c, heure)
        assertNull(moussa.echanges.confier(id, moussa.personne().id, heure))
        val n = passages(moussa, awa).single() as Nouvelle.Proposee
        assertEquals("Moussa", n.nom)
        assertEquals(c, n.partage.contenu)
        return id
    }

    private suspend fun accepter(): Long {
        awa.echanges.repondre(awa.partage().id, true, heure)
        passages(awa, moussa)
        return checkNotNull(awa.partage().tacheId)
    }

    @Test
    fun `du code a la tache faite`() =
        runBlocking {
            lier()
            val chezMoussa = confier()
            assertTrue("rien n'est ajouté sans accord", awa.carnet.taches.isEmpty())
            val chezAwa = accepter()
            assertEquals(
                rapport,
                awa.carnet.taches
                    .getValue(chezAwa)
                    .contenu,
            )
            assertEquals(EtatPartage.ACCEPTEE, moussa.partage().etat)
            awa.carnet.terminer(chezAwa, heure)
            val n = passages(awa, moussa).single() as Nouvelle.Changee
            assertEquals(EtatPartage.FAITE, n.partage.etat)
            assertTrue(
                moussa.carnet.taches
                    .getValue(chezMoussa)
                    .faite,
            )
            assertTrue("plus rien au serveur", serveur.enveloppes.isEmpty())
            assertTrue("pas d'écho", passages(moussa, awa, moussa, awa).isEmpty())
        }

    @Test
    fun `un refus previent et n'ajoute rien`() =
        runBlocking {
            lier()
            val id = confier()
            awa.echanges.repondre(awa.partage().id, false, heure)
            val n = passages(awa, moussa).single() as Nouvelle.Changee
            assertEquals(EtatPartage.REFUSEE, n.partage.etat)
            assertTrue(awa.carnet.taches.isEmpty())
            assertFalse(
                moussa.carnet.taches
                    .getValue(id)
                    .faite,
            )
            assertNull("on peut la confier de nouveau", moussa.echanges.confier(id, moussa.personne().id, heure))
        }

    @Test
    fun `un changement d'heure arrive et respecte les reglages d'Awa`() =
        runBlocking {
            lier()
            val id = confier()
            val chezAwa = accepter()
            awa.carnet.changer(chezAwa, rapport.copy(rappelMinutes = 120, importance = 2))
            val plusTard = rapport.copy(echeance = Instant.parse("2026-12-27T15:00:00Z"))
            moussa.carnet.changer(id, plusTard)
            val n = passages(moussa, awa).single() as Nouvelle.Changee
            assertEquals(EtatPartage.ACCEPTEE, n.partage.etat)
            assertEquals(
                plusTard.copy(rappelMinutes = 120, importance = 2),
                awa.carnet.taches
                    .getValue(chezAwa)
                    .contenu,
            )
            assertEquals(
                "les réglages d'Awa ne reviennent pas chez Moussa",
                emptyList<Nouvelle>(),
                passages(awa, moussa),
            )
        }

    @Test
    fun `une tache reprise disparait chez l'autre et reste ici`() =
        runBlocking {
            lier()
            val id = confier()
            accepter()
            moussa.echanges.reprendre(moussa.partage().id, heure)
            val n = passages(moussa, awa).single() as Nouvelle.Changee
            assertEquals(EtatPartage.ANNULEE, n.partage.etat)
            assertTrue(awa.carnet.taches.isEmpty())
            assertNotNull(moussa.carnet.taches[id])
        }

    @Test
    fun `un Fait annule dans les dix secondes ne part pas`() =
        runBlocking {
            lier()
            val id = confier()
            moussa.carnet.terminer(id, heure)
            moussa.passage(heure.plusSeconds(5))
            assertEquals(EtatPartage.PROPOSEE, moussa.partage().etat)
            moussa.passage(heure.plusSeconds(12))
            assertEquals(EtatPartage.FAITE, moussa.partage().etat)
        }

    @Test
    fun `le code ne sert qu'une fois`() =
        runBlocking {
            val code = checkNotNull(moussa.liaisons.inviter("Awa", heure))
            val intrus = TelephoneSimule("Intrus", serveur)
            awa.liaisons.entrer(code, heure)
            intrus.liaisons.entrer(code, heure)
            passages(awa, intrus, moussa, awa, intrus, moussa)
            assertEquals(EtatLien.ACTIF, awa.personne().etat)
            assertEquals(EtatLien.ATTENTE, intrus.personne().etat)
            assertEquals(1, moussa.registre.liens().size)
            assertTrue((awa.liaisons.entrer(code, heure) as Entree.Refusee).raison.contains("déjà servi"))
        }

    @Test
    fun `on n'entre pas son propre code ni un code d'abonnement`() =
        runBlocking {
            val code = checkNotNull(moussa.liaisons.inviter("Awa", heure))
            assertTrue(moussa.liaisons.entrer(code, heure) is Entree.Refusee)
            assertTrue((awa.liaisons.entrer("CP1.abc", heure) as Entree.Refusee).raison.contains("abonnement"))
        }

    @Test
    fun `un code n'expire jamais`() =
        runBlocking {
            val code = checkNotNull(moussa.liaisons.inviter("Awa", heure))
            heure = heure.plus(Duration.ofDays(800))
            assertTrue(passages(moussa).isEmpty())
            assertEquals(code, moussa.liaisons.code(moussa.personne().id))
            assertEquals(Entree.Faite, awa.liaisons.entrer(code, heure))
            assertEquals(listOf(Nouvelle.Liee("Awa"), Nouvelle.Liee("Moussa")), passages(awa, moussa, awa))
        }

    @Test
    fun `un code entre attend l'autre telephone meme si le serveur a efface l'enveloppe`() =
        runBlocking {
            val code = checkNotNull(moussa.liaisons.inviter("Awa", heure))
            awa.liaisons.entrer(code, heure)
            assertTrue(passages(awa).isEmpty())
            repeat(3) {
                serveur.enveloppes.clear()
                heure = heure.plus(Duration.ofDays(31))
                assertTrue(passages(awa).isEmpty())
                assertEquals("une seule relance à la fois", 1, serveur.enveloppes.size)
                passages(awa)
                assertEquals(1, serveur.enveloppes.size)
            }
            assertEquals(listOf(Nouvelle.Liee("Awa"), Nouvelle.Liee("Moussa")), passages(moussa, awa))
        }

    @Test
    fun `une personne retiree ne peut plus rien envoyer`() =
        runBlocking {
            lier()
            confier()
            val chezAwa = accepter()
            awa.liaisons.retirer(awa.personne().id, heure)
            val autre = moussa.carnet.ajouter(rapport.copy(titre = "Autre"), heure)
            moussa.echanges.confier(autre, moussa.personne().id, heure)
            assertEquals(listOf(Nouvelle.Partie("Awa N.")), passages(moussa, awa, moussa, awa))
            assertEquals("les tâches acceptées restent", setOf(chezAwa), awa.carnet.taches.keys)
            assertTrue(moussa.registre.liens().isEmpty())
        }

    @Test
    fun `sans reseau, tout part au retour, dans l'ordre et une seule fois`() =
        runBlocking {
            lier()
            serveur.enPanne = true
            val id = moussa.carnet.ajouter(rapport, heure)
            moussa.echanges.confier(id, moussa.personne().id, heure)
            assertFalse(moussa.passage(heure).serveurJoint)
            moussa.carnet.changer(id, rapport.copy(titre = "Envoyer le rapport corrigé"))
            assertFalse(moussa.passage(heure).serveurJoint)
            serveur.enPanne = false
            serveur.reponsePerdue = true
            passages(moussa)
            serveur.reponsePerdue = false
            passages(moussa)
            assertEquals(2, passages(awa).size)
            assertEquals("Envoyer le rapport corrigé", awa.partage().contenu.titre)
            assertTrue(passages(awa).isEmpty())
        }

    @Test
    fun `une enveloppe relue n'est pas comptee deux fois`() =
        runBlocking {
            lier()
            val id = moussa.carnet.ajouter(rapport, heure)
            moussa.echanges.confier(id, moussa.personne().id, heure)
            passages(moussa)
            serveur.effacementEnPanne = true
            assertEquals(1, passages(awa).size)
            serveur.effacementEnPanne = false
            assertTrue(passages(awa).isEmpty())
            assertEquals(1, awa.registre.partages().size)
        }

    @Test
    fun `le serveur ne peut ni lire ni rejouer ni inventer`() =
        runBlocking {
            lier()
            confier()
            accepter()
            serveur.vues.forEach { e ->
                val texte = String(Octets.deB64(e.contenu), Charsets.ISO_8859_1)
                listOf("rapport", "Moussa", "Awa").forEach { assertFalse(it in texte) }
            }
            // Tout ce qui a circulé est redéposé dans les deux boîtes, avec des enveloppes inventées.
            val boites = listOf(moussa, awa).map { Chiffre.boite(it.personne().secrets.cleBoite) }
            val anciennes = serveur.vues.toList()
            boites.forEach { b ->
                anciennes.take(20).forEach { serveur.deposer(b, it.contenu) }
                serveur.deposer(b, Octets.b64(ByteArray(300) { 9 }))
            }
            assertTrue(passages(moussa, awa, moussa, awa).isEmpty())
            assertTrue("les intruses sont jetées", serveur.enveloppes.isEmpty())
            assertEquals(1, awa.carnet.taches.size)
        }

    @Test
    fun `une tache confiee plus loin revient faite jusqu'au premier`() =
        runBlocking {
            lier()
            val chezMoussa = confier()
            val chezAwa = accepter()
            val fatou = TelephoneSimule("Fatou", serveur)
            val code = checkNotNull(awa.liaisons.inviter("Fatou", heure))
            fatou.liaisons.entrer(code, heure)
            passages(fatou, awa, fatou)
            val lienFatou =
                awa.registre
                    .liens()
                    .first { it.nom == "Fatou" }
                    .id
            assertNull(awa.echanges.confier(chezAwa, lienFatou, heure))
            passages(awa, fatou)
            fatou.echanges.repondre(fatou.partage().id, true, heure)
            fatou.carnet.terminer(checkNotNull(fatou.partage().tacheId), heure)
            passages(fatou, awa, awa, moussa)
            assertTrue(
                moussa.carnet.taches
                    .getValue(chezMoussa)
                    .faite,
            )
        }

    @Test
    fun `les refus de confier sont expliques`() =
        runBlocking {
            lier()
            val id = confier()
            val lien = moussa.personne().id
            assertTrue(checkNotNull(moussa.echanges.confier(id, lien, heure)).contains("déjà confiée"))
            assertTrue(checkNotNull(moussa.echanges.confier(9, lien, heure)).contains("plus à faire"))
            val longue = moussa.carnet.ajouter(rapport.copy(titre = "a".repeat(3000)), heure)
            assertTrue(checkNotNull(moussa.echanges.confier(longue, lien, heure)).contains("trop longue"))
        }

    @Test
    fun `les phrases de Mes personnes`() {
        fun p(
            sens: Sens,
            etat: EtatPartage,
        ) = Partage(1, 1, "r", sens, etat, rapport, 1, heure)
        val f = p(Sens.ENVOYEE, EtatPartage.FAITE)
        val o = p(Sens.ENVOYEE, EtatPartage.ACCEPTEE)
        val r = p(Sens.RECUE, EtatPartage.PROPOSEE)

        fun dit(vararg l: Partage) = PhrasesPartage.etat(EtatLien.ACTIF, l.toList())
        assertEquals("2 tâches confiées, 1 faite", dit(f, o))
        assertEquals("1 tâche confiée, aucune faite", dit(o))
        assertEquals("Vous confie 1 tâche : à accepter", dit(r))
        assertEquals("Aucune tâche en cours", dit(f))
        assertEquals("Code envoyé, pas encore utilisé", PhrasesPartage.etat(EtatLien.INVITATION, emptyList()))
        assertEquals(
            "Moussa vous confie une tâche" to "Envoyer le rapport · demain à 10:00",
            PhrasesPartage.annonce(Nouvelle.Proposee("Moussa", r)) { "demain à 10:00" },
        )
    }
}
