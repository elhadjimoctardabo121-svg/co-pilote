package app.brasdroit.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoriesParDefautTest {
    @Test
    fun `huit categories par defaut`() {
        assertEquals(8, CategoriesParDefaut.noms.size)
    }

    @Test
    fun `les noms sont uniques et non vides`() {
        val noms = CategoriesParDefaut.noms
        assertEquals(noms.size, noms.toSet().size)
        assertTrue(noms.all { it.isNotBlank() })
    }
}
