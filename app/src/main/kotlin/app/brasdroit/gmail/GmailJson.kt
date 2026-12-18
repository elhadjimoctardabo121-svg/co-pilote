package app.brasdroit.gmail

import app.brasdroit.domain.courriel.Courriel
import org.json.JSONException
import org.json.JSONObject
import java.time.Instant

/** Lecture des réponses de l'API Gmail. Une réponse mal formée donne `null` ou une liste vide, jamais une erreur. */
object GmailJson {
    fun identifiants(json: String): List<String> =
        try {
            val messages = JSONObject(json).optJSONArray("messages")
            (0 until (messages?.length() ?: 0)).mapNotNull {
                messages
                    ?.optJSONObject(
                        it,
                    )?.optString("id")
                    ?.ifBlank { null }
            }
        } catch (_: JSONException) {
            emptyList()
        }

    fun courriel(json: String): Courriel? =
        try {
            val o = JSONObject(json)
            val id = o.optString("id").ifBlank { null }
            val ms = o.optString("internalDate").toLongOrNull()
            val en = o.optJSONObject("payload")?.optJSONArray("headers")
            val entetes =
                (0 until (en?.length() ?: 0))
                    .mapNotNull { en?.optJSONObject(it) }
                    .associate { it.optString("name").lowercase() to it.optString("value") }
            if (id == null || ms == null) {
                null
            } else {
                Courriel(
                    id = id,
                    expediteur = entetes["from"].orEmpty(),
                    objet = entetes["subject"].orEmpty(),
                    recuLe = Instant.ofEpochMilli(ms),
                    extrait = decoder(o.optString("snippet")),
                )
            }
        } catch (_: JSONException) {
            null
        }

    /** Le résumé Gmail contient quelques entités HTML ; on les décode, sans interpréter autre chose. */
    private fun decoder(texte: String): String =
        texte
            .replace("&#39;", "'")
            .replace("&quot;", "\"")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&amp;", "&")
}
