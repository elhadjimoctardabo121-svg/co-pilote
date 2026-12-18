package app.brasdroit.ui.theme

import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.pow

class ContrasteTest {
    private fun canal(v: Int): Double {
        val s = v / 255.0
        return if (s <= 0.03928) s / 12.92 else ((s + 0.055) / 1.055).pow(2.4)
    }

    private fun luminance(argb: Long): Double {
        val r = ((argb shr 16) and 0xFF).toInt()
        val g = ((argb shr 8) and 0xFF).toInt()
        val b = (argb and 0xFF).toInt()
        return 0.2126 * canal(r) + 0.7152 * canal(g) + 0.0722 * canal(b)
    }

    private fun contraste(
        a: Long,
        b: Long,
    ): Double {
        val la = luminance(a)
        val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    @Test
    fun `chaque paire fond-texte atteint 4,5 pour 1`() {
        Palette.pairesFondTexte.forEach { (nom, fond, texte) ->
            val ratio = contraste(fond, texte)
            println("%-30s %.2f:1".format(nom, ratio))
            assertTrue("$nom : contraste $ratio < 4,5", ratio >= 4.5)
        }
    }
}
