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
import org.json.JSONException
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

enum class EtatGmail { NON_CONFIGURE, DECONNECTE, CONNECTE }

/**
 * Connexion à Gmail, en lecture seule (`gmail.readonly`), par OAuth 2.0 avec PKCE dans le navigateur du téléphone :
 * l'application ne voit jamais votre mot de passe. Pas de secret client (client Android). Plusieurs comptes peuvent
 * être connectés : chacun a son état de connexion, chiffré à part par [CoffreJetons], et « Retirer » révoque puis
 * efface celui-là seulement.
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
        private val etats: MutableMap<String, AuthState> =
            coffre
                .comptes()
                .mapNotNull { c -> relire(c)?.let { c to it } }
                .toMap()
                .toMutableMap()
        private val _comptes = MutableStateFlow(etats.keys.sorted())
        private val _statut = MutableStateFlow(calculer())
        val statut: StateFlow<EtatGmail> = _statut

        /** Adresses des comptes connectés. */
        val comptes: StateFlow<List<String>> = _comptes

        private fun relire(compte: String): AuthState? =
            coffre.lire(compte)?.let { runCatching { AuthState.jsonDeserialize(it) }.getOrNull() }

        private fun calculer(): EtatGmail =
            when {
                BuildConfig.GMAIL_CLIENT_ID.isBlank() -> EtatGmail.NON_CONFIGURE
                etats.values.any { it.isAuthorized } -> EtatGmail.CONNECTE
                else -> EtatGmail.DECONNECTE
            }

        private fun publier() {
            _comptes.value = etats.keys.sorted()
            _statut.value = calculer()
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
                    // Sans cela, Google reprendrait le compte déjà connecté au lieu de proposer d'en ajouter un autre.
                    .setPrompt(AuthorizationRequest.Prompt.SELECT_ACCOUNT)
                    .build()
            return service.getAuthorizationRequestIntent(requete)
        }

        /**
         * Termine la connexion avec la réponse du navigateur et renvoie l'adresse du compte ajouté, ou `null` en
         * cas d'échec ou d'annulation. L'adresse vient de Gmail lui-même (profil), jamais d'une saisie.
         */
        suspend fun terminerConnexion(retour: Intent): ResultatConnexion {
            val reponse = AuthorizationResponse.fromIntent(retour)
            val erreur = AuthorizationException.fromIntent(retour)
            val nouvel = AuthState(reponse, erreur)
            if (reponse == null) {
                Log.w(TAG, "Connexion non terminée (code ${erreur?.code}, ${erreur?.error})")
                return if (erreur?.error == "access_denied") ResultatConnexion.REFUSEE else ResultatConnexion.ANNULEE
            }
            val ok =
                suspendCancellableCoroutine { suite ->
                    service.performTokenRequest(reponse.createTokenExchangeRequest()) { jetons, ex ->
                        nouvel.update(jetons, ex)
                        suite.resume(jetons != null && ex == null)
                    }
                }
            if (!ok) {
                Log.w(TAG, "Échange de jetons refusé")
                return ResultatConnexion.ECHANGE_ECHOUE
            }
            val adresse = nouvel.accessToken?.let { adresseDe(it) } ?: "compte ${etats.size + 1}"
            garder(adresse, nouvel)
            return ResultatConnexion.REUSSIE
        }

        /** Jeton d'accès valable (renouvelé au besoin) pour [compte], ou `null` si la connexion est perdue. */
        suspend fun jeton(compte: String): String? {
            val courant = etats[compte] ?: return null
            val jeton =
                suspendCancellableCoroutine { suite ->
                    courant.performActionWithFreshTokens(service) { acces, _, ex ->
                        suite.resume(if (ex == null) acces else null)
                    }
                }
            garder(compte, courant)
            if (jeton == null) Log.w(TAG, "Jeton non renouvelable")
            return jeton
        }

        /** Révoque l'accès de [compte] chez Google (au mieux) puis l'efface en local, sans toucher aux autres. */
        suspend fun deconnecter(compte: String) {
            val jeton = etats[compte]?.let { it.refreshToken ?: it.accessToken }
            etats.remove(compte)
            coffre.effacer(compte)
            publier()
            if (jeton != null) withContext(Dispatchers.IO) { revoquer(jeton) }
        }

        private fun garder(
            compte: String,
            nouvel: AuthState,
        ) {
            etats[compte] = nouvel
            coffre.ecrire(compte, nouvel.jsonSerializeString())
            publier()
        }

        /** Adresse du compte, lue dans son profil Gmail (seul champ demandé). `null` si le réseau échoue. */
        private suspend fun adresseDe(jeton: String): String? =
            withContext(Dispatchers.IO) {
                try {
                    val url = URL(PROFIL)
                    require(url.protocol == "https" && url.host == "gmail.googleapis.com") { "Hôte non autorisé." }
                    val c = url.openConnection() as HttpURLConnection
                    try {
                        c.connectTimeout = DELAI_MS
                        c.readTimeout = DELAI_MS
                        c.setRequestProperty("Authorization", "Bearer $jeton")
                        if (c.responseCode != HttpURLConnection.HTTP_OK) {
                            null
                        } else {
                            JSONObject(c.inputStream.bufferedReader().use { it.readText() })
                                .optString("emailAddress")
                                .ifBlank { null }
                        }
                    } finally {
                        c.disconnect()
                    }
                } catch (e: java.io.IOException) {
                    Log.w(TAG, "Profil illisible (${e.javaClass.simpleName})")
                    null
                } catch (e: JSONException) {
                    Log.w(TAG, "Profil illisible (${e.javaClass.simpleName})")
                    null
                }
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
            const val PROFIL = "https://gmail.googleapis.com/gmail/v1/users/me/profile?fields=emailAddress"
            const val REVOCATION = "https://oauth2.googleapis.com/revoke"
            const val PORTEE = "https://www.googleapis.com/auth/gmail.readonly"
            const val DELAI_MS = 15_000
        }
    }

/** Issue d'une tentative de connexion à Gmail, pour dire à l'utilisateur quoi faire. */
enum class ResultatConnexion {
    REUSSIE,

    /** Onglet Google fermé avant la fin : souvent arrêté sur l'alerte « application non validée ». */
    ANNULEE,

    /** Google a refusé (accès non accordé, ou limite de 100 utilisateurs atteinte). */
    REFUSEE,

    /** Google a accepté mais l'échange final a échoué (réseau). */
    ECHANGE_ECHOUE,
}
