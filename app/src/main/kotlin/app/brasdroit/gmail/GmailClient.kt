package app.brasdroit.gmail

import app.brasdroit.domain.courriel.Courriel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton

/** Le jeton a été refusé (expiré ou révoqué) : il faut se reconnecter. */
class GmailRefuse : IOException("Connexion Gmail refusée ou expirée.")

/**
 * Lecture seule de la boîte de réception : liste des derniers messages puis, pour chacun, l'expéditeur, l'objet et
 * le résumé fourni par Gmail. Le corps complet et les pièces jointes ne sont jamais demandés.
 * Seul l'hôte gmail.googleapis.com est contacté, en HTTPS.
 */
@Singleton
class GmailClient
    @Inject
    constructor(
        private val acces: GmailAcces,
    ) {
        suspend fun recents(): List<Courriel> =
            withContext(Dispatchers.IO) {
                val jeton = acces.jeton() ?: throw GmailRefuse()
                val requete = enc("in:inbox newer_than:$JOURS" + "d")
                val liste = get("$RACINE/messages?maxResults=$MAX&q=$requete", jeton)
                GmailJson.identifiants(liste).mapNotNull { id ->
                    GmailJson.courriel(get("$RACINE/messages/${enc(id)}?format=metadata$CHAMPS", jeton))
                }
            }

        /**
         * Identifiants des messages non lus de la boîte de réception, sans rien lire d'eux : ni expéditeur, ni objet,
         * ni texte. Sert seulement à dire « vous avez N nouveaux e-mails ».
         */
        suspend fun nonLusIds(): List<String> =
            withContext(Dispatchers.IO) {
                val jeton = acces.jeton() ?: throw GmailRefuse()
                val requete = enc("in:inbox is:unread newer_than:1d")
                GmailJson.identifiants(get("$RACINE/messages?maxResults=$MAX&q=$requete&fields=messages/id", jeton))
            }

        private fun get(
            adresse: String,
            jeton: String,
        ): String {
            val url = URL(adresse)
            require(url.protocol == "https" && url.host == HOTE) { "Hôte non autorisé." }
            val connexion = url.openConnection() as HttpURLConnection
            try {
                connexion.connectTimeout = DELAI_MS
                connexion.readTimeout = DELAI_MS
                connexion.setRequestProperty("Authorization", "Bearer $jeton")
                connexion.setRequestProperty("Accept", "application/json")
                return when (val code = connexion.responseCode) {
                    HttpURLConnection.HTTP_OK -> connexion.inputStream.bufferedReader().use { it.readText() }
                    HttpURLConnection.HTTP_UNAUTHORIZED, HttpURLConnection.HTTP_FORBIDDEN -> throw GmailRefuse()
                    else -> throw IOException("Gmail a répondu $code.")
                }
            } finally {
                connexion.disconnect()
            }
        }

        private fun enc(texte: String) = URLEncoder.encode(texte, "UTF-8")

        private companion object {
            const val HOTE = "gmail.googleapis.com"
            const val RACINE = "https://$HOTE/gmail/v1/users/me"
            const val JOURS = 7
            const val MAX = 20
            const val DELAI_MS = 15_000
            const val CHAMPS =
                "&metadataHeaders=From&metadataHeaders=Subject&fields=id,internalDate,snippet,payload/headers"
        }
    }
