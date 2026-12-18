package app.brasdroit.langage

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Log
import app.brasdroit.BuildConfig
import app.brasdroit.domain.langage.ModeleLangage
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import javax.inject.Inject
import javax.inject.Singleton

enum class EtatLangage { ABSENT, IMPORT_EN_COURS, PRET, FICHIER_INVALIDE, IMPORT_IMPOSSIBLE }

/**
 * Modèle de langage local (llama.cpp par JNI). Le fichier `.gguf` est importé par l'utilisateur, copié dans le stockage
 * privé de l'application, jamais envoyé nulle part. Sans fichier, [disponible] est faux et tout reste par règles.
 *
 * Le SHA-256 du fichier est calculé et exposé pour que l'utilisateur le compare à celui de la page officielle :
 * aucune empreinte n'est « attendue » ici, car je n'ai pas pu en lire de source officielle.
 */
@Singleton
class MoteurLocal
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
    ) : ModeleLangage {
        private val dossier = File(contexte.filesDir, "llm")
        private val fichier = File(dossier, "modele.gguf")
        private val _etat = MutableStateFlow(if (fichier.isFile) EtatLangage.PRET else EtatLangage.ABSENT)
        private val _empreinte = MutableStateFlow<String?>(null)
        private var charge = false

        val etat: StateFlow<EtatLangage> = _etat
        val empreinte: StateFlow<String?> = _empreinte

        override val disponible: Boolean get() = _etat.value == EtatLangage.PRET

        suspend fun importer(source: Uri) {
            _etat.value = EtatLangage.IMPORT_EN_COURS
            _etat.value =
                withContext(Dispatchers.IO) {
                    val temporaire = File(dossier, "import.tmp")
                    try {
                        dossier.mkdirs()
                        _empreinte.value = copier(source, temporaire)
                        if (entete(temporaire)) {
                            PontLlama.liberer()
                            charge = false
                            fichier.delete()
                            check(temporaire.renameTo(fichier)) { "renommage impossible" }
                            EtatLangage.PRET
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
        private fun entete(f: File): Boolean =
            f.inputStream().use { flux ->
                val debut = ByteArray(MAGIQUE.size)
                flux.read(debut) == MAGIQUE.size && debut.contentEquals(MAGIQUE)
            }

        private companion object {
            const val TAG = "MoteurLocal"
            const val DELAI_MS = 45_000
            const val MAX_JETONS = 96
            const val TAMPON = 1 shl 16
            val MAGIQUE = "GGUF".toByteArray(Charsets.US_ASCII)
        }
    }
