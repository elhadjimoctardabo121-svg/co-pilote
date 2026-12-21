package app.brasdroit.voix

import android.content.Context
import android.content.Intent
import android.os.Build
import android.speech.RecognitionSupport
import android.speech.RecognitionSupportCallback
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.util.Log
import androidx.core.content.ContextCompat

/** Où en est le français hors connexion de la reconnaissance d'Android. */
enum class EtatPack { INSTALLE, A_INSTALLER, EN_COURS, INCONNU, ABSENT }

/**
 * Le pack « français hors connexion » de la reconnaissance d'Android (environ 50 Mo, fourni par Google). Android 13+
 * permet de vérifier s'il est installé et d'en demander le téléchargement ; avant, on ne peut pas le savoir.
 */
object PackFrancais {
    private const val LANGUE = "fr-FR"

    private fun intention() =
        Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
            .putExtra(RecognizerIntent.EXTRA_LANGUAGE, LANGUE)

    /** Rend l'état du pack ; [ABSENT] si le téléphone n'a pas la reconnaissance sur l'appareil. */
    fun verifier(
        contexte: Context,
        rappel: (EtatPack) -> Unit,
    ) {
        if (!EcouteAndroid.disponible(contexte)) return rappel(EtatPack.ABSENT)
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return rappel(EtatPack.INCONNU)
        val reco = SpeechRecognizer.createOnDeviceSpeechRecognizer(contexte)
        reco.checkRecognitionSupport(
            intention(),
            ContextCompat.getMainExecutor(contexte),
            object : RecognitionSupportCallback {
                override fun onSupportResult(support: RecognitionSupport) {
                    reco.destroy()
                    rappel(
                        when {
                            support.installedOnDeviceLanguages.any { it.startsWith("fr") } -> EtatPack.INSTALLE
                            support.pendingOnDeviceLanguages.any { it.startsWith("fr") } -> EtatPack.EN_COURS
                            else -> EtatPack.A_INSTALLER
                        },
                    )
                }

                override fun onError(error: Int) {
                    reco.destroy()
                    Log.i("PackFrancais", "Vérification impossible (code $error)")
                    rappel(EtatPack.INCONNU)
                }
            },
        )
    }

    /** Demande à Android de télécharger le français hors connexion (Android 13+). */
    fun installer(contexte: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || !EcouteAndroid.disponible(contexte)) return
        val reco = SpeechRecognizer.createOnDeviceSpeechRecognizer(contexte)
        reco.triggerModelDownload(intention())
        reco.destroy()
    }
}
