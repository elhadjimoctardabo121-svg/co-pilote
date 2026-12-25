package app.brasdroit.domain.partage

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ChiffreTest {
    private val cle = Octets.b64(ByteArray(32) { it.toByte() })
    private val boite = Chiffre.boite("a")

    /** Cas de test n° 3 de la RFC 5869 (sel et usage vides), 32 premiers octets. */
    @Test
    fun `la derivation suit la norme`() =
        assertEquals(
            "8da4e775a563c18f715f802a063c5a31b8a11f5c5ee1879ec3454e5f3c738d2d",
            Octets.hex(Chiffre.deriver(ByteArray(22) { 0x0b }, ByteArray(0), "")),
        )

    @Test
    fun `une enveloppe s'ouvre avec sa cle et dans sa boite seulement`() {
        val clair = "Appeler Awa".toByteArray()
        val e = Chiffre.fermer(cle, boite, clair)
        assertArrayEquals(clair, Chiffre.ouvrir(cle, boite, e))
        assertNull(Chiffre.ouvrir(cle, Chiffre.boite("b"), e))
        assertNull(Chiffre.ouvrir(Octets.b64(ByteArray(32)), boite, e))
        assertNotEquals("deux envois identiques ne se ressemblent pas", e, Chiffre.fermer(cle, boite, clair))
    }

    @Test
    fun `une enveloppe modifiee ou illisible est refusee`() {
        val octets = Octets.deB64(Chiffre.fermer(cle, boite, ByteArray(50)))
        octets.indices.forEach { i ->
            val abime = octets.copyOf().also { it[i] = (it[i] + 1).toByte() }
            assertNull(Chiffre.ouvrir(cle, boite, Octets.b64(abime)))
        }
        listOf("", "pas du base64 !", "AAAA").forEach { assertNull(Chiffre.ouvrir(cle, boite, it)) }
    }

    @Test
    fun `les deux telephones trouvent la meme cle, un troisieme non`() {
        val code = CodeInvitation.nouveau()
        val (a, aPub) = Chiffre.paire()
        val (b, bPub) = Chiffre.paire()
        val (c, cPub) = Chiffre.paire()
        val commune = Chiffre.cleLien(a, aPub, bPub, code)
        assertEquals(commune, Chiffre.cleLien(b, bPub, aPub, code))
        assertNotEquals(commune, Chiffre.cleLien(c, cPub, aPub, code))
        assertNotEquals("le code compte aussi", commune, Chiffre.cleLien(a, aPub, bPub, CodeInvitation.nouveau()))
        listOf("", "AAAA", Octets.b64(ByteArray(91))).forEach { assertNull(Chiffre.cleLien(a, aPub, it, code)) }
    }

    @Test
    fun `le code se retrouve dans le message colle, meme mal ecrit`() {
        repeat(200) {
            val secret = CodeInvitation.nouveau()
            val code = CodeInvitation.ecrire(secret)
            assertTrue(code, Regex("CP(-[0-9A-Z]{4}){7}").matches(code))
            assertEquals(secret, CodeInvitation.lire("Bonjour,\nvoici : *$code*\nIl n'expire pas et sert une fois."))
            assertEquals(secret, CodeInvitation.lire(PhrasesPartage.invitation(code)))
            assertEquals(secret, CodeInvitation.lire(code.lowercase().replace("-", " - ")))
            assertEquals(secret, CodeInvitation.lire(code.replace('0', 'O').replace('1', 'l')))
        }
    }

    @Test
    fun `un code mal recopie est refuse`() {
        val code = CodeInvitation.ecrire(CodeInvitation.nouveau())
        val faux = code.dropLast(1) + if (code.last() == 'A') 'B' else 'A'
        assertNull(CodeInvitation.lire(faux))
        assertNull(CodeInvitation.lire(code.dropLast(1)))
        assertNull(CodeInvitation.lire("Bonjour"))
    }

    @Test
    fun `les messages se relisent et ont une taille arrondie`() {
        val c = Contenu("Réunion « budget » à 10 h", Instant.ofEpochMilli(1_798_200_000_000), 45, 5, "ELEVEE", 60)
        val sansDate = c.copy(echeance = null, rappelMinutes = null)
        val tous =
            listOf(
                Message.Presentation("Awa", boite, "AAAA"),
                Message.Confier("r", c),
                Message.Modifier("r", sansDate),
                Message.Modifier("r", c.copy(rappelMinutes = -1)),
                Message.Etat("r", EtatPartage.FAITE),
                Message.Retirer,
            )
        tous.forEachIndexed { i, m ->
            val octets = Messages.ecrire(MessageNumerote(i.toLong(), m))
            assertEquals(0, octets.size % 256)
            assertEquals(MessageNumerote(i.toLong(), m), Messages.lire(octets))
        }
    }

    @Test
    fun `la tache la plus longue tient dans une enveloppe`() {
        val c = Contenu("é".repeat(Messages.TITRE_MAX), Instant.now(), 45, 5, "ELEVEE", 60)
        val e = Chiffre.fermer(cle, boite, Messages.ecrire(MessageNumerote(1, Message.Confier("r".repeat(32), c))))
        assertTrue("${e.length}", e.length <= 8000)
    }

    @Test
    fun `ce qui arrive est borne et nettoye`() {
        val c = Contenu("  a\u0000b\u202Ec ", Instant.ofEpochMilli(Long.MAX_VALUE), -5, 99, "X", 99_999)
        val lu = Messages.lire(Messages.ecrire(MessageNumerote(1, Message.Confier("r", c))))?.message as Message.Confier
        assertEquals(Contenu("abc", null, 1, 5, "X", null), lu.contenu)
        val vide = Messages.ecrire(MessageNumerote(1, Message.Confier("r", c.copy(titre = " "))))
        assertNull(Messages.lire(vide))
        assertNull(Messages.lire(ByteArray(0)))
        assertNull(Messages.lire(ByteArray(256) { 7 }))
        assertEquals("Awa Ndiaye", Messages.nom(" Awa\n Ndiaye "))
    }
}
