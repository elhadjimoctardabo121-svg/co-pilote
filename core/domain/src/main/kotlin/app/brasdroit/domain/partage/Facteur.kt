package app.brasdroit.domain.partage

/** Une enveloppe relevée dans une boîte. */
data class Enveloppe(
    val id: Long,
    val boite: String,
    val contenu: String,
)

enum class Depot {
    FAIT,

    /** Le serveur ne prendra jamais cette enveloppe : inutile d'insister. */
    REFUSE,

    /** Pas de réseau, ou serveur occupé : on réessaiera. */
    PLUS_TARD,
}

/**
 * Le serveur, vu comme un facteur : il ne voit que des boîtes et des enveloppes chiffrées. Changer de serveur, c'est
 * écrire une autre version de cette interface ; rien d'autre ne bouge.
 */
interface Facteur {
    suspend fun deposer(
        boite: String,
        contenu: String,
    ): Depot

    /** Les plus anciennes enveloppes des boîtes dont on présente la clé ; `null` si le serveur est injoignable. */
    suspend fun relever(cles: List<String>): List<Enveloppe>?

    suspend fun effacer(
        cles: List<String>,
        ids: List<Long>,
    ): Boolean

    companion object {
        /** Ce que le serveur accepte et rend au plus en une fois (voir serveur/partage.sql). */
        const val CLES_MAX = 30
        const val LOT = 50
    }
}
