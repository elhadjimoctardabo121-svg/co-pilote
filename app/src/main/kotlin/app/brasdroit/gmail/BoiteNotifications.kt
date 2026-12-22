package app.brasdroit.gmail

import android.app.Notification
import android.content.ComponentName
import android.content.Context
import android.service.notification.StatusBarNotification
import androidx.core.app.NotificationManagerCompat
import app.brasdroit.domain.courriel.Courriel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * E-mails vus dans les notifications de l'application Gmail du téléphone : expéditeur, objet et début du message,
 * tels que Gmail les affiche. Aucune connexion Google : tous les comptes présents dans Gmail sont couverts. Les
 * notifications des autres applications sont ignorées sur-le-champ, jamais gardées. Tout reste sur le téléphone.
 */
@Singleton
class BoiteNotifications
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
    ) {
        private val fichier = File(contexte.filesDir, "courriels-notifications.json")
        private val actifs = mutableSetOf<String>()
        private val _recus = MutableStateFlow(lire())

        /** Les e-mails reçus récemment (au plus [MAX], sur [JOURS] jours), du plus récent au plus ancien. */
        val recus: StateFlow<List<Courriel>> = _recus

        /** Vrai si l'utilisateur a accordé à CO-PILOTE l'« Accès aux notifications ». */
        fun autorise(): Boolean =
            NotificationManagerCompat.getEnabledListenerPackages(contexte).contains(contexte.packageName)

        fun composant() = ComponentName(contexte, LecteurNotifications::class.java)

        fun recents(): List<Courriel> = _recus.value

        /** Identifiants des e-mails dont la notification est encore affichée : non lus (ou non balayés). */
        @Synchronized
        fun nonLusIds(): List<String> = actifs.toList()

        @Synchronized
        fun synchroniser(affichees: Array<StatusBarNotification>) {
            actifs.clear()
            affichees.forEach(::recevoir)
        }

        @Synchronized
        fun recevoir(sbn: StatusBarNotification) {
            val c = courrielDe(sbn) ?: return
            actifs += c.id
            val liste =
                (listOf(c) + _recus.value.filter { it.id != c.id })
                    .filter { it.recuLe.isAfter(Instant.now().minus(Duration.ofDays(JOURS))) }
                    .take(MAX)
            _recus.value = liste
            ecrire(liste)
        }

        @Synchronized
        fun retirer(sbn: StatusBarNotification) {
            actifs -= idDe(sbn)
        }

        private fun lire(): List<Courriel> =
            runCatching {
                val t = JSONArray(fichier.readText())
                (0 until t.length()).map { i ->
                    val o = t.getJSONObject(i)
                    Courriel(
                        o.getString("id"),
                        o.getString("de"),
                        o.getString("objet"),
                        Instant.ofEpochMilli(o.getLong("le")),
                        o.getString("extrait"),
                    )
                }
            }.getOrDefault(emptyList())

        private fun ecrire(liste: List<Courriel>) {
            val t = JSONArray()
            liste.forEach {
                t.put(
                    JSONObject()
                        .put("id", it.id)
                        .put("de", it.expediteur)
                        .put("objet", it.objet)
                        .put("le", it.recuLe.toEpochMilli())
                        .put("extrait", it.extrait),
                )
            }
            fichier.writeText(t.toString())
        }

        companion object {
            private const val MAX = 100
            private const val JOURS = 14L
            private val GMAIL = setOf("com.google.android.gm", "com.google.android.gm.lite")

            private fun idDe(sbn: StatusBarNotification) = "notif:${sbn.key}"

            /** Un e-mail par notification Gmail ; le résumé de groupe (« 3 nouveaux messages ») est ignoré. */
            fun courrielDe(sbn: StatusBarNotification): Courriel? {
                if (sbn.packageName !in GMAIL) return null
                val n = sbn.notification
                if (n.flags and Notification.FLAG_GROUP_SUMMARY != 0) return null
                val e = n.extras
                val de =
                    e
                        .getCharSequence(Notification.EXTRA_TITLE)
                        ?.toString()
                        ?.trim()
                        .orEmpty()
                val objet =
                    e
                        .getCharSequence(Notification.EXTRA_TEXT)
                        ?.toString()
                        ?.trim()
                        .orEmpty()
                if (de.isEmpty() && objet.isEmpty()) return null
                val long =
                    e
                        .getCharSequence(Notification.EXTRA_BIG_TEXT)
                        ?.toString()
                        ?.trim()
                        .orEmpty()
                val extrait = long.removePrefix(objet).trim().ifEmpty { long }
                val quand = if (n.`when` > 0) n.`when` else sbn.postTime
                return Courriel(idDe(sbn), de, objet, Instant.ofEpochMilli(quand), extrait)
            }
        }
    }
