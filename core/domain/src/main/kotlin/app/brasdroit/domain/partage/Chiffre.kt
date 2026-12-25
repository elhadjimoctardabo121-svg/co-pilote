package app.brasdroit.domain.partage

import java.security.GeneralSecurityException
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.spec.ECGenParameterSpec
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyAgreement
import javax.crypto.Mac
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Le chiffrement du partage, avec les seules briques standard de Java et d'Android : AES-256-GCM pour les enveloppes,
 * accord de clés ECDH sur P-256, dérivation HKDF-SHA-256. Les clés circulent ici en texte (base 64 ou hexadécimal).
 */
object Chiffre {
    private const val VERSION: Byte = 1
    private const val NONCE = 12
    private const val TAG_BITS = 128
    private const val CLE = 32
    private const val COURBE = "secp256r1"

    /** Taille et début communs à toutes les clés publiques P-256 : tout le reste est refusé. */
    private const val TAILLE_PUBLIQUE = 91
    private const val ENTETE_PUBLIQUE = 27
    private val hasard = SecureRandom()

    fun aleatoire(taille: Int = CLE): String = Octets.hex(ByteArray(taille).also(hasard::nextBytes))

    fun empreinte(octets: ByteArray): ByteArray = MessageDigest.getInstance("SHA-256").digest(octets)

    /** La boîte qui correspond à une clé de retrait ; le serveur fait le même calcul. */
    fun boite(cleBoite: String): String = Octets.hex(empreinte(cleBoite.toByteArray(Charsets.UTF_8)))

    /** Une paire de clés neuve : (privée, publique). */
    fun paire(): Pair<String, String> {
        val p = KeyPairGenerator.getInstance("EC").apply { initialize(ECGenParameterSpec(COURBE), hasard) }
        val cles = p.generateKeyPair()
        return Octets.b64(cles.private.encoded) to Octets.b64(cles.public.encoded)
    }

    /** Dérivation HKDF-SHA-256 (RFC 5869), 32 octets. */
    fun deriver(
        secret: ByteArray,
        sel: ByteArray,
        usage: String,
    ): ByteArray {
        val racine = hmac(if (sel.isEmpty()) ByteArray(CLE) else sel, secret)
        return hmac(racine, usage.toByteArray(Charsets.UTF_8) + 1)
    }

    /**
     * La clé du lien, identique des deux côtés. Le code d'invitation y entre comme sel : connaître le code après coup,
     * par exemple en lisant la conversation WhatsApp, ne suffit pas pour lire les tâches.
     */
    fun cleLien(
        maPrivee: String,
        maPublique: String,
        saPublique: String,
        code: String,
    ): String? =
        essayer {
            val sienne = Octets.deB64(saPublique)
            val entete = Octets.deB64(maPublique).copyOf(ENTETE_PUBLIQUE)
            require(sienne.size == TAILLE_PUBLIQUE && sienne.copyOf(ENTETE_PUBLIQUE).contentEquals(entete))
            val usine = KeyFactory.getInstance("EC")
            val accord = KeyAgreement.getInstance("ECDH")
            accord.init(usine.generatePrivate(PKCS8EncodedKeySpec(Octets.deB64(maPrivee))))
            accord.doPhase(usine.generatePublic(X509EncodedKeySpec(sienne)), true)
            val deux = listOf(maPublique, saPublique).sorted().joinToString("|")
            Octets.b64(deriver(accord.generateSecret(), Octets.deHex(code), "copilote-lien|$deux"))
        }

    /** Chiffre pour une boîte précise : l'enveloppe ne s'ouvre pas si on la dépose ailleurs. */
    fun fermer(
        cle: String,
        boite: String,
        clair: ByteArray,
    ): String {
        val nonce = ByteArray(NONCE).also(hasard::nextBytes)
        return Octets.b64(byteArrayOf(VERSION) + nonce + aes(Cipher.ENCRYPT_MODE, cle, boite, nonce).doFinal(clair))
    }

    /** `null` si l'enveloppe n'a pas été fermée avec cette clé, pour cette boîte, ou si elle a été modifiée. */
    fun ouvrir(
        cle: String,
        boite: String,
        contenu: String,
    ): ByteArray? =
        essayer {
            val o = Octets.deB64(contenu)
            require(o.size > 1 + NONCE && o[0] == VERSION)
            aes(Cipher.DECRYPT_MODE, cle, boite, o.copyOfRange(1, 1 + NONCE)).doFinal(o, 1 + NONCE, o.size - 1 - NONCE)
        }

    private fun aes(
        mode: Int,
        cle: String,
        boite: String,
        nonce: ByteArray,
    ): Cipher =
        Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(mode, SecretKeySpec(Octets.deB64(cle), "AES"), GCMParameterSpec(TAG_BITS, nonce))
            updateAAD("copilote|$VERSION|$boite".toByteArray(Charsets.UTF_8))
        }

    private fun hmac(
        cle: ByteArray,
        donnees: ByteArray,
    ): ByteArray =
        Mac.getInstance("HmacSHA256").run {
            init(SecretKeySpec(cle, "HmacSHA256"))
            doFinal(donnees)
        }

    private fun <T> essayer(bloc: () -> T): T? =
        try {
            bloc()
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
}
