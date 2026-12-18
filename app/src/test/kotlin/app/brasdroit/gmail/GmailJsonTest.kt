package app.brasdroit.gmail

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

class GmailJsonTest {
    @Test
    fun `la liste d'identifiants est lue`() {
        assertEquals(
            listOf("a1", "b2"),
            GmailJson.identifiants("""{"messages":[{"id":"a1","threadId":"t"},{"id":"b2"}]}"""),
        )
    }

    @Test
    fun `une boite vide ou une reponse abimee donne une liste vide`() {
        assertEquals(emptyList<String>(), GmailJson.identifiants("""{"resultSizeEstimate":0}"""))
        assertEquals(emptyList<String>(), GmailJson.identifiants("pas du json"))
    }

    @Test
    fun `un message est lu avec ses entetes en minuscules ou non`() {
        val json =
            """{"id":"m1","internalDate":"1797580800000","snippet":"Merci de r&#39;pondre &amp; confirmer",
            "payload":{"headers":[{"name":"From","value":"Direction <d@x.org>"},{"name":"subject","value":"Rapport"}]}}"""
        val c = GmailJson.courriel(json)
        assertNotNull(c)
        assertEquals("m1", c!!.id)
        assertEquals("Direction <d@x.org>", c.expediteur)
        assertEquals("Rapport", c.objet)
        assertEquals(Instant.ofEpochMilli(1797580800000), c.recuLe)
        assertEquals("Merci de r'pondre & confirmer", c.extrait)
    }

    @Test
    fun `un message sans identifiant ou sans date est ignore`() {
        assertNull(GmailJson.courriel("""{"internalDate":"1"}"""))
        assertNull(GmailJson.courriel("""{"id":"x"}"""))
        assertNull(GmailJson.courriel("["))
    }
}
