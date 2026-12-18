package app.brasdroit.domain.modes

import app.brasdroit.domain.planning.DAKAR
import app.brasdroit.domain.planning.JOUR
import app.brasdroit.domain.planning.PARAMS
import app.brasdroit.domain.planning.Planificateur
import app.brasdroit.domain.planning.evt
import app.brasdroit.domain.planning.h
import app.brasdroit.domain.rappels.TypeRappel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalTime

class ModesTest {
    private val brief = LocalTime.of(10, 0)

    @Test
    fun `le mode normal ne bride rien`() {
        TypeRappel.entries.forEach {
            assertEquals(Politique(notifier = true, parler = true), Modes.politique(Mode.NORMAL, it))
        }
    }

    @Test
    fun `la concentration coupe la voix et les relances mais garde les notifications`() {
        assertFalse(Modes.politique(Mode.CONCENTRATION, TypeRappel.RELANCE).notifier)
        listOf(TypeRappel.ANTICIPE, TypeRappel.A_LHEURE, TypeRappel.BRIEF, TypeRappel.BILAN).forEach {
            assertEquals(Politique(notifier = true, parler = false), Modes.politique(Mode.CONCENTRATION, it))
        }
    }

    @Test
    fun `le repos coupe aussi le bilan mais pas les rendez-vous`() {
        assertFalse(Modes.politique(Mode.REPOS, TypeRappel.BILAN).notifier)
        assertFalse(Modes.politique(Mode.REPOS, TypeRappel.RELANCE).notifier)
        assertTrue(Modes.politique(Mode.REPOS, TypeRappel.A_LHEURE).notifier)
        assertFalse(Modes.politique(Mode.REPOS, TypeRappel.A_LHEURE).parler)
    }

    @Test
    fun `un mode echu redevient normal tout seul`() {
        val c = Modes.concentration(h(9), 60)
        assertEquals(Mode.CONCENTRATION, Modes.effectif(c, h(9, 59)))
        assertEquals(Mode.NORMAL, Modes.effectif(c, h(10)))
        assertEquals(Mode.NORMAL, Modes.effectif(c, h(23)))
    }

    @Test
    fun `le repos dure jusqu'au prochain brief`() {
        assertEquals(h(10), Modes.repos(h(8), DAKAR, brief).jusqua)
        assertEquals(h(10).plusSeconds(86_400), Modes.repos(h(15), DAKAR, brief).jusqua)
    }

    @Test
    fun `encoder puis decoder redonne le meme mode`() {
        val c = Modes.concentration(h(9), 120)
        assertEquals(c, Modes.decoder(Modes.encoder(c)))
        assertEquals(ModeActif(), Modes.decoder(Modes.encoder(ModeActif())))
    }

    @Test
    fun `un texte abime redonne le mode normal`() {
        listOf(null, "", "n'importe quoi", "CONCENTRATION|", "CONCENTRATION|abc", "REPOS").forEach {
            assertEquals(ModeActif(), Modes.decoder(it))
        }
    }

    @Test
    fun `un mode temporaire sans fin est refuse`() {
        runCatching { ModeActif(Mode.REPOS, null) }.let { assertTrue(it.isFailure) }
    }

    @Test
    fun `le widget montre ce qui est en cours puis ce qui suit`() {
        val plan = Planificateur.planifier(JOUR, emptyList(), listOf(evt(1, h(10), h(11))), PARAMS, h(6))
        val avant = Widget.vue(plan, h(9), DAKAR)
        assertEquals("Ensuite", avant.etiquette)
        assertEquals("Événement 1", avant.titre)
        assertEquals("à 10:00", avant.heure)
        val pendant = Widget.vue(plan, h(10, 30), DAKAR)
        assertEquals("En cours", pendant.etiquette)
        assertEquals("jusqu'à 11:00", pendant.heure)
        assertEquals("Plus rien de prévu aujourd'hui", Widget.vue(plan, h(12), DAKAR).titre)
    }

    @Test
    fun `la liste du widget garde ce qui reste, dans l'ordre, et se limite`() {
        val plan =
            Planificateur.planifier(
                JOUR,
                emptyList(),
                listOf(evt(1, h(14), h(15)), evt(2, h(8), h(9)), evt(3, h(10), h(11))),
                PARAMS,
                h(6),
            )
        val lignes = Widget.agenda(plan, h(9, 30), DAKAR, 2)
        assertEquals(listOf("Événement 3", "Événement 1"), lignes.map { it.titre })
        assertEquals("10:00", lignes.first().heure)
        assertEquals(1, Widget.agenda(plan, h(9, 30), DAKAR, 1).size)
        assertTrue(Widget.agenda(plan, h(20), DAKAR, 5).isEmpty())
    }

    @Test
    fun `le point de controle est coupe en repos et muet en concentration`() {
        val repos = Modes.politique(Mode.REPOS, TypeRappel.VERIFICATION)
        assertFalse(repos.notifier || repos.parler)
        assertFalse(Modes.politique(Mode.CONCENTRATION, TypeRappel.VERIFICATION).parler)
        assertTrue(Modes.politique(Mode.NORMAL, TypeRappel.VERIFICATION).parler)
    }
}
