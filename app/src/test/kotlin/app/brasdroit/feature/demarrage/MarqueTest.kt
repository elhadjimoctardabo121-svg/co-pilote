package app.brasdroit.feature.demarrage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MarqueTest {
    @Test
    fun `les fabricants courants au Senegal sont reconnus`() {
        assertEquals(Marque.TRANSSION, Marque.detecter("TECNO MOBILE LIMITED"))
        assertEquals(Marque.TRANSSION, Marque.detecter("INFINIX MOBILITY LIMITED"))
        assertEquals(Marque.TRANSSION, Marque.detecter("itel"))
        assertEquals(Marque.SAMSUNG, Marque.detecter("samsung"))
        assertEquals(Marque.XIAOMI, Marque.detecter("Xiaomi"))
        assertEquals(Marque.XIAOMI, Marque.detecter("Redmi"))
        assertEquals(Marque.OPPO, Marque.detecter("realme"))
        assertEquals(Marque.HUAWEI, Marque.detecter("HONOR"))
    }

    @Test
    fun `un fabricant inconnu ne montre pas de ligne demarrage automatique`() {
        assertEquals(Marque.AUTRE, Marque.detecter("Google"))
        assertEquals(Marque.AUTRE, Marque.detecter(null))
        assertNull(Marque.AUTRE.demarrage)
    }

    @Test
    fun `seul ce qui est verifie compte pour le bandeau`() {
        val tout = EtatAutorisations(notifications = true, alarmesExactes = true, batterie = true)
        assertTrue(tout.complet)
        assertTrue(tout.manques.isEmpty())
        val batterie = tout.copy(batterie = false)
        assertFalse(batterie.complet)
        assertEquals(listOf("économie de batterie active"), batterie.manques)
    }
}
