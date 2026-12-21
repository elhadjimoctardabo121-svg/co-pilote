package app.brasdroit.aide

import android.content.Context
import android.util.Log
import app.brasdroit.BuildConfig
import app.brasdroit.domain.aide.AideIA
import app.brasdroit.domain.banque.BanqueQuestions
import app.brasdroit.domain.voix.Reponses
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Commande « aide » : un résumé de ce que CO-PILOTE sait faire, rédigé par une IA à travers un relais
 * (la clé d'IA est sur le relais, jamais dans l'application). Rien de personnel n'est envoyé (voir [AideIA]).
 * Gardé une fois par version et par langue ; sans réseau, sans relais ou hors quota : le texte d'aide fixe.
 */
@Singleton
class AideEnLigne
    @Inject
    constructor(
        @ApplicationContext contexte: Context,
    ) {
        private val memoire = contexte.getSharedPreferences("aide", Context.MODE_PRIVATE)

        suspend fun texte(): String {
            val cle = "v${BuildConfig.VERSION_CODE}-fr"
            memoire.getString(cle, null)?.let { return it }
            if (BuildConfig.RELAIS_AIDE.isBlank()) return Reponses.AIDE
            val recu = withContext(Dispatchers.IO) { demander() } ?: return Reponses.AIDE
            memoire
                .edit()
                .clear()
                .putString(APPAREIL, appareil())
                .putString(cle, recu)
                .apply()
            return recu
        }

        private fun demander(): String? {
            val corps = AideIA.requete("Que sais-tu faire ?", BanqueQuestions.categories, BuildConfig.VERSION_NAME)
            val lien = URL(BuildConfig.RELAIS_AIDE).openConnection() as HttpURLConnection
            return try {
                lien.requestMethod = "POST"
                lien.connectTimeout = DELAI_MS
                lien.readTimeout = DELAI_MS
                lien.doOutput = true
                lien.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                // Identifiant tiré au hasard, propre à cette installation : sert seulement à limiter les appels.
                lien.setRequestProperty("X-Appareil", appareil())
                lien.outputStream.use { it.write(corps.toByteArray(Charsets.UTF_8)) }
                if (lien.responseCode != HttpURLConnection.HTTP_OK) {
                    null
                } else {
                    AideIA.lire(lien.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() })
                }
            } catch (e: IOException) {
                Log.i("AideEnLigne", "Relais injoignable, aide fixe : ${e.javaClass.simpleName}")
                null
            } finally {
                lien.disconnect()
            }
        }

        private fun appareil(): String =
            memoire.getString(APPAREIL, null) ?: UUID.randomUUID().toString().also {
                memoire.edit().putString(APPAREIL, it).apply()
            }

        private companion object {
            const val APPAREIL = "appareil"
            const val DELAI_MS = 6_000
        }
    }
