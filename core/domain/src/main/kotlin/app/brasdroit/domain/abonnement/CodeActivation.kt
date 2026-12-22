package app.brasdroit.domain.abonnement

import java.security.KeyFactory
import java.security.PrivateKey
import java.security.PublicKey
import java.security.Signature
import java.security.SignatureException
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import java.util.Base64

/** Ce que dit un code : pour quel téléphone, quelle formule, et son numéro (un code ne sert qu'une fois). */
data class Contenu(
    val identifiant: String,
    val formule: Formule,
    val numero: Long,
)

/** Résultat de la lecture d'un code collé par l'utilisateur. */
sealed interface Lecture {
    data class Valide(
        val contenu: Contenu,
    ) : Lecture

    data class Invalide(
        val raison: String,
    ) : Lecture
}

/**
 * Code d'activation « CP1.… » : 11 octets (version, identifiant, formule, numéro) suivis d'une signature ECDSA P-256
 * de 64 octets, le tout en base 64 « URL » (100 caractères). Seul le générateur possède la clé privée ; l'application
 * ne contient que la clé publique, qui vérifie sans pouvoir fabriquer de code. Aucun secret dans l'application.
 */
object CodeActivation {
    const val PREFIXE = "CP1."
    private const val ALGO = "SHA256withECDSA"
    private const val VERSION = 1
    private const val TAILLE = 11
    private const val POS_FORMULE = 6
    private const val POS_NUMERO = 7
    private const val OCTETS_NUMERO = 4
    private const val MOITIE = 32
    private const val OCTET = 0xFF
    private val MOTIF = Regex("""CP1\.([A-Za-z0-9_-]{100})""")

    fun octets(c: Contenu): ByteArray {
        val b = ByteArray(TAILLE)
        b[0] = VERSION.toByte()
        Identifiant.octets(c.identifiant).copyInto(b, 1)
        b[POS_FORMULE] = c.formule.octet.toByte()
        repeat(OCTETS_NUMERO) { i ->
            b[POS_NUMERO + i] = (c.numero shr (Byte.SIZE_BITS * (OCTETS_NUMERO - 1 - i))).toByte()
        }
        return b
    }

    fun signer(
        c: Contenu,
        cle: PrivateKey,
    ): String {
        val donnees = octets(c)
        val der =
            Signature.getInstance(ALGO).run {
                initSign(cle)
                update(donnees)
                sign()
            }
        return PREFIXE + Base64.getUrlEncoder().withoutPadding().encodeToString(donnees + Der.versBrut(der, MOITIE))
    }

    /** Trouve le code dans le texte collé (espaces et retours à la ligne ignorés) et vérifie sa signature. */
    fun lire(
        texte: String,
        cle: PublicKey,
    ): Lecture {
        val brut = MOTIF.find(texte.filterNot { it.isWhitespace() })?.groupValues?.get(1)
        val octets = brut?.let { runCatching { Base64.getUrlDecoder().decode(it) }.getOrNull() }
        if (octets == null || octets.size != TAILLE + 2 * MOITIE) {
            return Lecture.Invalide("Aucun code reconnu. Collez le message reçu en entier.")
        }
        val donnees = octets.copyOfRange(0, TAILLE)
        val signature = Der.depuisBrut(octets.copyOfRange(TAILLE, octets.size), MOITIE)
        val bonne =
            try {
                Signature.getInstance(ALGO).run {
                    initVerify(cle)
                    update(donnees)
                    verify(signature)
                }
            } catch (_: SignatureException) {
                false
            }
        return if (bonne) contenu(donnees) else Lecture.Invalide("Ce code n'est pas valable.")
    }

    private fun contenu(d: ByteArray): Lecture {
        val formule = Formule.deOctet(d[POS_FORMULE].toInt())
        if (d[0].toInt() != VERSION || formule == null) {
            return Lecture.Invalide("Ce code vient d'une version plus récente : mettez CO-PILOTE à jour.")
        }
        var numero = 0L
        repeat(
            OCTETS_NUMERO,
        ) { numero = (numero shl Byte.SIZE_BITS) or (d[POS_NUMERO + it].toLong() and OCTET.toLong()) }
        val identifiant = Identifiant.ecrire(d.copyOfRange(1, 1 + Identifiant.OCTETS))
        return Lecture.Valide(Contenu(identifiant, formule, numero))
    }

    fun clePublique(base64: String): PublicKey =
        KeyFactory.getInstance("EC").generatePublic(X509EncodedKeySpec(Base64.getDecoder().decode(base64)))

    fun clePrivee(base64: String): PrivateKey =
        KeyFactory.getInstance("EC").generatePrivate(PKCS8EncodedKeySpec(Base64.getDecoder().decode(base64)))
}

/** Passage entre la signature DER de Java et la forme brute r‖s, plus courte, écrite dans le code. */
internal object Der {
    private const val SEQUENCE = 0x30
    private const val ENTIER = 0x02
    private const val OCTET = 0xFF
    private const val SIGNE = 0x80

    fun versBrut(
        der: ByteArray,
        taille: Int,
    ): ByteArray {
        var i = 2
        val r = der.copyOfRange(i + 2, i + 2 + (der[i + 1].toInt() and OCTET))
        i += 2 + r.size
        val s = der.copyOfRange(i + 2, i + 2 + (der[i + 1].toInt() and OCTET))
        return aTaille(r, taille) + aTaille(s, taille)
    }

    fun depuisBrut(
        brut: ByteArray,
        taille: Int,
    ): ByteArray {
        val r = entier(brut.copyOfRange(0, taille))
        val s = entier(brut.copyOfRange(taille, 2 * taille))
        return byteArrayOf(SEQUENCE.toByte(), (r.size + s.size).toByte()) + r + s
    }

    private fun aTaille(
        v: ByteArray,
        taille: Int,
    ): ByteArray {
        val sansZeros = v.dropWhile { it.toInt() == 0 }.toByteArray()
        return ByteArray(taille - sansZeros.size) + sansZeros
    }

    private fun entier(v: ByteArray): ByteArray {
        var b = v.dropWhile { it.toInt() == 0 }.toByteArray()
        if (b.isEmpty()) b = byteArrayOf(0)
        if (b[0].toInt() and SIGNE != 0) b = byteArrayOf(0) + b
        return byteArrayOf(ENTIER.toByte(), b.size.toByte()) + b
    }
}
