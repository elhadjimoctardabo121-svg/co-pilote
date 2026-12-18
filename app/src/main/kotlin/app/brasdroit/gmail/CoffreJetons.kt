package app.brasdroit.gmail

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * Garde l'état de connexion (jetons) chiffré avec une clé AES-GCM du Keystore Android : la clé ne quitte jamais
 * le matériel sécurisé du téléphone et le texte chiffré seul est écrit dans les préférences privées de l'application.
 * Aucun jeton n'est jamais écrit dans un journal.
 */
class CoffreJetons(
    contexte: Context,
) {
    private val prefs = contexte.getSharedPreferences("gmail", Context.MODE_PRIVATE)

    /** Adresses des comptes dont un état est gardé. */
    fun comptes(): List<String> =
        prefs.all.keys
            .filter { it.startsWith(PREFIXE) }
            .map { it.removePrefix(PREFIXE) }
            .sorted()

    fun ecrire(
        compte: String,
        clair: String,
    ) {
        val chiffre = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, cle()) }
        val iv = Base64.encodeToString(chiffre.iv, Base64.NO_WRAP)
        val corps = Base64.encodeToString(chiffre.doFinal(clair.toByteArray(Charsets.UTF_8)), Base64.NO_WRAP)
        prefs.edit().putString(PREFIXE + compte, "$iv:$corps").apply()
    }

    /** `null` s'il n'y a rien, ou si le texte est illisible (clé perdue, données abîmées) : on se reconnecte alors. */
    fun lire(compte: String): String? {
        val morceaux = prefs.getString(PREFIXE + compte, null)?.split(':') ?: return null
        if (morceaux.size != 2) return null
        return try {
            val iv = Base64.decode(morceaux[0], Base64.NO_WRAP)
            val dechiffre = Cipher.getInstance(TRANSFORMATION)
            dechiffre.init(Cipher.DECRYPT_MODE, cle(), GCMParameterSpec(TAG_BITS, iv))
            String(dechiffre.doFinal(Base64.decode(morceaux[1], Base64.NO_WRAP)), Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    fun effacer(compte: String) {
        prefs.edit().remove(PREFIXE + compte).apply()
    }

    private fun cle(): SecretKey {
        val magasin = KeyStore.getInstance(KEYSTORE).apply { load(null) }
        (magasin.getKey(ALIAS, null) as? SecretKey)?.let { return it }
        val generateur = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, KEYSTORE)
        generateur.init(
            KeyGenParameterSpec
                .Builder(ALIAS, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setKeySize(KEY_BITS)
                .build(),
        )
        return generateur.generateKey()
    }

    private companion object {
        const val KEYSTORE = "AndroidKeyStore"
        const val ALIAS = "bras_droit_jetons"
        const val TRANSFORMATION = "AES/GCM/NoPadding"
        const val PREFIXE = "etat:"
        const val TAG_BITS = 128
        const val KEY_BITS = 256
    }
}
