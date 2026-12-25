package app.brasdroit.partage

import android.content.Context
import app.brasdroit.BuildConfig
import app.brasdroit.domain.partage.Chiffre
import com.google.android.gms.tasks.Task
import com.google.firebase.FirebaseApp
import com.google.firebase.FirebaseOptions
import com.google.firebase.messaging.FirebaseMessaging
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/**
 * La sonnette : le serveur prévient ce téléphone par Firebase (Google) dès qu'une enveloppe l'attend. Le signal est
 * vide ; Google voit seulement qu'il est passé. Rien n'est demandé à Firebase tant qu'aucune personne n'est liée.
 */
@Singleton
class Sonnette
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
        private val facteur: FacteurSupabase,
    ) {
        private val memoire = contexte.getSharedPreferences("sonnette", Context.MODE_PRIVATE)

        private val verrou = Mutex()

        @Volatile private var prochainEssai = 0L

        private val configuree =
            listOf(
                BuildConfig.SONNETTE_PROJET,
                BuildConfig.SONNETTE_APPLICATION,
                BuildConfig.SONNETTE_CLE,
                BuildConfig.SONNETTE_EXPEDITEUR,
            ).none { it.isBlank() }

        /** Vrai si le serveur sait prévenir ce téléphone pour toutes ses boîtes. */
        val branchee: Boolean get() = configuree && memoire.contains(EMPREINTE)

        /** À chaque démarrage de l'application, sans réseau : Firebase doit être prêt avant de recevoir un signal. */
        fun preparer() {
            if (!configuree || FirebaseApp.getApps(contexte).isNotEmpty()) return
            FirebaseApp.initializeApp(
                contexte,
                FirebaseOptions
                    .Builder()
                    .setProjectId(BuildConfig.SONNETTE_PROJET)
                    .setApplicationId(BuildConfig.SONNETTE_APPLICATION)
                    .setApiKey(BuildConfig.SONNETTE_CLE)
                    .setGcmSenderId(BuildConfig.SONNETTE_EXPEDITEUR)
                    .build(),
            )
        }

        /** Google vient de donner ou de changer le jeton de ce téléphone : se brancher au prochain passage. */
        fun oublier() {
            memoire.edit().clear().apply()
            prochainEssai = 0L
        }

        /**
         * Donne au serveur les boîtes à surveiller, si elles ont changé ou si la dernière fois date d'une semaine.
         * Vrai si quelque chose vient de changer : une enveloppe a pu arriver juste avant, sans sonner.
         */
        suspend fun brancher(cles: List<String>): Boolean =
            verrou.withLock {
                val maintenant = System.currentTimeMillis()
                when {
                    !configuree || maintenant < prochainEssai -> false
                    cles.isEmpty() -> {
                        if (branchee) debrancher()
                        false
                    }
                    else -> inscrire(cles, maintenant)
                }
            }

        private suspend fun inscrire(
            cles: List<String>,
            maintenant: Long,
        ): Boolean {
            // Fixé AVANT de demander : si le jeton arrive trop tard, [oublier] remet à zéro et on réessaie aussitôt.
            prochainEssai = maintenant + ATTENTE
            val jeton = FirebaseMessaging.getInstance().token.resultat()
            val empreinte = jeton?.let { Chiffre.boite(it + cles.sorted().joinToString("")) }
            val frais = maintenant - memoire.getLong(QUAND, 0L) in 0..SEMAINE
            val inchange = empreinte != null && frais && empreinte == memoire.getString(EMPREINTE, null)
            val fait = !inchange && jeton != null && facteur.brancher(cles, jeton)
            if (fait) {
                memoire
                    .edit()
                    .putString(EMPREINTE, empreinte)
                    .putLong(QUAND, maintenant)
                    .apply()
            }
            if (fait || inchange) {
                prochainEssai = 0L
            } else {
                // Pas de services Google, ou pas de réseau : le téléphone vérifie lui-même chaque minute.
                memoire.edit().clear().apply()
            }
            return fait
        }

        /** Plus personne : le serveur oublie ce téléphone, et Firebase aussi. */
        private suspend fun debrancher() {
            val jeton = FirebaseMessaging.getInstance().token.resultat() ?: return
            if (facteur.brancher(emptyList(), jeton)) {
                FirebaseMessaging.getInstance().deleteToken().resultat()
                oublier()
            }
        }

        private companion object {
            const val EMPREINTE = "empreinte"
            const val QUAND = "quand"
            val SEMAINE = Duration.ofDays(7).toMillis()
            val ATTENTE = Duration.ofMinutes(10).toMillis()
        }
    }

/** `null` si Google ne répond pas : la sonnette est un confort, jamais une condition. */
private suspend fun <T> Task<T>.resultat(): T? =
    withTimeoutOrNull(DELAI_GOOGLE_MS) {
        suspendCancellableCoroutine { suite ->
            addOnCompleteListener { suite.resume(if (it.isSuccessful) it.result else null) }
        }
    }

private const val DELAI_GOOGLE_MS = 8_000L

/** Le signal est arrivé : on relève le courrier tout de suite, application fermée ou non. */
@AndroidEntryPoint
class ServiceSonnette : FirebaseMessagingService() {
    @Inject lateinit var partage: PartageService

    @Inject lateinit var sonnette: Sonnette

    override fun onMessageReceived(message: RemoteMessage) {
        // Android laisse environ 10 secondes à ce service.
        runBlocking { withTimeoutOrNull(PASSAGE_MS) { partage.passer().join() } }
    }

    override fun onNewToken(token: String) {
        // Le premier jeton peut arriver après le délai d'attente de [Sonnette] : on se branche dès qu'il est là.
        sonnette.oublier()
        partage.passer()
    }

    private companion object {
        const val PASSAGE_MS = 9_000L
    }
}
