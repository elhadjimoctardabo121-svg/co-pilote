package app.brasdroit.domain.planning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class CreneauxTest {
    private fun libres(
        evenements: List<Evenement> = emptyList(),
        p: Parametres = PARAMS,
        apres: java.time.Instant? = null,
    ) = Creneaux.libres(JOUR, evenements, p, apres)

    @Test
    fun `journee vide donne un seul creneau de 7 h a 21 h`() {
        val r = libres()
        assertEquals(listOf(Creneau(h(7), h(21))), r)
        assertEquals(840, r.single().minutes)
    }

    @Test
    fun `un evenement coupe la journee en deux`() {
        val r = libres(listOf(evt(1, h(9), h(10))))
        assertEquals(listOf(Creneau(h(7), h(9)), Creneau(h(10), h(21))), r)
    }

    @Test
    fun `des evenements qui se chevauchent sont fusionnes`() {
        val r = libres(listOf(evt(1, h(9), h(11)), evt(2, h(10), h(12))))
        assertEquals(listOf(Creneau(h(7), h(9)), Creneau(h(12), h(21))), r)
    }

    @Test
    fun `des evenements qui se suivent ne laissent aucun trou`() {
        val r = libres(listOf(evt(1, h(9), h(10)), evt(2, h(10), h(11))))
        assertEquals(listOf(Creneau(h(7), h(9)), Creneau(h(11), h(21))), r)
    }

    @Test
    fun `un evenement toute la journee ne bloque pas le temps`() {
        val jourEntier = evt(1, h(0), h(0, date = JOUR.plusDays(1)), toutLaJournee = true)
        assertEquals(listOf(Creneau(h(7), h(21))), libres(listOf(jourEntier)))
    }

    @Test
    fun `un evenement avant la fenetre est ignore et un evenement a cheval est rogne`() {
        val r = libres(listOf(evt(1, h(5), h(6)), evt(2, h(6), h(8))))
        assertEquals(listOf(Creneau(h(8), h(21))), r)
    }

    @Test
    fun `un evenement qui depasse la fin de journee est rogne`() {
        val r = libres(listOf(evt(1, h(20), h(23))))
        assertEquals(listOf(Creneau(h(7), h(20))), r)
    }

    @Test
    fun `un evenement d'un autre jour n'a aucun effet`() {
        val demain = evt(1, h(9, date = JOUR.plusDays(1)), h(10, date = JOUR.plusDays(1)))
        assertEquals(listOf(Creneau(h(7), h(21))), libres(listOf(demain)))
    }

    @Test
    fun `une plage protegee retire du temps libre`() {
        val p =
            Parametres(plagesProtegees = listOf(PlageProtegee("Déjeuner", LocalTime.of(13, 0), LocalTime.of(14, 0))))
        assertEquals(listOf(Creneau(h(7), h(13)), Creneau(h(14), h(21))), libres(p = p))
    }

    @Test
    fun `une plage protegee qui passe minuit coupe la fin de journee`() {
        val p =
            Parametres(
                finJournee = LocalTime.of(23, 0),
                plagesProtegees = listOf(PlageProtegee("Sommeil", LocalTime.of(22, 0), LocalTime.of(5, 0))),
            )
        assertEquals(listOf(Creneau(h(7), h(22))), libres(p = p))
    }

    @Test
    fun `une plage protegee qui passe minuit coupe aussi le debut de journee`() {
        val p =
            Parametres(
                debutJournee = LocalTime.of(4, 0),
                plagesProtegees = listOf(PlageProtegee("Sommeil", LocalTime.of(22, 0), LocalTime.of(5, 0))),
            )
        assertEquals(listOf(Creneau(h(5), h(21))), libres(p = p))
    }

    @Test
    fun `les creneaux trop courts sont ecartes`() {
        val r = libres(listOf(evt(1, h(7, 30), h(12)), evt(2, h(12, 10), h(20, 50))))
        assertEquals(listOf(Creneau(h(7), h(7, 30))), r)
    }

    @Test
    fun `pendant la journee en cours rien n'est propose avant maintenant arrondi aux 5 minutes`() {
        val r = libres(apres = h(10, 2))
        assertEquals(listOf(Creneau(h(10, 5), h(21))), r)
    }

    @Test
    fun `apres la fin de journee il ne reste rien`() {
        assertTrue(libres(apres = h(21, 30)).isEmpty())
    }

    @Test
    fun `un instant avant le debut de journee ne change rien`() {
        assertEquals(listOf(Creneau(h(7), h(21))), libres(apres = h(5)))
    }

    @Test
    fun `fuseau Paris les heures de travail suivent l'heure locale`() {
        val p = Parametres(zone = PARIS)
        val r = Creneaux.libres(JOUR, emptyList(), p)
        assertEquals(listOf(Creneau(h(7, zone = PARIS), h(21, zone = PARIS))), r)
    }

    @Test
    fun `passage a l'heure d'hiver une nuit de 25 heures`() {
        val p = Parametres(zone = PARIS, debutJournee = LocalTime.of(1, 0), finJournee = LocalTime.of(5, 0))
        val nuit = LocalDate.of(2026, 10, 25)
        assertEquals(300, Creneaux.libres(nuit, emptyList(), p).sumOf { it.minutes })
    }

    @Test
    fun `passage a l'heure d'ete une nuit de 23 heures`() {
        val p = Parametres(zone = PARIS, debutJournee = LocalTime.of(1, 0), finJournee = LocalTime.of(5, 0))
        val nuit = LocalDate.of(2026, 3, 29)
        assertEquals(180, Creneaux.libres(nuit, emptyList(), p).sumOf { it.minutes })
    }

    @Test
    fun `deux evenements qui se chevauchent forment un conflit`() {
        val a = evt(1, h(9), h(11))
        val b = evt(2, h(10), h(12))
        assertEquals(listOf(a to b), Creneaux.conflits(JOUR, listOf(b, a), DAKAR))
    }

    @Test
    fun `deux evenements qui se suivent ne sont pas en conflit`() {
        val r = Creneaux.conflits(JOUR, listOf(evt(1, h(9), h(10)), evt(2, h(10), h(11))), DAKAR)
        assertTrue(r.isEmpty())
    }

    @Test
    fun `dans une serie recurrente seule l'occurrence du jour bloque le temps`() {
        val serie =
            (0L..2L).map { i ->
                val d = JOUR.plusDays(i)
                evt(10 + i, h(9, date = d), h(10, date = d), serieId = 7)
            }
        assertEquals(listOf(Creneau(h(7), h(9)), Creneau(h(10), h(21))), libres(serie))
        val d = JOUR.plusDays(1)
        val demain = Creneaux.libres(d, serie, PARAMS)
        assertEquals(listOf(Creneau(h(7, date = d), h(9, date = d)), Creneau(h(10, date = d), h(21, date = d))), demain)
    }
}
