package app.brasdroit.gmail

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log
import app.brasdroit.BuildConfig
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import net.openid.appauth.AuthState
import net.openid.appauth.AuthorizationException
import net.openid.appauth.AuthorizationRequest
import net.openid.appauth.AuthorizationResponse
import net.openid.appauth.AuthorizationService
import net.openid.appauth.AuthorizationServiceConfiguration
import net.openid.appauth.ResponseTypeValues
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

enum class EtatGmail { NON_CONFIGURE, DECONNECTE, CONNECTE }

/**
 * Connexion à Gmail, en lecture seule (`gmail.readonly`), par OAuth 2.0 avec PKCE dans le navigateur du téléphone :
 * l'application ne voit jamais votre mot de passe. Pas de secret client (client Android). Les jetons sont gardés
 * chiffrés par [CoffreJetons] ; « Déconnecter » les révoque chez Google puis les efface.
 */
@Singleton
class GmailAcces
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
    ) {
        private val coffre = CoffreJetons(contexte)
        private val service by lazy { AuthorizationService(contexte) }
        private val configuration =
            AuthorizationServiceConfiguration(Uri.parse(AUTORISATION), Uri.parse(JETON))
        private var etat: AuthState? = relire()
        private val _statut = MutableStateFlow(calculer())
        val statut: StateFlow<EtatGmail> = _statut

        private fun relire(): AuthState? =
            coffre.lire()?.let { runCatching { AuthState.jsonDeserialize(it) }.getOrNull() }

        private fun calculer(): EtatGmail =
            when {
                BuildConfig.GMAIL_CLIENT_ID.isBlank() -> EtatGmail.NON_CONFIGURE
                etat?.isAuthorized == true -> EtatGmail.CONNECTE
                else -> EtatGmail.DECONNECTE
            }

        /** Intention à lancer pour ouvrir la page de connexion de Google dans le navigateur. */
        fun intentionConnexion(): Intent {
            check(statut.value != EtatGmail.NON_CONFIGURE) { "Gmail n'est pas configuré." }
            val requete =
                AuthorizationRequest
                    .Builder(
                        configuration,
                        BuildConfig.GMAIL_CLIENT_ID,
                        ResponseTypeValues.CODE,
                        Uri.parse("${BuildConfig.GMAIL_REDIRECT_SCHEME}:/oauth2redirect"),
                    ).setScope(PORTEE)
                    .build()
            return service.getAuthorizationRequestIntent(requete)
        }

        /** Termine la connexion avec la réponse du navigateur. Renvoie `false` en cas d'échec ou d'annulation. */
        suspend fun terminerConnexion(retour: Intent): Boolean {
            val reponse = AuthorizationResponse.fromIntent(retour)
            val erreur = AuthorizationException.fromIntent(retour)
            val nouvel = AuthState(reponse, erreur)
            if (reponse == null) {
                Log.w(TAG, "Connexion non terminée (code ${erreur?.code})")
                return false
            }
            val ok =
                suspendCancellableCoroutine { suite ->
                    service.performTokenRequest(reponse.createTokenExchangeRequest()) { jetons, ex ->
                        nouvel.update(jetons, ex)
                        suite.resume(jetons != null && ex == null)
                    }
                }
            if (ok) garder(nouvel) else Log.w(TAG, "Échange de jetons refusé")
            return ok
        }

        /** Jeton d'accès valable (renouvelé au besoin), ou `null` si la connexion est perdue. */
        suspend fun jeton(): String? {
            val courant = etat ?: return null
            val jeton =
                suspendCancellableCoroutine { suite ->
                    courant.performActionWithFreshTokens(service) { acces, _, ex ->
                        suite.resume(if (ex == null) acces else null)
                    }
                }
            garder(courant)
            if (jeton == null) Log.w(TAG, "Jeton non renouvelable")
            return jeton
        }

        /** Révoque l'accès chez Google (au mieux, sans réseau on efface quand même) puis efface tout en local. */
        suspend fun deconnecter() {
            val jeton = etat?.refreshToken ?: etat?.accessToken
            etat = null
            coffre.effacer()
            _statut.value = calculer()
            if (jeton != null) withContext(Dispatchers.IO) { revoquer(jeton) }
        }

        private fun garder(nouvel: AuthState) {
            etat = nouvel
            coffre.ecrire(nouvel.jsonSerializeString())
            _statut.value = calculer()
        }

        private fun revoquer(jeton: String) {
            try {
                val url = URL(REVOCATION)
                require(url.protocol == "https" && url.host == "oauth2.googleapis.com") { "Hôte non autorisé." }
                val c = url.openConnection() as HttpURLConnection
                try {
                    c.requestMethod = "POST"
                    c.doOutput = true
                    c.connectTimeout = DELAI_MS
                    c.readTimeout = DELAI_MS
                    c.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    c.outputStream.use { it.write("token=${URLEncoder.encode(jeton, "UTF-8")}".toByteArray()) }
                    Log.i(TAG, "Révocation : code ${c.responseCode}")
                } finally {
                    c.disconnect()
                }
            } catch (e: java.io.IOException) {
                Log.w(TAG, "Révocation impossible (${e.javaClass.simpleName}) ; jetons effacés en local")
            }
        }

        private companion object {
            const val TAG = "GmailAcces"
            const val AUTORISATION = "https://accounts.google.com/o/oauth2/v2/auth"
            const val JETON = "https://oauth2.googleapis.com/token"
            const val REVOCATION = "https://oauth2.googleapis.com/revoke"
            const val PORTEE = "https://www.googleapis.com/auth/gmail.readonly"
            const val DELAI_MS = 15_000
        }
    }
