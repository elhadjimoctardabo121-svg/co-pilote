package app.brasdroit.partage

import app.brasdroit.domain.partage.Depot
import app.brasdroit.domain.partage.Enveloppe
import app.brasdroit.domain.partage.Facteur
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Le facteur, version Supabase (voir serveur/partage.sql). [cle] est la clé publique du projet : elle ne donne droit
 * qu'à trois opérations, déposer, relever et effacer. Aucun nom, aucun identifiant de téléphone n'est envoyé.
 */
class FacteurSupabase(
    private val adresse: String,
    private val cle: String,
) : Facteur {
    private class Reponse(
        val code: Int,
        val corps: String,
    )

    override suspend fun deposer(
        boite: String,
        contenu: String,
    ): Depot {
        val r = appeler("deposer", JSONObject().put("p_boite", boite).put("p_contenu", contenu))
        return when {
            r == null -> Depot.PLUS_TARD
            r.code == HttpURLConnection.HTTP_OK -> Depot.FAIT
            r.code == HttpURLConnection.HTTP_BAD_REQUEST && FORMAT_REFUSE in r.corps -> Depot.REFUSE
            else -> Depot.PLUS_TARD
        }
    }

    override suspend fun relever(cles: List<String>): List<Enveloppe>? {
        val r = appeler("relever", JSONObject().put("p_cles", JSONArray(cles)))
        if (r?.code != HttpURLConnection.HTTP_OK) return null
        return try {
            val liste = JSONArray(r.corps)
            (0 until liste.length()).map { i ->
                val e = liste.getJSONObject(i)
                Enveloppe(e.getLong("id"), e.getString("boite"), e.getString("contenu"))
            }
        } catch (_: JSONException) {
            null
        }
    }

    override suspend fun effacer(
        cles: List<String>,
        ids: List<Long>,
    ): Boolean =
        appeler("effacer", JSONObject().put("p_cles", JSONArray(cles)).put("p_ids", JSONArray(ids)))?.code ==
            HttpURLConnection.HTTP_OK

    /** Dit au serveur quel téléphone prévenir pour ces boîtes, et pour elles seules (voir serveur/sonnette.sql). */
    suspend fun brancher(
        cles: List<String>,
        jeton: String,
    ): Boolean =
        appeler("brancher", JSONObject().put("p_cles", JSONArray(cles)).put("p_jeton", jeton))?.code ==
            HttpURLConnection.HTTP_OK

    /** `null` : serveur injoignable. */
    private suspend fun appeler(
        operation: String,
        corps: JSONObject,
    ): Reponse? =
        withContext(Dispatchers.IO) {
            val url = URL("$adresse/rest/v1/rpc/$operation")
            require(url.protocol == "https") { "Le partage exige une adresse https." }
            val lien = url.openConnection() as HttpURLConnection
            try {
                lien.requestMethod = "POST"
                lien.connectTimeout = DELAI_MS
                lien.readTimeout = DELAI_MS
                lien.instanceFollowRedirects = false
                lien.doOutput = true
                lien.setRequestProperty("Content-Type", "application/json")
                lien.setRequestProperty("apikey", cle)
                // Sans cette ligne, Android annonce le modèle du téléphone au serveur.
                lien.setRequestProperty("User-Agent", "CO-PILOTE")
                lien.outputStream.use { it.write(corps.toString().toByteArray(Charsets.UTF_8)) }
                val code = lien.responseCode
                val flux = if (code < HttpURLConnection.HTTP_BAD_REQUEST) lien.inputStream else lien.errorStream
                Reponse(code, flux?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty())
            } catch (_: IOException) {
                null
            } finally {
                lien.disconnect()
            }
        }

    private companion object {
        const val DELAI_MS = 8_000

        /** Code renvoyé par la fonction « deposer » pour une enveloppe au mauvais format. */
        const val FORMAT_REFUSE = "22023"
    }
}
