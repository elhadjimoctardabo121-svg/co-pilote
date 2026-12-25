package app.brasdroit.domain.partage

import java.math.BigInteger

/**
 * Le code envoyé une fois par WhatsApp : 128 bits tirés au hasard et 12 bits de contrôle, en base 32 sans lettres
 * ambiguës, « CP-7K2F-… » (7 groupes de 4). Il sert à une seule liaison ; les tâches sont chiffrées avec une autre clé.
 */
object CodeInvitation {
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private const val OCTETS = 16
    private const val CONTROLE_BITS = 12
    private const val CARACTERES = 28
    private const val GROUPE = 4
    private const val BASE = 32
    private val MOTIF = Regex("""CP[\s-]*((?:[0-9A-Z]{4}[\s-]*){6}[0-9A-Z]{4})(?![0-9A-Z])""")

    fun nouveau(): String = Chiffre.aleatoire(OCTETS)

    /** Le secret (hexadécimal) écrit pour être envoyé et lu. */
    fun ecrire(secret: String): String {
        var v = BigInteger(secret, 16).shiftLeft(CONTROLE_BITS).or(BigInteger.valueOf(controle(secret)))
        val base = BigInteger.valueOf(BASE.toLong())
        val car = CharArray(CARACTERES)
        for (i in CARACTERES - 1 downTo 0) {
            car[i] = ALPHABET[v.mod(base).toInt()]
            v = v.divide(base)
        }
        return "CP-" + String(car).chunked(GROUPE).joinToString("-")
    }

    /** Trouve le code dans le message collé en entier ; `null` s'il n'y en a pas ou s'il est mal recopié. */
    fun lire(texte: String): String? =
        MOTIF.findAll(texte.uppercase()).firstNotNullOfOrNull { decoder(it.groupValues[1]) }

    /** La clé de retrait de la boîte d'invitation, et la clé qui chiffre les deux messages de présentation. */
    fun cleBoite(secret: String): String =
        Octets.hex(Chiffre.deriver(Octets.deHex(secret), ByteArray(0), "copilote-invitation-boite"))

    fun cleMessages(secret: String): String =
        Octets.b64(Chiffre.deriver(Octets.deHex(secret), ByteArray(0), "copilote-invitation-cle"))

    private fun decoder(groupes: String): String? {
        val chiffres =
            groupes.filter { it.isLetterOrDigit() }.map {
                when (it) {
                    'O' -> 0
                    'I', 'L' -> 1
                    else -> ALPHABET.indexOf(it)
                }
            }
        if (chiffres.any { it < 0 }) return null
        val v =
            chiffres.fold(BigInteger.ZERO) { a, c ->
                a.multiply(BigInteger.valueOf(BASE.toLong())) +
                    c.toBigInteger()
            }
        val secret = v.shiftRight(CONTROLE_BITS).toString(16).padStart(OCTETS * 2, '0')
        val bon = v.mod(BigInteger.ONE.shiftLeft(CONTROLE_BITS)).toLong() == controle(secret)
        return secret.takeIf { bon && it.length == OCTETS * 2 }
    }

    private fun controle(secret: String): Long =
        BigInteger(1, Chiffre.empreinte(Octets.deHex(secret)).copyOf(2)).shiftRight(GROUPE).toLong()
}
