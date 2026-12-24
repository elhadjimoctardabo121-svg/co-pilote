package app.brasdroit.data.agenda

import android.content.ContentValues
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * Chaque changement fait dans CO-PILOTE part aussitôt vers Google, une seule fois ; un changement refusé ne prétend
 * jamais avoir réussi. (Que Google l'ait reçu ne se vérifie que sur un vrai téléphone.)
 */
class AgendaTest {
    private val t = AgendaDeTest()
    private val zone = ZoneId.of("Africa/Dakar")
    private val debut = Instant.parse("2026-12-31T09:00:00Z")
    private val fin = debut.plusSeconds(3600)

    private fun avant(): Instantane {
        val v = mock(ContentValues::class.java)
        `when`(v.getAsLong(anyString())).thenReturn(debut.toEpochMilli())
        return Instantane(v, rappel = 60)
    }

    private suspend fun creer(rappel: Int? = 60) =
        t.ecriture().creer("Réunion", debut, fin, null, rappel, zone, debut.minusSeconds(60))

    @Test
    fun `supprimer un rendez-vous previent Google une fois`() =
        runBlocking {
            t.accepte()
            assertTrue(t.edition().supprimerTout(7))
            assertEquals(1, t.demandes)
        }

    @Test
    fun `supprimer a la voix previent Google une fois`() =
        runBlocking {
            t.accepte()
            assertTrue(t.modification().supprimer(7))
            assertEquals(1, t.demandes)
        }

    @Test
    fun `l'ecran et l'agenda qui demandent ensemble ne font qu'une demande`() =
        runBlocking {
            t.accepte()
            t.edition().supprimerTout(7)
            SynchronisationAgendas.demander()
            assertEquals(1, t.demandes)
        }

    @Test
    fun `une suppression impossible ou refusee n'est jamais annoncee comme faite`() =
        runBlocking {
            t.accepte(lignes = 0)
            assertFalse(t.edition().supprimerTout(7))
            assertFalse(t.modification().supprimer(7))
            t.refuse()
            assertFalse(t.edition().supprimerTout(7))
            assertFalse(t.modification().supprimer(7))
            assertNull(t.edition().supprimerOccurrence(7, debut.toEpochMilli()))
            assertEquals(0, t.demandes)
        }

    @Test
    fun `modifier, deplacer ou toucher une seule occurrence previent Google`() =
        runBlocking {
            t.accepte()
            val changements: List<suspend () -> Boolean> =
                listOf(
                    { t.edition().modifierTout(avant(), 7, "Autre", Duration.ofHours(1), Duration.ofHours(1)) },
                    { t.modification().deplacer(7, debut, fin) },
                    { t.edition().modifierOccurrence(7, 0, "Autre", debut.toEpochMilli(), fin.toEpochMilli()) != null },
                    { t.edition().supprimerOccurrence(7, 0) != null },
                )
            changements.forEachIndexed { i, faire ->
                t.heure += 60_000
                assertTrue(faire())
                assertEquals(i + 1, t.demandes)
            }
        }

    @Test
    fun `« Annuler » previent Google et remet le rappel`() =
        runBlocking {
            t.accepte()
            assertTrue(t.edition().recreer(avant()))
            assertEquals(1, t.demandes)
            assertEquals(
                listOf(60),
                t.rappels.gardes.values
                    .toList(),
            )
            t.heure += 60_000
            assertTrue(t.edition().restaurer(7, avant()))
            assertEquals(2, t.demandes)
            t.heure += 60_000
            assertTrue(t.edition().effacerException(8))
            assertEquals(3, t.demandes)
        }

    @Test
    fun `ajouter un rendez-vous l'ecrit dans Google Agenda et le previent`() =
        runBlocking {
            t.accepte()
            t.compteGoogle()
            assertEquals(Destination.GOOGLE_AGENDA, creer())
            assertEquals(1, t.demandes)
            assertEquals(
                listOf(60),
                t.rappels.gardes.values
                    .toList(),
            )
            assertTrue(t.locaux.gardes.isEmpty())
        }

    @Test
    fun `un ajout refuse par Android est garde dans CO-PILOTE, pas perdu`() =
        runBlocking {
            t.compteGoogle()
            t.refuse()
            assertEquals(Destination.CO_PILOTE, creer(rappel = 30))
            assertEquals(0, t.demandes)
            val garde =
                t.locaux.gardes.values
                    .single()
            assertEquals("Réunion", garde.titre)
            assertEquals(30, garde.rappelMinutes)
        }

    @Test
    fun `les rendez-vous gardes partent ensuite, et ne quittent CO-PILOTE qu'une fois ecrits`() =
        runBlocking {
            t.depotLocal.ajouter("Un", debut, fin, null, null, debut)
            t.depotLocal.ajouter("Deux", debut, fin, null, 15, debut)
            t.compteGoogle()
            t.refuse()
            assertEquals(0, t.ecriture().pousserLocaux(zone, debut))
            assertEquals(2, t.locaux.gardes.size)
        }

    @Test
    fun `les rendez-vous gardes sont tous envoyes avec une seule demande`() =
        runBlocking {
            t.depotLocal.ajouter("Un", debut, fin, null, null, debut)
            t.depotLocal.ajouter("Deux", debut, fin, null, 15, debut)
            t.accepte()
            t.compteGoogle()
            assertEquals(2, t.ecriture().pousserLocaux(zone, debut))
            assertTrue(t.locaux.gardes.isEmpty())
            assertEquals(1, t.demandes)
        }

    @Test
    fun `toutes les 15 minutes, Google n'est appele que s'il reste un changement ou une fois par heure`() {
        t.enAttente(0)
        SynchronisationAgendas.demanderSiUtile(t.contexte)
        assertEquals("au premier passage", 1, t.demandes)
        repeat(3) {
            t.heure += QUART_HEURE
            SynchronisationAgendas.demanderSiUtile(t.contexte)
        }
        assertEquals("rien à envoyer", 1, t.demandes)
        t.heure += QUART_HEURE
        SynchronisationAgendas.demanderSiUtile(t.contexte)
        assertEquals("une fois par heure", 2, t.demandes)
        t.enAttente(1)
        t.heure += QUART_HEURE
        SynchronisationAgendas.demanderSiUtile(t.contexte)
        assertEquals("un changement attend", 3, t.demandes)
    }

    @Test
    fun `ouvrir vingt fois l'application ne fait pas vingt demandes`() =
        runBlocking {
            t.enAttente(0)
            val depot = AgendaRepository(t.contexte, t.depotLocal, t.rappels, mock(ComptesAgenda::class.java))
            repeat(20) {
                depot.synchroniserSiUtile()
                t.heure += 60_000
            }
            assertEquals(1, t.demandes)
        }

    @Test
    fun `une journee ordinaire reste loin du quota d'Android`() {
        t.enAttente(0)
        repeat(4) {
            SynchronisationAgendas.demanderSiUtile(t.contexte)
            t.heure += QUART_HEURE
        }
        // 4 comptes : jusqu'à 10 passages par demande ; Android en accorde 75 par heure à Google Agenda.
        assertTrue(t.demandes * PASSAGES_PAR_DEMANDE < QUOTA)
    }

    @Test
    fun `une synchronisation refusee par Android ne fait pas planter l'application`() =
        runBlocking {
            t.accepte()
            SynchronisationAgendas.envoi = { throw SecurityException("refusé") }
            assertTrue(t.edition().supprimerTout(7))
            assertNotNull(t.contexte)
        }

    private companion object {
        const val QUART_HEURE = 15 * 60_000L
        const val PASSAGES_PAR_DEMANDE = 10
        const val QUOTA = 75
    }
}
