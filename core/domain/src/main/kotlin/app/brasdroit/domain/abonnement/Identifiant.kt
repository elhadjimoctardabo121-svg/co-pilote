package app.brasdroit.domain.abonnement

import java.security.SecureRandom

/**
 * Identifiant d'installation : 5 octets tirés au hasard, écrits en 8 caractères (base 32 de Crockford, sans I, L, O
 * ni U pour éviter les confusions) sous la forme « K7F2-9QXM ». Il lie un code d'activation à un seul téléphone.
 */
object Identifiant {
    const val OCTETS = 5
    private const val ALPHABET = "0123456789ABCDEFGHJKMNPQRSTVWXYZ"
    private const val BITS = 5
    private const val MASQUE = 0x1F
    private const val OCTET = 0xFF
    private const val CARACTERES = 8
    private const val MOITIE = 4
    private val MOTIF = Regex("""(?<![0-9A-Z])([0-9A-HJKMNP-TV-Z]{4})-?([0-9A-HJKMNP-TV-Z]{4})(?![0-9A-Z])""")

    fun nouveau(hasard: SecureRandom = SecureRandom()): String = ecrire(ByteArray(OCTETS).also(hasard::nextBytes))

    fun ecrire(octets: ByteArray): String {
        require(octets.size == OCTETS)
        var valeur = 0L
        octets.forEach { valeur = (valeur shl Byte.SIZE_BITS) or (it.toLong() and OCTET.toLong()) }
        val car = (CARACTERES - 1 downTo 0).map { ALPHABET[((valeur shr (it * BITS)) and MASQUE.toLong()).toInt()] }
        val brut = car.joinToString("")
        return brut.take(MOITIE) + "-" + brut.drop(MOITIE)
    }

    fun octets(identifiant: String): ByteArray {
        val brut = normaliser(identifiant) ?: throw IllegalArgumentException("Identifiant illisible")
        var valeur = 0L
        brut.forEach { valeur = (valeur shl BITS) or ALPHABET.indexOf(it).toLong() }
        return ByteArray(OCTETS) { i -> (valeur shr (Byte.SIZE_BITS * (OCTETS - 1 - i))).toByte() }
    }

    /** « k7f2 9qxm », « K7F29QXM », « K7F2-9QXM » donnent « K7F29QXM » ; O → 0, I et L → 1. `null` si illisible. */
    fun normaliser(texte: String): String? {
        val t =
            texte
                .uppercase()
                .filter { it.isLetterOrDigit() }
                .map {
                    when (it) {
                        'O' -> '0'
                        'I', 'L' -> '1'
                        else -> it
                    }
                }.joinToString("")
        return t.takeIf { it.length == CARACTERES && it.all { c -> c in ALPHABET } }
    }

    /** Premier identifiant trouvé dans un message, sous la forme « K7F2-9QXM », ou `null`. */
    fun trouver(texte: String): String? =
        MOTIF.find(texte.uppercase())?.let { "${it.groupValues[1]}-${it.groupValues[2]}" }

    fun memes(
        a: String,
        b: String,
    ): Boolean = normaliser(a) != null && normaliser(a) == normaliser(b)
}
