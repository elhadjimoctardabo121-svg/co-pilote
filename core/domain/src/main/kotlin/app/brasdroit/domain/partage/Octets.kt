package app.brasdroit.domain.partage

import java.util.Base64

/** Écriture des octets en texte : hexadécimal ou base 64. */
object Octets {
    fun hex(octets: ByteArray): String = octets.joinToString("") { "%02x".format(it) }

    fun deHex(texte: String): ByteArray = texte.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    fun b64(octets: ByteArray): String = Base64.getEncoder().encodeToString(octets)

    fun deB64(texte: String): ByteArray = Base64.getDecoder().decode(texte)
}
