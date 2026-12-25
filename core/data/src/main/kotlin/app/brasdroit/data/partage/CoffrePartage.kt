package app.brasdroit.data.partage

import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec
import javax.inject.Inject
import javax.inject.Singleton

/** Protège les clés des liens avec une clé AES-GCM du Keystore Android, qui ne quitte jamais le matériel sécurisé. */
interface Coffre {
    fun fermer(clair: String): String

    /** `null` si le texte est illisible (clé perdue, données abîmées). */
    fun ouvrir(ferme: String): String?
}

@Singleton
class CoffrePartage
    @Inject
    constructor() : Coffre {
        override fun fermer(clair: String): String {
            val c = Cipher.getInstance(TRANSFORMATION).apply { init(Cipher.ENCRYPT_MODE, cle()) }
            val corps = c.doFinal(clair.toByteArray(Charsets.UTF_8))
            return Base64.encodeToString(c.iv, Base64.NO_WRAP) + ":" + Base64.encodeToString(corps, Base64.NO_WRAP)
        }

        override fun ouvrir(ferme: String): String? {
            val (iv, corps) = ferme.split(':').takeIf { it.size == 2 } ?: return null
            return try {
                val c = Cipher.getInstance(TRANSFORMATION)
                c.init(Cipher.DECRYPT_MODE, cle(), GCMParameterSpec(TAG_BITS, Base64.decode(iv, Base64.NO_WRAP)))
                String(c.doFinal(Base64.decode(corps, Base64.NO_WRAP)), Charsets.UTF_8)
            } catch (_: GeneralSecurityException) {
                null
            } catch (_: IllegalArgumentException) {
                null
            }
        }

        @Synchronized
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
            const val ALIAS = "copilote_partage"
            const val TRANSFORMATION = "AES/GCM/NoPadding"
            const val TAG_BITS = 128
            const val KEY_BITS = 256
        }
    }
