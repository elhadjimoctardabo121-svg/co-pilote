package app.brasdroit.domain.voix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConfirmationTest {
    @Test
    fun `les commandes qui modifient demandent confirmation`() {
        assertTrue(Confirmation.necessaire(Commande.Fait("appeler")))
        assertTrue(Confirmation.necessaire(Commande.Reporter("appeler")))
        assertTrue(Confirmation.necessaire(Commande.AjouterTache("appeler", EcheanceDite.AUCUNE, null)))
    }

    @Test
    fun `les lectures n'en demandent pas`() {
        assertFalse(Confirmation.necessaire(Commande.QuoiMaintenant))
        assertFalse(Confirmation.necessaire(Commande.MaJournee))
        assertFalse(Confirmation.necessaire(Commande.Bilan))
        assertFalse(Confirmation.necessaire(Commande.Silence))
        assertFalse(Confirmation.necessaire(Commande.Inconnue("blabla")))
    }

    @Test
    fun `la question repete ce qui a ete compris`() {
        assertEquals(
            "J'ajoute « appeler le maçon », pour demain, 45 minutes, catégorie Construction. Confirmez-vous ?",
            Confirmation.question(Commande.AjouterTache("appeler le maçon", EcheanceDite.DEMAIN, 45)),
        )
        assertEquals(
            "Je marque comme faite « rapport ». Confirmez-vous ?",
            Confirmation.question(Commande.Fait("rapport")),
        )
        assertEquals("", Confirmation.question(Commande.Bilan))
    }

    @Test
    fun `oui sous plusieurs formes`() {
        assertEquals(Reponse.OUI, Confirmation.lire("Oui"))
        assertEquals(Reponse.OUI, Confirmation.lire("oui, confirme"))
        assertEquals(Reponse.OUI, Confirmation.lire("D'accord"))
        assertEquals(Reponse.OUI, Confirmation.lire("vas-y"))
    }

    @Test
    fun `non sous plusieurs formes`() {
        assertEquals(Reponse.NON, Confirmation.lire("Non"))
        assertEquals(Reponse.NON, Confirmation.lire("annule"))
        assertEquals(Reponse.NON, Confirmation.lire("laisse tomber"))
    }

    @Test
    fun `le doute vaut non et le reste est autre`() {
        assertEquals(Reponse.NON, Confirmation.lire("oui mais non"))
        assertEquals(Reponse.AUTRE, Confirmation.lire("ajoute acheter du pain"))
        assertEquals(Reponse.AUTRE, Confirmation.lire(""))
    }

    @Test
    fun `un mot qui contient oui n'est pas un oui`() {
        assertEquals(Reponse.AUTRE, Confirmation.lire("fouine"))
        assertEquals(Reponse.AUTRE, Confirmation.lire("nonante"))
    }
}
