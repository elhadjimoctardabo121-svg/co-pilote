package app.brasdroit.voix

import android.app.ActivityManager
import android.content.Context
import android.media.AudioManager
import android.media.ToneGenerator
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.util.Log

/** Bip bref et vibration au moment où le micro écoute vraiment : l'utilisateur sait quand commencer à parler. */
class SignalMicro(
    private val contexte: Context,
) {
    private val bip by lazy { ToneGenerator(AudioManager.STREAM_NOTIFICATION, VOLUME_BIP) }

    fun pret() {
        runCatching { bip.startTone(ToneGenerator.TONE_PROP_BEEP, BIP_MS) }
        runCatching {
            val vibreur =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    contexte.getSystemService(VibratorManager::class.java).defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    contexte.getSystemService(Vibrator::class.java)
                }
            vibreur.vibrate(VibrationEffect.createOneShot(VIBRATION_MS, VibrationEffect.DEFAULT_AMPLITUDE))
        }
    }

    private companion object {
        const val BIP_MS = 120
        const val VIBRATION_MS = 40L
        const val VOLUME_BIP = 60
    }
}

private const val FACTEUR_MEMOIRE_VOSK = 1.5
private const val MEGA_DECALAGE = 20

/**
 * Android ferme sans prévenir une application qui dépasse la mémoire libre : on vérifie avant de charger.
 * Le modèle Vosk occupe en mémoire environ une fois et demie sa taille sur disque.
 */
internal fun memoireSuffisante(
    contexte: Context,
    octetsModele: Long,
): Boolean {
    val info = ActivityManager.MemoryInfo()
    contexte.getSystemService(ActivityManager::class.java).getMemoryInfo(info)
    val besoin = (octetsModele * FACTEUR_MEMOIRE_VOSK).toLong()
    if (besoin > info.availMem) {
        Log.w(
            "Ecoute",
            "Mémoire insuffisante : ${besoin shr MEGA_DECALAGE} Mo nécessaires, " +
                "${info.availMem shr MEGA_DECALAGE} Mo libres",
        )
    }
    return besoin <= info.availMem
}
