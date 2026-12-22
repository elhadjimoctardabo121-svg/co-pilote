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

    fun demarrer(dureeMaxMs: Long) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return retours.surIndisponible()
        morceaux.clear()
        finir = false
        entendu = false
        finMs = SystemClock.elapsedRealtime() + dureeMaxMs
        reco =
            SpeechRecognizer.createOnDeviceSpeechRecognizer(contexte).also {
                it.setRecognitionListener(ecouteur)
                it.startListening(intention())
            }
    }

    /** « Terminer » : le moteur rend la dernière phrase (onResults), puis tout le texte est livré. */
    fun terminer() {
        finir = true
        val r = reco ?: return livrer()
        r.stopListening()
    }

    fun arreter() {
        principal.removeCallbacksAndMessages(null)
        reco?.let {
            it.cancel()
            it.destroy()
        }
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

    private val ecouteur =
        object : RecognitionListener {
            override fun onReadyForSpeech(params: Bundle?) = retours.surPret()

            override fun onPartialResults(resultats: Bundle?) {
                val partiel = premier(resultats)
                retours.surPartiel(listOf(morceaux.toString(), partiel).joinToString(" ").trim())
            }

            override fun onResults(resultats: Bundle?) {
                val phrase = premier(resultats)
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
        resultats?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()

    companion object {
        private const val JOURNAL = "EcouteAndroid"
        private const val LANGUE = "fr-FR"
        private const val SILENCE_MS = 2_500L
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
