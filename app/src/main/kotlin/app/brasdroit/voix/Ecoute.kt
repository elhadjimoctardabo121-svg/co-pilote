package app.brasdroit.voix

import android.app.ActivityManager
import android.content.Context
import android.util.Log
import app.brasdroit.abonnement.AbonnementDepot
import app.brasdroit.abonnement.FonctionReservee
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject
import org.vosk.Model
import org.vosk.Recognizer
import org.vosk.android.RecognitionListener
import org.vosk.android.SpeechService
import java.io.IOException
import javax.inject.Inject
import javax.inject.Singleton

enum class EtatEcoute { INACTIVE, CHARGEMENT, ECOUTE, ERREUR }

/**
 * Reconnaissance vocale hors ligne. D'abord celle d'Android en mode « sur l'appareil uniquement » quand le téléphone
 * la propose (plus précise) ; sinon, ou si le français hors connexion manque, le petit Vosk livré dans l'APK.
 * Dans les deux cas le son ne quitte jamais le téléphone et n'est jamais enregistré : seul le texte est transmis.
 */
@Singleton
class Ecoute
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
        private val modele: ModeleVosk,
        private val abonnement: AbonnementDepot,
    ) {
        private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val _etat = MutableStateFlow(EtatEcoute.INACTIVE)
        val etat: StateFlow<EtatEcoute> = _etat

        private val _partiel = MutableStateFlow("")

        /** Ce que Vosk croit entendre pendant que l'on parle (affiché à l'écran). */
        val partiel: StateFlow<String> = _partiel

        private val _occupePar = MutableStateFlow<String?>(null)

        /**
         * Qui écoute en ce moment ([MICRO] ou [ENREGISTREUR]) ; `null` : personne. Un seul micro pour deux usages :
         * l'autre bouton est grisé (« écoute en cours ») au lieu de se bloquer.
         */
        val occupePar: StateFlow<String?> = _occupePar

        private var charge: Model? = null
        private val morceaux = StringBuilder()
        private var auTexteCourant: ((String) -> Unit)? = null
        private var moteurAndroid = false
        private var androidRefuse = false
        private val android =
            EcouteAndroid(
                contexte,
                RetoursEcoute(
                    surPret = { _etat.value = EtatEcoute.ECOUTE },
                    surPartiel = { _partiel.value = it },
                    surFin = { texte ->
                        val destinataire = auTexteCourant
                        arreter()
                        if (texte.isNotBlank()) destinataire?.invoke(texte)
                    },
                    surIndisponible = {
                        androidRefuse = true
                        moteurAndroid = false
                        auTexteCourant?.let { demarrerVosk(it) }
                    },
                ),
            )
        private var service: SpeechService? = null

        /** Démarre l'écoute ; [auTexte] reçoit la phrase finale, une seule fois, puis l'écoute s'arrête. */
        fun demarrer(
            par: String = MICRO,
            auTexte: (String) -> Unit,
        ) {
            if (_etat.value != EtatEcoute.INACTIVE && _etat.value != EtatEcoute.ERREUR) return
            // Le micro est réservé aux abonnés (essai compris) ; sinon l'écran propose l'abonnement.
            if (!abonnement.autorise(FonctionReservee.ASSISTANT)) return
            _occupePar.value = par
            morceaux.clear()
            _etat.value = EtatEcoute.CHARGEMENT
            _partiel.value = ""
            auTexteCourant = auTexte
            moteurAndroid = !androidRefuse && EcouteAndroid.disponible(contexte)
            if (moteurAndroid) {
                Log.i("Ecoute", "Moteur : Android, sur l'appareil uniquement")
                android.demarrer(DUREE_MAX_MS.toLong())
            } else {
                demarrerVosk(auTexte)
            }
        }

        private fun demarrerVosk(auTexte: (String) -> Unit) {
            Log.i("Ecoute", "Moteur : Vosk (petit modèle livré dans l'APK)")
            portee.launch {
                val m = chargerModele()
                if (m == null) {
                    _etat.value = EtatEcoute.ERREUR
                    _occupePar.value = null
                    return@launch
                }
                try {
                    // Les mots sortent avec leur indice de confiance : c'est ce qui permet d'écarter le bruit.
                    val s = SpeechService(Recognizer(m, FREQUENCE).also { it.setWords(true) }, FREQUENCE)
                    service = s
                    s.startListening(ecouteur(auTexte), DUREE_MAX_MS)
                    _etat.value = EtatEcoute.ECOUTE
                } catch (e: IOException) {
                    Log.w("Ecoute", "Micro indisponible : ${e.message}")
                    _etat.value = EtatEcoute.ERREUR
                    _occupePar.value = null
                }
            }
        }

        fun arreter() {
            android.arreter()
            moteurAndroid = false
            auTexteCourant = null
            val actuel = service
            service = null
            if (actuel != null) {
                // Ordre imposé par Vosk : arrêter d'abord le fil qui lit le micro (cancel), puis libérer le micro.
                // Libérer d'abord (shutdown seul) fait lire le fil sur un micro fermé : il lève une exception qui
                // fait planter toute l'application (constaté sur un TECNO CAMON 40 Pro).
                actuel.cancel()
                actuel.shutdown()
            }
            _partiel.value = ""
            _etat.value = EtatEcoute.INACTIVE
            _occupePar.value = null
        }

        private suspend fun chargerModele(): Model? {
            charge?.let { return it }
            if (!memoireSuffisante()) return null
            return try {
                withContext(Dispatchers.IO) { Model(modele.dossier.absolutePath) }.also { charge = it }
            } catch (e: IOException) {
                Log.w("Ecoute", "Modèle illisible : ${e.message}")
                null
            }
        }

        /**
         * Android ferme sans prévenir une application qui dépasse la mémoire libre : on vérifie avant de charger.
         * Le modèle occupe en mémoire environ une fois et demie sa taille sur disque.
         */
        private fun memoireSuffisante(): Boolean {
            val info = ActivityManager.MemoryInfo()
            contexte.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
            val besoin = (modele.octetsModele * FACTEUR_MEMOIRE).toLong()
            if (besoin > info.availMem) {
                Log.w(
                    "Ecoute",
                    "Mémoire insuffisante : ${besoin shr MEGA} Mo nécessaires, ${info.availMem shr MEGA} Mo libres",
                )
            }
            return besoin <= info.availMem
        }

        /**
         * Dictée longue (21/12/2026) : chaque phrase reconnue entre deux pauses s'ajoute aux précédentes ; l'écoute
         * continue jusqu'à « Terminer » (ou 5 minutes), puis tout le texte part d'un coup.
         */
        private fun ecouteur(auTexte: (String) -> Unit) =
            object : RecognitionListener {
                override fun onPartialResult(hypothese: String?) {
                    _partiel.value = listOf(morceaux.toString(), lire(hypothese, "partial")).joinToString(" ").trim()
                }

                override fun onResult(hypothese: String?) {
                    val phrase = phraseSure(hypothese)
                    if (phrase.isNotBlank()) morceaux.append(phrase).append(' ')
                    _partiel.value = morceaux.toString().trim()
                }

                override fun onFinalResult(hypothese: String?) {
                    onResult(hypothese)
                    livrer(auTexte)
                }

                override fun onError(exception: Exception?) {
                    Log.w("Ecoute", "Erreur de reconnaissance : ${exception?.message}")
                    arreter()
                    _etat.value = EtatEcoute.ERREUR
                    _occupePar.value = null
                }

                override fun onTimeout() = livrer(auTexte)
            }

        /** « Terminer » : Vosk rend la dernière phrase (onFinalResult), puis tout le texte dicté est livré. */
        fun terminer() {
            if (moteurAndroid) return android.terminer()
            val actuel = service ?: return arreter()
            actuel.stop()
        }

        private fun livrer(auTexte: (String) -> Unit) {
            val texte = morceaux.toString().trim()
            morceaux.clear()
            arreter()
            if (texte.isNotBlank()) auTexte(texte)
        }

        /**
         * Le texte reconnu, ou vide si la reconnaissance est douteuse. Sur du bruit ou du silence, Vosk invente
         * des mots (« oui », « quoi maintenant »…) : on garde une phrase seulement si la confiance moyenne de
         * ses mots est assez haute, et plus haute encore pour un mot isolé. Une phrase écartée laisse l'écoute
         * continuer.
         */
        private fun phraseSure(json: String?): String {
            val racine = json?.let { JSONObject(it) } ?: return ""
            val texte = racine.optString("text")
            val mots = racine.optJSONArray("result") ?: return texte
            if (mots.length() == 0) return ""
            val somme = (0 until mots.length()).sumOf { mots.getJSONObject(it).optDouble("conf", 0.0) }
            val confiance = somme / mots.length()
            val seuil = if (mots.length() == 1) SEUIL_MOT_ISOLE else SEUIL_PHRASE
            return if (confiance >= seuil) texte else ""
        }

        private fun lire(
            json: String?,
            cle: String,
        ): String = json?.let { JSONObject(it).optString(cle) }.orEmpty()

        companion object {
            const val MICRO = "micro"
            const val ENREGISTREUR = "enregistreur"
            private const val FREQUENCE = 16_000f
            private const val DUREE_MAX_MS = 300_000
            private const val SEUIL_PHRASE = 0.65
            private const val SEUIL_MOT_ISOLE = 0.9
            private const val FACTEUR_MEMOIRE = 1.5
            private const val MEGA = 20
        }
    }
