package app.brasdroit.domain.abonnement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.spec.ECGenParameterSpec
import java.util.Base64

class CodeActivationTest {
    private val cles: KeyPair =
        KeyPairGenerator.getInstance("EC").run {
            initialize(ECGenParameterSpec("secp256r1"))
            generateKeyPair()
        }
    private val contenu = Contenu("K7F2-9QXM", Formule.TRIMESTRE, 3_000_000_123L)

    @Test
    fun `un code signe se relit a l'identique, meme colle au milieu d'un message`() {
        repeat(50) {
            val c = contenu.copy(numero = it * 85_899_345L)
            val code = CodeActivation.signer(c, cles.private)
            assertEquals(100, code.length - CodeActivation.PREFIXE.length)
            val message =
                listOf(
                    "Merci ! Votre code :",
                    code.chunked(40).joinToString("\n"),
                    "Bonne journée",
                ).joinToString("\n")
            assertEquals(Lecture.Valide(c), CodeActivation.lire(message, cles.public))
        }
    }

    @Test
    fun `un code modifie ou signe par une autre cle est refuse`() {
        val code = CodeActivation.signer(contenu, cles.private)
        val i = CodeActivation.PREFIXE.length + 10
        val modifie = code.substring(0, i) + (if (code[i] == 'A') 'B' else 'A') + code.substring(i + 1)
        assertTrue(CodeActivation.lire(modifie, cles.public) is Lecture.Invalide)
        val autres = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec("secp256r1")) }
        assertTrue(CodeActivation.lire(code, autres.generateKeyPair().public) is Lecture.Invalide)
        assertTrue(CodeActivation.lire("bonjour", cles.public) is Lecture.Invalide)
    }

    @Test
    fun `les cles se relisent depuis leur forme texte`() {
        val publique = CodeActivation.clePublique(Base64.getEncoder().encodeToString(cles.public.encoded))
        val privee = CodeActivation.clePrivee(Base64.getEncoder().encodeToString(cles.private.encoded))
        assertEquals(Lecture.Valide(contenu), CodeActivation.lire(CodeActivation.signer(contenu, privee), publique))
    }

    @Test
    fun `identifiant ecrit, relu et retrouve dans un message`() {
        repeat(100) {
            val id = Identifiant.nouveau()
            assertEquals(id, Identifiant.ecrire(Identifiant.octets(id)))
            assertEquals(id, Identifiant.trouver("Identifiant : ${id.lowercase()} merci"))
        }
        assertTrue(Identifiant.memes("k7f2 9qxm", "K7F2-9QXM"))
        assertTrue(Identifiant.memes("K7F2-9QXO", "K7F2-9QX0"))
        assertNull(Identifiant.normaliser("K7F2-9QX"))
    }

    @Test
    fun `la demande du client se relit dans le generateur`() {
        Formule.entries.forEach { f ->
            val lue = MessagesAbonnement.lire(MessagesAbonnement.demande(f, "K7F2-9QXM", "PP2612.1234.A5"))
            assertEquals(DemandeLue("K7F2-9QXM", f, "PP2612.1234.A5"), lue)
        }
        assertEquals("2 370 FCFA", Formule.TRIMESTRE.prix)
        assertEquals("790 FCFA", Formule.MOIS.prix)
        assertEquals(Formule.AN, Formule.citee("je veux 12 mois svp"))
        assertNull(MessagesAbonnement.lire("bonjour").formule)
    }
}
