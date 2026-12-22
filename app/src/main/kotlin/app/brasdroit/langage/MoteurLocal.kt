package app.brasdroit.langage

import android.app.ActivityManager
import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import app.brasdroit.BuildConfig
import app.brasdroit.abonnement.AbonnementDepot
import app.brasdroit.abonnement.FonctionReservee
import app.brasdroit.domain.langage.Conversation
import app.brasdroit.domain.langage.ModeleLangage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

enum class EtatLangage {
    ABSENT,
    TELECHARGEMENT,
    TELECHARGEMENT_IMPOSSIBLE,
    IMPORT_EN_COURS,
    PRET,
    FICHIER_INVALIDE,
    IMPORT_IMPOSSIBLE,
}

/**
 * Modèle de langage local (llama.cpp par JNI). Le fichier `.gguf` est importé par l'utilisateur, copié dans le stockage
 * privé de l'application, jamais envoyé nulle part. Sans fichier, [disponible] est faux et tout reste par règles.
 *
 * Le fichier peut aussi être téléchargé d'un bouton (Hugging Face, HTTPS, hôtes autorisés seulement) : son SHA-256 doit
 * alors être celui publié par le dépôt officiel. Pour un fichier importé à la main, le SHA-256 est calculé et exposé
 * pour que l'utilisateur le compare à celui de la page officielle.
 */
@Singleton
class MoteurLocal
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
        private val abonnement: AbonnementDepot,
    ) : ModeleLangage {
        private val dossier = File(contexte.filesDir, "llm")
        private val fichier = File(dossier, "modele.gguf")
        private val _etat = MutableStateFlow(if (fichier.isFile) EtatLangage.PRET else EtatLangage.ABSENT)
        private val _empreinte = MutableStateFlow<String?>(null)
        private val _progression = MutableStateFlow(0)
        private val reglages = contexte.getSharedPreferences("langage", Context.MODE_PRIVATE)
        private val _reporte = MutableStateFlow(reglages.getBoolean(CLE_REPORTE, false))
        private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private var charge = false

        val etat: StateFlow<EtatLangage> = _etat
        val empreinte: StateFlow<String?> = _empreinte

        /** Avancement du téléchargement, en pourcentage. */
        val progression: StateFlow<Int> = _progression

        /** Vrai si l'utilisateur a choisi « plus tard » à la mise en route. */
        val reporte: StateFlow<Boolean> = _reporte

        fun reporter() {
            reglages.edit().putBoolean(CLE_REPORTE, true).apply()
            _reporte.value = true
        }

        /** Télécharge le modèle officiel. Le travail continue tant que le processus vit, même si l'écran change. */
        fun telecharger() {
            if (_etat.value == EtatLangage.TELECHARGEMENT || _etat.value == EtatLangage.IMPORT_EN_COURS) return
            if (!abonnement.autorise(FonctionReservee.LANGAGE)) return
            _etat.value = EtatLangage.TELECHARGEMENT
            _progression.value = 0
            portee.launch { _etat.value = executerTelechargement() }
        }

        private fun executerTelechargement(): EtatLangage {
            val temporaire = File(dossier, "telechargement.tmp")
            return try {
                dossier.mkdirs()
                if (dossier.usableSpace < TAILLE_OCTETS * MARGE) return EtatLangage.TELECHARGEMENT_IMPOSSIBLE
                val somme = Telechargeur.descendre(ADRESSE, temporaire, ::hoteAutorise) { _progression.value = it }
                if (somme == EMPREINTE_ATTENDUE && entete(temporaire)) {
                    _empreinte.value = somme
                    adopter(temporaire)
                } else {
                    temporaire.delete()
                    EtatLangage.FICHIER_INVALIDE
                }
            } catch (e: IOException) {
                temporaire.delete()
                Log.w(TAG, "Téléchargement impossible : ${e.javaClass.simpleName}")
                EtatLangage.TELECHARGEMENT_IMPOSSIBLE
            }
        }

        private fun adopter(temporaire: File): EtatLangage {
            PontLlama.liberer()
            charge = false
            fichier.delete()
            check(temporaire.renameTo(fichier)) { "renommage impossible" }
            return EtatLangage.PRET
        }

        override val disponible: Boolean get() = _etat.value == EtatLangage.PRET && abonnement.actif()

        suspend fun importer(source: Uri) {
            _etat.value = EtatLangage.IMPORT_EN_COURS
            _etat.value =
                withContext(Dispatchers.IO) {
                    val temporaire = File(dossier, "import.tmp")
                    try {
                        dossier.mkdirs()
                        _empreinte.value = copier(source, temporaire)
                        if (entete(temporaire)) {
                            adopter(temporaire)
                        } else {
                            temporaire.delete()
                            EtatLangage.FICHIER_INVALIDE
                        }
                    } catch (e: IOException) {
                        temporaire.delete()
                        Log.w(TAG, "Import impossible : ${e.message}")
                        EtatLangage.IMPORT_IMPOSSIBLE
                    }
                }
        }

        /** Supprime le fichier : retour immédiat au comportement par règles. */
        suspend fun supprimer() {
            withContext(Dispatchers.IO) {
                PontLlama.liberer()
                charge = false
                fichier.delete()
            }
            _empreinte.value = null
            _etat.value = EtatLangage.ABSENT
        }

        override suspend fun completer(
            invite: String,
            grammaire: String,
        ): String? =
            withContext(Dispatchers.Default) {
                // Délai court, appliqué dans le calcul natif : un assistant qui attend trop est pire que les règles.
                if (!charge && PontLlama.charger(fichier.absolutePath) != 0) return@withContext null
                charge = true
                val debut = SystemClock.elapsedRealtime()
                val sortie = PontLlama.completer(invite, grammaire, MAX_JETONS, DELAI_MS)
                // Journal de débogage seulement : durée, jamais le texte (il contient la phrase de l'utilisateur).
                if (BuildConfig.DEBUG) {
                    Log.i(
                        TAG,
                        "génération ${SystemClock.elapsedRealtime() - debut} ms, ${sortie?.length} car.",
                    )
                }
                sortie
            }

        /**
         * Charge le modèle en arrière-plan pour que la première question n'attende pas la lecture du fichier. Sans
         * effet si le modèle est absent, déjà chargé, ou si le téléphone manque de mémoire libre.
         */
        suspend fun prechauffer() {
            if (!disponible || charge) return
            val memoire = ActivityManager.MemoryInfo()
            (contexte.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(memoire)
            if (memoire.availMem < MEMOIRE_MINIMALE) return
            withContext(Dispatchers.Default) {
                if (!charge && PontLlama.charger(fichier.absolutePath) == 0) charge = true
            }
        }

        /** Rend la mémoire du modèle (environ 2 Go) ; il sera rechargé à la prochaine ouverture ou question. */
        suspend fun reposer() {
            if (!charge) return
            withContext(Dispatchers.Default) {
                PontLlama.liberer()
                charge = false
            }
        }

        /**
         * Réponse libre à une question sur les données (lecture seule). Le délai est plus long que pour traduire une
         * commande : la réponse est une phrase, pas un mot. `null` si le modèle n'est pas prêt ou dépasse son délai.
         */
        suspend fun repondre(invite: String): String? =
            withContext(Dispatchers.Default) {
                if (!charge && PontLlama.charger(fichier.absolutePath) != 0) return@withContext null
                charge = true
                PontLlama.completer(invite, Conversation.GRAMMAIRE, MAX_JETONS_REPONSE, DELAI_REPONSE_MS)
            }

        private fun copier(
            source: Uri,
            cible: File,
        ): String {
            val somme = MessageDigest.getInstance("SHA-256")
            val flux = contexte.contentResolver.openInputStream(source) ?: throw IOException("lecture impossible")
            flux.use { entree ->
                cible.outputStream().use { sortie ->
                    val tampon = ByteArray(TAMPON)
                    while (true) {
                        val n = entree.read(tampon)
                        if (n < 0) break
                        somme.update(tampon, 0, n)
                        sortie.write(tampon, 0, n)
                    }
                }
            }
            return somme.digest().joinToString("") { "%02x".format(it) }
        }

        /** Un fichier GGUF commence par les quatre octets « GGUF ». Ce n'est qu'un garde-fou, pas une validation. */
        private companion object {
            const val TAG = "MoteurLocal"
            const val CLE_REPORTE = "ia_plus_tard"
            const val ADRESSE = "https://huggingface.co/ggml-org/Qwen3-1.7B-GGUF/resolve/main/Qwen3-1.7B-Q4_K_M.gguf"
            const val TAILLE_OCTETS = 1_282_439_264L
            const val MARGE = 1.1

            /** SHA-256 publié par le dépôt officiel (API Hugging Face), identique à celui du fichier vérifié ici. */
            const val EMPREINTE_ATTENDUE = "d2387ca2dbfee2ffabce7120d3770dadca0b293052bc2f0e138fdc940d9bc7b5"
            const val MEMOIRE_MINIMALE = 1_500_000_000L
            const val DELAI_MS = 45_000
            const val MAX_JETONS = 96
            const val MAX_JETONS_REPONSE = 90
            const val DELAI_REPONSE_MS = 60_000
            const val TAMPON = 1 shl 16
        }
    }

private fun hoteAutorise(hote: String) = hote == "huggingface.co" || hote.endsWith(".hf.co")

private val MAGIQUE = "GGUF".toByteArray(Charsets.US_ASCII)

/** Un fichier GGUF commence par ces quatre octets. */
private fun entete(f: File): Boolean =
    f.inputStream().use { flux ->
        val debut = ByteArray(MAGIQUE.size)
        flux.read(debut) == MAGIQUE.size && debut.contentEquals(MAGIQUE)
    }
