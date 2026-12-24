package app.brasdroit.voix

import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log

/** Ce que le moteur d'Android rapporte à [Ecoute]. */
class RetoursEcoute(
    val surPret: () -> Unit,
    val surPartiel: (String) -> Unit,
    val surFin: (String) -> Unit,
    /** Le français hors connexion manque (ou le moteur refuse) : on bascule sur Vosk. */
    val surIndisponible: () -> Unit,
)

/**
 * Reconnaissance vocale d'Android en mode « sur l'appareil uniquement » (Android 12+) : le son est transcrit sur le
 * téléphone, rien n'est envoyé en ligne. Le moteur s'arrête à chaque pause : on le relance aussitôt et on met les
 * phrases bout à bout, jusqu'à « Terminer » ou la durée maximale (dictée longue).
 */
class EcouteAndroid(
    private val contexte: Context,
    private val retours: RetoursEcoute,
) {
    private var reco: SpeechRecognizer? = null
    private val principal = android.os.Handler(android.os.Looper.getMainLooper())
    private val morceaux = StringBuilder()
    private var finMs = 0L
    private var finir = false
    private var entendu = false
    private var dureeMs = 0L

    /** Phrase en cours, pas encore rendue comme définitive. */
    private var partiel = ""
    private var lanceMs = 0L

    /**
     * Crée le moteur d'avance (ouverture de l'application) : se lier au service de reconnaissance prend un moment,
     * pendant lequel les premiers mots étaient perdus. Le moteur est ensuite gardé d'une dictée à l'autre.
     */
    fun preparer() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S || reco != null) return
        reco = SpeechRecognizer.createOnDeviceSpeechRecognizer(contexte).also { it.setRecognitionListener(ecouteur) }
    }

    fun demarrer(dureeMaxMs: Long) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return retours.surIndisponible()
        morceaux.clear()
        finir = false
        entendu = false
        partiel = ""
        dureeMs = dureeMaxMs
        finMs = SystemClock.elapsedRealtime() + dureeMaxMs
        lanceMs = SystemClock.elapsedRealtime()
        preparer()
        reco?.startListening(intention())
        // Une session continue ne s'arrête pas seule à la durée maximale.
        principal.postDelayed(::terminer, dureeMaxMs)
    }

    /** « Terminer » : le moteur rend la dernière phrase (onResults), puis tout le texte est livré. */
    fun terminer() {
        finir = true
        val r = reco ?: return livrer()
        r.stopListening()
        // Si le moteur ne rend rien, on livre ce qui a été entendu plutôt que d'attendre sans fin.
        principal.postDelayed({
            if (partiel.isNotBlank()) morceaux.append(partiel)
            livrer()
        }, ATTENTE_FIN_MS)
    }

    /** Arrête l'écoute en gardant le moteur prêt pour la prochaine dictée. */
    fun arreter() {
        principal.removeCallbacksAndMessages(null)
        reco?.cancel()
    }

    /** Application quittée : le moteur est rendu ; il sera recréé à la prochaine ouverture. */
    fun liberer() {
        arreter()
        reco?.destroy()
        reco = null
    }

    private fun livrer() {
        arreter()
        retours.surFin(morceaux.toString().trim())
    }

    private fun continuer(): Boolean = !finir && SystemClock.elapsedRealtime() < finMs

    /**
     * Relance après une pause. Certains moteurs refusent une relance immédiate (« occupé », code 5 ou 8, constaté
     * sur le TECNO) : on attend un court instant et, s'il le faut, on recrée le moteur.
     */
    private fun relancer(recreer: Boolean) {
        // Le moteur peut signaler une même pause deux fois (résultat vide puis « aucune parole ») : une seule relance.
        principal.removeCallbacksAndMessages(null)
        principal.postDelayed({
            if (!continuer()) return@postDelayed livrer()
            if ((recreer || reco == null) && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                reco?.destroy()
                reco =
                    SpeechRecognizer
                        .createOnDeviceSpeechRecognizer(
                            contexte,
                        ).also { it.setRecognitionListener(ecouteur) }
            }
            reco?.startListening(intention())
        }, PAUSE_RELANCE_MS)
    }

    private fun intention() =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUE)
            .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
            .putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCE_MS)
            .putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_POSSIBLY_COMPLETE_SILENCE_LENGTH_MILLIS, SILENCE_MS)
            .also {
                // Android 13+ : une seule session pour toute la dictée, découpée en segments aux pauses, au lieu
                // d'arrêter et relancer le moteur à chaque pause (des mots se perdaient pendant la relance).
                // Un moteur qui ne connaît pas ce mode l'ignore : on retombe sur les relances.
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    it
                        .putExtra(
                            RecognizerIntent.EXTRA_SEGMENTED_SESSION,
                            RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS,
                        ).putExtra(RecognizerIntent.EXTRA_SPEECH_INPUT_MINIMUM_LENGTH_MILLIS, dureeMs.toInt())
                }
            }

    private val ecouteur =
        object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) {
                // Une seule fois par dictée : une relance après une pause ne doit pas biper de nouveau.
                if (lanceMs == 0L) return
                Log.i(JOURNAL, "Micro prêt en ${SystemClock.elapsedRealtime() - lanceMs} ms")
                lanceMs = 0
                retours.surPret()
            }

            override fun onSegmentResults(segment: Bundle) {
                val phrase = premier(segment)
                partiel = ""
                if (phrase.isNotBlank()) {
                    entendu = true
                    morceaux.append(phrase).append(' ')
                    retours.surPartiel(morceaux.toString().trim())
                }
            }

            override fun onEndOfSegmentedSession() {
                Log.i(JOURNAL, "Session continue terminée")
                if (continuer()) relancer(recreer = false) else livrer()
            }

            override fun onPartialResults(resultats: Bundle?) {
                partiel = premier(resultats)
                retours.surPartiel(listOf(morceaux.toString(), partiel).joinToString(" ").trim())
            }

            override fun onResults(resultats: Bundle?) {
                val phrase = premier(resultats)
                partiel = ""
                if (phrase.isNotBlank()) {
                    entendu = true
                    morceaux.append(phrase).append(' ')
                    retours.surPartiel(morceaux.toString().trim())
                }
                if (continuer()) relancer(recreer = false) else livrer()
            }

            override fun onError(code: Int) {
                when {
                    code in LANGUE_ABSENTE -> {
                        Log.i(JOURNAL, "Français hors connexion indisponible (code $code) : Vosk prend le relais.")
                        arreter()
                        retours.surIndisponible()
                    }
                    code in SILENCES && continuer() -> relancer(recreer = false)
                    code in OCCUPE && continuer() -> relancer(recreer = true)
                    else -> {
                        if (!entendu) Log.i(JOURNAL, "Écoute terminée (code $code).")
                        livrer()
                    }
                }
            }

            override fun onBeginningOfSpeech() = Unit

            override fun onRmsChanged(rmsdB: Float) = Unit

            override fun onBufferReceived(buffer: ByteArray?) = Unit

            override fun onEndOfSpeech() = Unit

            override fun onEvent(
                eventType: Int,
                params: Bundle?,
            ) = Unit
        }

    private fun premier(resultats: Bundle?): String =
        // Les segments d'une session continue arrivent avec une espace en tête : sans trim, le texte en a deux.
        resultats
            ?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)
            ?.firstOrNull()
            ?.trim()
            .orEmpty()

    companion object {
        private const val JOURNAL = "EcouteAndroid"
        private const val LANGUE = "fr-FR"

        /** Durées en Int : le moteur ignore un Long, et avec lui la session continue (constaté le 24/12/2026). */
        private const val SILENCE_MS = 2_500
        private const val ATTENTE_FIN_MS = 3_000L
        private const val ERREUR_LANGUE_NON_PRISE = 12
        private const val ERREUR_LANGUE_INDISPONIBLE = 13
        private const val ERREUR_SERVEUR = 4
        private val LANGUE_ABSENTE = setOf(ERREUR_LANGUE_NON_PRISE, ERREUR_LANGUE_INDISPONIBLE, ERREUR_SERVEUR)
        private val SILENCES = setOf(SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT)
        private val OCCUPE = setOf(SpeechRecognizer.ERROR_CLIENT, SpeechRecognizer.ERROR_RECOGNIZER_BUSY)
        private const val PAUSE_RELANCE_MS = 250L

        /** Vrai si le téléphone propose la reconnaissance « sur l'appareil uniquement ». */
        fun disponible(contexte: Context): Boolean =
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && SpeechRecognizer.isOnDeviceRecognitionAvailable(contexte)
    }
}
