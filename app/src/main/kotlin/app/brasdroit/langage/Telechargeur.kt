package app.brasdroit.langage

import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest

/**
 * Téléchargement d'un fichier public, déclenché par l'utilisateur. HTTPS obligatoire, redirections suivies à la main :
 * chaque adresse rencontrée doit être sur un hôte autorisé, sinon le téléchargement est refusé. Aucune donnée de
 * l'utilisateur n'est envoyée. Renvoie le SHA-256 de ce qui a été reçu.
 */
internal object Telechargeur {
    private const val DELAI_MS = 20_000
    private const val SAUTS_MAX = 5
    private const val TAMPON = 1 shl 16
    private const val POURCENT = 100L

    private val REDIRECTIONS = setOf(301, 302, 303, 307, 308)

    fun descendre(
        adresse: String,
        cible: File,
        hoteAutorise: (String) -> Boolean,
        progression: (Int) -> Unit,
    ): String {
        var url = URL(adresse)
        repeat(SAUTS_MAX) {
            if (url.protocol != "https" || !hoteAutorise(url.host)) throw IOException("hôte non autorisé")
            val connexion = url.openConnection() as HttpURLConnection
            try {
                connexion.instanceFollowRedirects = false
                connexion.connectTimeout = DELAI_MS
                connexion.readTimeout = DELAI_MS
                val code = connexion.responseCode
                if (code == HttpURLConnection.HTTP_OK) return lire(connexion, cible, progression)
                url = suivre(url, code, connexion.getHeaderField("Location"))
            } finally {
                connexion.disconnect()
            }
        }
        throw IOException("trop de redirections")
    }

    private fun suivre(
        url: URL,
        code: Int,
        lieu: String?,
    ): URL {
        if (code !in REDIRECTIONS || lieu == null) throw IOException("code $code")
        return URL(url, lieu)
    }

    private fun lire(
        connexion: HttpURLConnection,
        cible: File,
        progression: (Int) -> Unit,
    ): String {
        val somme = MessageDigest.getInstance("SHA-256")
        val total = connexion.contentLengthLong.coerceAtLeast(1L)
        connexion.inputStream.use { entree ->
            cible.outputStream().use { sortie ->
                val tampon = ByteArray(TAMPON)
                var recu = 0L
                var n = entree.read(tampon)
                while (n >= 0) {
                    somme.update(tampon, 0, n)
                    sortie.write(tampon, 0, n)
                    recu += n
                    progression((recu * POURCENT / total).toInt().coerceAtMost(POURCENT.toInt()))
                    n = entree.read(tampon)
                }
            }
        }
        return somme.digest().joinToString("") { "%02x".format(it) }
    }
}
