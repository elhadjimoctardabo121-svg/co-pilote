package android.content

import android.net.Uri
import org.mockito.Mockito.mock

/**
 * Remplace, dans les tests seulement, la classe d'Android du même nom : sur l'ordinateur elle ne rend rien, et
 * l'adresse d'un rendez-vous ne peut pas être vide.
 */
object ContentUris {
    @JvmStatic
    @Suppress("UNUSED_PARAMETER")
    fun withAppendedId(
        base: Uri?,
        id: Long,
    ): Uri = mock(Uri::class.java)

    @JvmStatic
    @Suppress("UNUSED_PARAMETER", "FunctionOnlyReturningConstant")
    fun parseId(uri: Uri?): Long = 42L
}
