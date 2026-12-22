package app.brasdroit.voix

import android.content.Context
import android.media.AudioManager
import android.os.Bundle
import android.os.SystemClock
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

enum class EtatVoix { INITIALISATION, PRETE, VOIX_FRANCAISE_ABSENTE, INDISPONIBLE }

/**
 * Lecture à voix haute avec le moteur de synthèse d'Android, en français uniquement.
 * Si aucune voix française n'est installée, [etat] le dit : on n'invente pas de voix.
 */
@Singleton
class Voix
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
    ) {
        private val _etat = MutableStateFlow(EtatVoix.INITIALISATION)
        val etat: StateFlow<EtatVoix> = _etat

        private var moteur: TextToSpeech? = null
        private var derniereParole: String? = null
        private var enAttente: String? = null
        private var attenteDepuis = 0L
        private var auFini: (() -> Unit)? = null

        private fun assurerMoteur(): TextToSpeech {
            moteur?.let { return it }
            val tts =
                TextToSpeech(contexte) { statut ->
                    _etat.value = if (statut == TextToSpeech.SUCCESS) choisirFrancais() else EtatVoix.INDISPONIBLE
                    // Une alarme peut demander à parler avant que le moteur ait fini de démarrer.
                    // Une phrase trop ancienne n'est plus d'actualité : on ne la lit pas en retard à l'ouverture.
                    val fraiche = SystemClock.elapsedRealtime() - attenteDepuis < PEREMPTION_MS
                    enAttente
                        ?.takeIf {
                            _etat.value == EtatVoix.PRETE && fraiche
                        }?.let { moteur?.speak(it, TextToSpeech.QUEUE_FLUSH, null, "bras-droit") }
                    enAttente = null
                }
            tts.setOnUtteranceProgressListener(
                object : UtteranceProgressListener() {
                    override fun onStart(utteranceId: String?) = Unit

                    override fun onDone(utteranceId: String?) {
                        auFini?.also { auFini = null }?.invoke()
                    }

                    @Deprecated("Remplacée par onError(String, Int)")
                    override fun onError(utteranceId: String?) {
                        auFini = null
                    }
                },
            )
            moteur = tts
            return tts
        }

        private fun choisirFrancais(): EtatVoix {
            val tts = moteur ?: return EtatVoix.INDISPONIBLE
            val resultat = tts.setLanguage(Locale.FRANCE)
            val manque =
                resultat == TextToSpeech.LANG_MISSING_DATA || resultat == TextToSpeech.LANG_NOT_SUPPORTED
            return if (manque) EtatVoix.VOIX_FRANCAISE_ABSENTE else EtatVoix.PRETE
        }

        /** Prépare le moteur sans parler (appelé à l'ouverture de l'écran). */
        fun preparer() {
            assurerMoteur()
        }

        /** Dit [texte] ; [apres] est appelé quand la phrase est entièrement dite (jamais si on la coupe). */
        fun parler(
            texte: String,
            apres: (() -> Unit)? = null,
        ) {
            derniereParole = texte
            auFini = apres
            val tts = assurerMoteur()
            when (_etat.value) {
                EtatVoix.PRETE -> tts.speak(texte, TextToSpeech.QUEUE_FLUSH, null, "bras-droit")
                EtatVoix.INITIALISATION -> {
                    enAttente = texte
                    attenteDepuis = SystemClock.elapsedRealtime()
                }
                else -> Unit
            }
        }

        /**
         * Dit [texte] et attend la fin de la phrase (ou l'échec, au plus [DELAI_ANNONCE_MS]). Pour les alarmes :
         * application fermée, le téléphone pourrait endormir CO-PILOTE avant que la voix ait fini de démarrer.
         */
        suspend fun direEtAttendre(
            texte: String,
            alarme: Boolean = true,
        ): Boolean =
            withTimeoutOrNull(DELAI_ANNONCE_MS) {
                assurerMoteur()
                if (etat.first { it != EtatVoix.INITIALISATION } != EtatVoix.PRETE) return@withTimeoutOrNull false
                suspendCancellableCoroutine { suite ->
                    derniereParole = texte
                    auFini = { if (suite.isActive) suite.resume(true) }
                    moteur?.speak(texte, TextToSpeech.QUEUE_FLUSH, if (alarme) SUR_ALARME else null, "bras-droit")
                }
            } ?: false

        fun repeter() {
            derniereParole?.let { parler(it) }
        }

        fun silence() {
            auFini = null
            moteur?.stop()
        }

        private companion object {
            /**
             * Rappels dits sur le volume des ALARMES (presque toujours audible), pas sur celui des médias que
             * beaucoup laissent à zéro.
             */
            val SUR_ALARME: Bundle =
                Bundle().apply {
                    putInt(TextToSpeech.Engine.KEY_PARAM_STREAM, AudioManager.STREAM_ALARM)
                    putFloat(TextToSpeech.Engine.KEY_PARAM_VOLUME, 1f)
                }
            const val PEREMPTION_MS = 120_000L
            const val DELAI_ANNONCE_MS = 45_000L
        }

        fun liberer() {
            moteur?.shutdown()
            moteur = null
            _etat.value = EtatVoix.INITIALISATION
        }
    }
