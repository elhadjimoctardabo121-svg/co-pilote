package app.brasdroit.domain.abonnement

import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.util.Properties

/** Sur la machine du vendeur seulement : la clé privée du générateur va avec la clé publique de CO-PILOTE. */
class CleAbonnementTest {
    @Test
    fun `la cle privee du generateur correspond a la cle publique de l'application`() {
        val fichier =
            generateSequence(File("").absoluteFile) { it.parentFile }
                .map { File(it, "cle-abonnement.properties") }
                .firstOrNull { it.exists() }
        assumeTrue("cle-abonnement.properties absent : test sauté", fichier != null)
        val privee = Properties().apply { fichier!!.inputStream().use { load(it) } }.getProperty("privee")
        val contenu = Contenu("K7F2-9QXM", Formule.AN, 42)
        val code = CodeActivation.signer(contenu, CodeActivation.clePrivee(privee))
        assertEquals(
            Lecture.Valide(contenu),
            CodeActivation.lire(code, CodeActivation.clePublique(CleAbonnement.PUBLIQUE)),
        )
    }
}
