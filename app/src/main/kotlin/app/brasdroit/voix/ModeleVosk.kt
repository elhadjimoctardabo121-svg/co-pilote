package app.brasdroit.voix

import android.content.Context
import android.net.Uri
import android.util.Log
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
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.security.DigestInputStream
import java.security.MessageDigest
import java.util.zip.ZipInputStream
import javax.inject.Inject
import javax.inject.Singleton

enum class EtatModele {
    ABSENT,
    TELECHARGEMENT,
    TELECHARGEMENT_IMPOSSIBLE,
    IMPORT_EN_COURS,
    PRET,
    EMPREINTE_INCORRECTE,
    IMPORT_IMPOSSIBLE,
}

/** Les deux modèles Vosk français à jour (alphacephei.com/vosk/models, licence Apache 2.0). */
enum class ModeleVocal(
    val archive: String,
    val empreinte: String,
    val octets: Long,
) {
    /** 42 Mo : rapide, mais se trompe souvent. */
    PETIT(
        "vosk-model-small-fr-0.22.zip",
        "cabf6180e177eb9b3a9a9d43a437bd5e549f3a7d09525e5d69a3fed787be12ad",
        42_233_323L,
    ),

    /** 1,5 Go (2,3 Go décompressé) : bien plus précis, conçu pour des serveurs ; lourd pour un téléphone. */
    GROS(
        "vosk-model-fr-0.22.zip",
        "b26c34e5ea1b9f9dee6cef5e910a1d93e9adb60f1a0a3f85c069976aec481e46",
        1_523_026_348L,
    ),
}

/**
 * Le modèle de reconnaissance vocale n'est pas dans l'application : l'utilisateur importe lui-même l'archive
 * (petit ou gros modèle), soit depuis un fichier, soit par un téléchargement qu'il déclenche lui-même d'un bouton
 * (HTTPS, un seul hôte). Dans les deux cas le SHA-256 est vérifié avant adoption ; une archive différente est
 * refusée et effacée.
 */
@Singleton
class ModeleVosk
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
    ) {
        private val racine = File(contexte.filesDir, "vosk")
        val dossier = File(racine, "model")

        init {
            elaguer(dossier)
        }

        private val _etat = MutableStateFlow(if (estComplet(dossier)) EtatModele.PRET else EtatModele.ABSENT)
        val etat: StateFlow<EtatModele> = _etat

        init {
            // Le petit modèle français est livré dans l'APK (21/12/2026) : installé tout seul au premier lancement,
            // sans réseau, avec la même vérification d'empreinte qu'un import.
            val embarque = contexte.assets.list(DOSSIER_EMBARQUE)?.contains(ModeleVocal.PETIT.archive) == true
            if (_etat.value == EtatModele.ABSENT && embarque) {
                CoroutineScope(SupervisorJob() + Dispatchers.IO).launch { installerEmbarque() }
            }
        }

        suspend fun installerEmbarque() =
            adopter { cible ->
                contexte.assets.open("$DOSSIER_EMBARQUE/${ModeleVocal.PETIT.archive}").let { extraire(it, cible) }
            }

        private val _progression = MutableStateFlow(0)

        /** Avancement du téléchargement, en pourcentage. */
        val progression: StateFlow<Int> = _progression

        /** Télécharge l'archive officielle puis l'importe comme un fichier choisi à la main (même vérification). */
        suspend fun telecharger(choix: ModeleVocal = ModeleVocal.PETIT) {
            // L'archive, puis son contenu décompressé : les deux occupent la place en même temps.
            if (racine.apply { mkdirs() }.usableSpace < choix.octets * MARGE_PLACE) {
                _etat.value = EtatModele.TELECHARGEMENT_IMPOSSIBLE
                return
            }
            _etat.value = EtatModele.TELECHARGEMENT
            _progression.value = 0
            val fichier = File(racine, "telechargement.zip")
            val reussi =
                withContext(Dispatchers.IO) {
                    try {
                        racine.mkdirs()
                        descendre(fichier, choix)
                        true
                    } catch (e: IOException) {
                        Log.w("ModeleVosk", "Téléchargement impossible : ${e.javaClass.simpleName}")
                        false
                    }
                }
            if (reussi) {
                importer(Uri.fromFile(fichier))
            } else {
                _etat.value = EtatModele.TELECHARGEMENT_IMPOSSIBLE
            }
            fichier.delete()
        }

        private fun descendre(
            cible: File,
            choix: ModeleVocal,
        ) {
            val url = URL("https://$HOTE/vosk/models/${choix.archive}")
            require(url.protocol == "https" && url.host == HOTE) { "Hôte non autorisé." }
            val connexion = url.openConnection() as HttpURLConnection
            try {
                connexion.connectTimeout = DELAI_MS
                connexion.readTimeout = DELAI_MS
                if (connexion.responseCode !=
                    HttpURLConnection.HTTP_OK
                ) {
                    throw IOException("code ${connexion.responseCode}")
                }
                val total = connexion.contentLengthLong.coerceAtLeast(1L)
                connexion.inputStream.use { entree -> copier(entree, cible, total) }
            } finally {
                connexion.disconnect()
            }
        }

        private fun copier(
            entree: InputStream,
            cible: File,
            total: Long,
        ) {
            cible.outputStream().use { sortie ->
                val tampon = ByteArray(TAMPON_OCTETS)
                var recu = 0L
                var n = entree.read(tampon)
                while (n >= 0) {
                    sortie.write(tampon, 0, n)
                    recu += n
                    _progression.value = (recu * POURCENT / total).toInt().coerceAtMost(POURCENT.toInt())
                    n = entree.read(tampon)
                }
            }
        }

        suspend fun importer(source: Uri) =
            adopter { cible ->
                val flux = contexte.contentResolver.openInputStream(source) ?: throw IOException("fichier illisible")
                extraire(flux, cible)
            }

        /** Décompresse dans un dossier temporaire, vérifie l'empreinte, puis adopte le modèle (ou le refuse). */
        private suspend fun adopter(decompresser: (File) -> String) {
            _etat.value = EtatModele.IMPORT_EN_COURS
            val temporaire = File(racine, "import")
            _etat.value =
                withContext(Dispatchers.IO) {
                    try {
                        temporaire.deleteRecursively()
                        val empreinte = decompresser(temporaire)
                        if (ModeleVocal.entries.any { it.empreinte == empreinte } && estComplet(temporaire)) {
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
            flux: InputStream,
            cible: File,
        ): String {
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
                // Les parties facultatives (1,7 Go dans le gros modèle) ne sont pas écrites : voir [elaguer].
                if (relatif.isNotEmpty() && FACULTATIFS.none { relatif.startsWith("$it/") }) {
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

        /** Taille du modèle installé : sert à vérifier avant de le charger qu'il tiendra dans la mémoire libre. */
        val octetsModele: Long get() = dossier.walkTopDown().filter { it.isFile }.sumOf { it.length() }

        /**
         * Retire du modèle les deux parties que Vosk n'exige pas : `rescore/` (réévaluation par un grand modèle de
         * langue, 1,5 Go) et `rnnlm/` (180 Mo). Avec elles, le gros modèle occupe plus de mémoire que ce téléphone
         * n'en offre (Android ferme alors l'application sans message, constaté sur TECNO CAMON 40 Pro).
         */
        private fun elaguer(d: File) {
            FACULTATIFS.forEach { File(d, it).deleteRecursively() }
        }

        private fun estComplet(d: File) = File(d, "am/final.mdl").isFile && File(d, "conf/model.conf").isFile

        companion object {
            private const val TAMPON_OCTETS = 8192
            private const val DOSSIER_EMBARQUE = "vosk"
            private const val HOTE = "alphacephei.com"
            private const val MARGE_PLACE = 3.0
            private val FACULTATIFS = listOf("rescore", "rnnlm")
            private const val DELAI_MS = 20_000
            private const val POURCENT = 100L
        }
    }
