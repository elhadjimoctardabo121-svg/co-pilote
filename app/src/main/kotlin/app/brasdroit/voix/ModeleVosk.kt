package app.brasdroit.voix

import android.content.Context
import android.net.Uri
import android.util.Log
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

enum class EtatModele { ABSENT, IMPORT_EN_COURS, PRET, EMPREINTE_INCORRECTE, IMPORT_IMPOSSIBLE }

/**
 * Le modèle de reconnaissance vocale n'est pas dans l'application : l'utilisateur importe lui-même l'archive
 * `vosk-model-small-fr-0.22.zip` (alphacephei.com/vosk/models, licence Apache 2.0). Son SHA-256 est vérifié avant
 * d'être adopté ; une archive différente est refusée et effacée.
 */
@Singleton
class ModeleVosk
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
    ) {
        private val racine = File(contexte.filesDir, "vosk")
        val dossier = File(racine, "model")

        private val _etat = MutableStateFlow(if (estComplet(dossier)) EtatModele.PRET else EtatModele.ABSENT)
        val etat: StateFlow<EtatModele> = _etat

        suspend fun importer(source: Uri) {
            _etat.value = EtatModele.IMPORT_EN_COURS
            val temporaire = File(racine, "import")
            _etat.value =
                withContext(Dispatchers.IO) {
                    try {
                        temporaire.deleteRecursively()
                        val empreinte = extraire(source, temporaire)
                        if (empreinte == EMPREINTE_ATTENDUE && estComplet(temporaire)) {
                            dossier.deleteRecursively()
                            check(temporaire.renameTo(dossier)) { "renommage impossible" }
                            EtatModele.PRET
                        } else {
                            temporaire.deleteRecursively()
                            EtatModele.EMPREINTE_INCORRECTE
                        }
                    } catch (e: IOException) {
                        echec(temporaire, e)
                    } catch (e: IllegalStateException) {
                        echec(temporaire, e)
                    }
                }
        }

        private fun echec(
            temporaire: File,
            e: Exception,
        ): EtatModele {
            temporaire.deleteRecursively()
            Log.w("ModeleVosk", "Import impossible : ${e.message}")
            return EtatModele.IMPORT_IMPOSSIBLE
        }

        /** Décompresse l'archive en la lisant une seule fois ; renvoie le SHA-256 de tout ce qui a été lu. */
        private fun extraire(
            source: Uri,
            cible: File,
        ): String {
            val flux: InputStream =
                contexte.contentResolver.openInputStream(source) ?: throw IOException("fichier illisible")
            val empreinte = MessageDigest.getInstance("SHA-256")
            flux.use { brut ->
                val lu = DigestInputStream(brut.buffered(), empreinte)
                // Le ZipInputStream n'est pas fermé ici : il fermerait [lu] avant la fin du calcul de l'empreinte.
                extraireEntrees(ZipInputStream(lu), cible)
                val tampon = ByteArray(TAMPON_OCTETS)
                while (lu.read(tampon) >= 0) continue
            }
            return empreinte.digest().joinToString("") { "%02x".format(it) }
        }

        private fun extraireEntrees(
            zip: ZipInputStream,
            cible: File,
        ) {
            generateSequence { zip.nextEntry }.forEach { entree ->
                // On retire le dossier racine de l'archive (« vosk-model-small-fr-0.22/ »).
                val relatif = entree.name.substringAfter('/', "")
                if (relatif.isNotEmpty()) {
                    val fichier = File(cible, relatif)
                    // Protection contre les chemins du type « ../ » : rien ne sort du dossier cible.
                    if (!fichier.canonicalPath.startsWith(cible.canonicalPath + File.separator)) {
                        throw IOException("chemin interdit dans l'archive")
                    }
                    if (entree.isDirectory) {
                        fichier.mkdirs()
                    } else {
                        fichier.parentFile?.mkdirs()
                        fichier.outputStream().use { zip.copyTo(it) }
                    }
                }
            }
        }

        private fun estComplet(d: File) = File(d, "am/final.mdl").isFile && File(d, "conf/model.conf").isFile

        companion object {
            private const val TAMPON_OCTETS = 8192

            /**
             * SHA-256 de `vosk-model-small-fr-0.22.zip`, calculé le 2026-12-18 sur l'archive téléchargée depuis
             * alphacephei.com. Le site ne publie pas d'empreinte : elle garantit que le fichier importé est
             * identique à celui que j'ai examiné, pas qu'il est authentique.
             */
            const val EMPREINTE_ATTENDUE = "cabf6180e177eb9b3a9a9d43a437bd5e549f3a7d09525e5d69a3fed787be12ad"
        }
    }
