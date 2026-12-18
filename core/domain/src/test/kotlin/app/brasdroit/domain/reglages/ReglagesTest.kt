package app.brasdroit.domain.reglages

import app.brasdroit.domain.planning.PlageProtegee
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class ReglagesTest {
    private fun t(
        h: Int,
        m: Int = 0,
    ) = LocalTime.of(h, m)

    @Test
    fun `les valeurs par defaut sont celles convenues`() {
        val r = Reglages()
        assertEquals(t(10), r.brief)
        assertEquals(t(20), r.bilan)
        assertEquals(30, r.avanceMinutes)
        assertTrue(r.plages.isEmpty())
    }

    @Test
    fun `encoder puis decoder redonne les memes reglages`() {
        val r =
            Reglages(
                brief = t(9, 30),
                bilan = t(21),
                avanceMinutes = 45,
                debutJournee = t(6, 30),
                finJournee = t(22),
                plages = listOf(PlageProtegee("Prière", t(13), t(13, 30)), PlageProtegee("Sommeil", t(23), t(5))),
            )
        assertEquals(r, Reglages.decoder(r.encoder()))
    }

    @Test
    fun `les relances sont actives toutes les deux heures par defaut et se relisent`() {
        assertTrue(Reglages().relances)
        assertEquals(120, Reglages().relanceMinutes)
        val r = Reglages(relances = false, relanceMinutes = 180)
        assertEquals(r, Reglages.decoder(r.encoder()))
        assertEquals(120, Reglages.decoder("relance=5").relanceMinutes)
        assertTrue(Reglages.decoder("relances=peut-etre").relances)
    }

    @Test
    fun `un texte absent ou abime redonne les valeurs par defaut`() {
        assertEquals(Reglages(), Reglages.decoder(null))
        assertEquals(Reglages(), Reglages.decoder(""))
        assertEquals(Reglages(), Reglages.decoder("n'importe quoi\n===\nbrief=bientôt"))
    }

    @Test
    fun `une valeur illisible n'efface pas les autres`() {
        val r = Reglages.decoder("brief=25:99\nbilan=19:30\navance=9999")
        assertEquals(t(10), r.brief)
        assertEquals(t(19, 30), r.bilan)
        assertEquals(30, r.avanceMinutes)
    }

    @Test
    fun `une journee a l'envers est ignoree`() {
        val r = Reglages.decoder("debut=22:00\nfin=06:00")
        assertEquals(t(7), r.debutJournee)
        assertEquals(t(21), r.finJournee)
    }

    @Test
    fun `les plages invalides sont ignorees et le nom ne casse pas le format`() {
        val texte =
            listOf("plage=Vide|08:00|08:00", "plage=|09:00|10:00", "plage=Repas|12:00|13:00", "plage=mal|12:00")
                .joinToString("\n")
        assertEquals(listOf(PlageProtegee("Repas", t(12), t(13))), Reglages.decoder(texte).plages)
        val r = Reglages(plages = listOf(PlageProtegee("A|B\nC", t(12), t(13))))
        assertEquals(
            "A B C",
            Reglages
                .decoder(r.encoder())
                .plages
                .single()
                .nom,
        )
    }

    @Test
    fun `les reglages alimentent le planificateur et les rappels`() {
        val r = Reglages(brief = t(8), avanceMinutes = 15, plages = listOf(PlageProtegee("Repas", t(12), t(13))))
        assertEquals(1, r.parametres().plagesProtegees.size)
        assertEquals(t(8), r.horaires().brief)
        assertEquals(15L, r.horaires().avanceMinutes)
    }
}
