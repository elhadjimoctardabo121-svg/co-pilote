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
        private val boite: BoiteNotifications,
    ) {
        /**
         * Les derniers e-mails : ceux vus dans les notifications Gmail du téléphone, plus ceux des comptes connectés
         * (version avec connexion Google). Les identifiants sont préfixés par la source.
         */
        suspend fun recents(): List<Courriel> =
            boite.recents() + parComptes { compte, jeton -> recentsDe(compte, jeton) }

        /**
         * Identifiants des messages non lus de la boîte de réception, sans rien lire d'eux : ni expéditeur, ni objet,
         * ni texte. Sert seulement à dire « vous avez N nouveaux e-mails ».
         */
        suspend fun nonLusIds(): List<String> =
            boite.nonLusIds() + parComptes { compte, jeton -> nonLusDe(compte, jeton) }

        /** Comptes connectés s'il y en a ; sans compte, rien, sauf si aucune source n'est disponible du tout. */
        private suspend fun <T> parComptes(travail: suspend (String, String) -> List<T>): List<T> {
            if (acces.comptes.value.isEmpty()) {
                if (boite.autorise()) return emptyList()
                throw GmailRefuse()
            }
            return try {
                chaqueCompte(travail)
            } catch (e: IOException) {
                // Les notifications suffisent : un compte injoignable ne bloque pas la lecture.
                if (boite.autorise()) emptyList() else throw e
            }
        }

        /** Un compte qui échoue n'empêche pas les autres ; on ne signale l'échec que si tous échouent. */
        private suspend fun <T> chaqueCompte(travail: suspend (String, String) -> List<T>): List<T> =
            withContext(Dispatchers.IO) {
                val comptes = acces.comptes.value
                if (comptes.isEmpty()) throw GmailRefuse()
                var echec: IOException? = null
                val resultats =
                    comptes.mapNotNull { compte ->
                        try {
                            travail(compte, acces.jeton(compte) ?: throw GmailRefuse())
                        } catch (e: IOException) {
                            echec = e
                            null
                        }
                    }
                if (resultats.isEmpty()) throw echec ?: GmailRefuse()
                resultats.flatten()
            }

        private fun recentsDe(
            compte: String,
            jeton: String,
        ): List<Courriel> {
            val requete = enc("in:inbox newer_than:$JOURS" + "d")
            val liste = get("$RACINE/messages?maxResults=$MAX&q=$requete", jeton)
            return GmailJson.identifiants(liste).mapNotNull { id ->
                GmailJson
                    .courriel(get("$RACINE/messages/${enc(id)}?format=metadata$CHAMPS", jeton))
                    ?.let { it.copy(id = "$compte/${it.id}") }
            }
        }

        private fun nonLusDe(
            compte: String,
            jeton: String,
        ): List<String> {
            val requete = enc("in:inbox is:unread newer_than:1d")
            return GmailJson
                .identifiants(get("$RACINE/messages?maxResults=$MAX&q=$requete&fields=messages/id", jeton))
                .map { "$compte/$it" }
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
