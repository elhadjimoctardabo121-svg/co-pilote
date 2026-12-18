package app.brasdroit.voix

import android.content.Context
import android.speech.tts.TextToSpeech
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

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

        private fun assurerMoteur(): TextToSpeech {
            moteur?.let { return it }
            val tts =
                TextToSpeech(contexte) { statut ->
                    _etat.value = if (statut == TextToSpeech.SUCCESS) choisirFrancais() else EtatVoix.INDISPONIBLE
                    // Une alarme peut demander à parler avant que le moteur ait fini de démarrer.
                    enAttente
                        ?.takeIf {
                            _etat.value == EtatVoix.PRETE
                        }?.let { moteur?.speak(it, TextToSpeech.QUEUE_FLUSH, null, "bras-droit") }
                    enAttente = null
                }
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

        fun parler(texte: String) {
            derniereParole = texte
            val tts = assurerMoteur()
            when (_etat.value) {
                EtatVoix.PRETE -> tts.speak(texte, TextToSpeech.QUEUE_FLUSH, null, "bras-droit")
                EtatVoix.INITIALISATION -> enAttente = texte
                else -> Unit
            }
        }

        fun repeter() {
            derniereParole?.let { parler(it) }
        }

        fun silence() {
            moteur?.stop()
        }

        fun liberer() {
            moteur?.shutdown()
            moteur = null
            _etat.value = EtatVoix.INITIALISATION
        }
    }
