package app.brasdroit.voix

import android.content.Context
import android.util.Log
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
 * Reconnaissance vocale hors ligne avec Vosk. Le son ne quitte jamais le téléphone et n'est jamais enregistré :
 * seul le texte reconnu est transmis, une fois la phrase terminée.
 */
@Singleton
class Ecoute
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
        private val modele: ModeleVosk,
    ) {
        private val portee = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        private val _etat = MutableStateFlow(EtatEcoute.INACTIVE)
        val etat: StateFlow<EtatEcoute> = _etat

        private val _partiel = MutableStateFlow("")

        /** Ce que Vosk croit entendre pendant que l'on parle (affiché à l'écran). */
        val partiel: StateFlow<String> = _partiel

        private var charge: Model? = null
        private var service: SpeechService? = null

        /** Démarre l'écoute ; [auTexte] reçoit la phrase finale, une seule fois, puis l'écoute s'arrête. */
        fun demarrer(auTexte: (String) -> Unit) {
            if (_etat.value != EtatEcoute.INACTIVE && _etat.value != EtatEcoute.ERREUR) return
            _etat.value = EtatEcoute.CHARGEMENT
            _partiel.value = ""
            portee.launch {
                val m = chargerModele()
                if (m == null) {
                    _etat.value = EtatEcoute.ERREUR
                    return@launch
                }
                try {
                    val s = SpeechService(Recognizer(m, FREQUENCE), FREQUENCE)
                    service = s
                    s.startListening(ecouteur(auTexte), DUREE_MAX_MS)
                    _etat.value = EtatEcoute.ECOUTE
                } catch (e: IOException) {
                    Log.w("Ecoute", "Micro indisponible : ${e.message}")
                    _etat.value = EtatEcoute.ERREUR
                }
            }
        }

        fun arreter() {
            service?.shutdown()
            service = null
            _partiel.value = ""
            _etat.value = EtatEcoute.INACTIVE
        }

        private suspend fun chargerModele(): Model? {
            charge?.let { return it }
            return try {
                withContext(Dispatchers.IO) { Model(modele.dossier.absolutePath) }.also { charge = it }
            } catch (e: IOException) {
                Log.w("Ecoute", "Modèle illisible : ${e.message}")
                null
            }
        }

        private fun ecouteur(auTexte: (String) -> Unit) =
            object : RecognitionListener {
                override fun onPartialResult(hypothese: String?) {
                    _partiel.value = lire(hypothese, "partial")
                }

                override fun onResult(hypothese: String?) = terminer(lire(hypothese, "text"), auTexte)

                override fun onFinalResult(hypothese: String?) = terminer(lire(hypothese, "text"), auTexte)

                override fun onError(exception: Exception?) {
                    Log.w("Ecoute", "Erreur de reconnaissance : ${exception?.message}")
                    arreter()
                    _etat.value = EtatEcoute.ERREUR
                }

                override fun onTimeout() = arreter()
            }

        private fun terminer(
            texte: String,
            auTexte: (String) -> Unit,
        ) {
            if (texte.isBlank()) return
            arreter()
            auTexte(texte)
        }

        private fun lire(
            json: String?,
            cle: String,
        ): String = json?.let { JSONObject(it).optString(cle) }.orEmpty()

        private companion object {
            const val FREQUENCE = 16_000f
            const val DUREE_MAX_MS = 15_000
        }
    }
