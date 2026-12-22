package app.brasdroit.domain.abonnement

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class LicenceTest {
    private val debut = LocalDate.of(2026, 12, 22)
    private val neuve = DonneesLicence(debut)
    private val id = "K7F2-9QXM"

    private fun code(
        f: Formule,
        n: Long,
    ) = Contenu(id, f, n)

    private fun activer(
        d: DonneesLicence,
        c: Contenu,
        jour: LocalDate,
    ) = Licence.activer(d, id, c, jour) as Activation.Faite

    @Test
    fun `essai de 30 jours, puis 3 jours de grace, puis fin`() {
        assertEquals(EtatLicence.Essai(debut.plusDays(30), 30), Licence.etat(neuve, debut))
        assertEquals(EtatLicence.Essai(debut.plusDays(30), 1), Licence.etat(neuve, debut.plusDays(29)))
        assertEquals(EtatLicence.Grace(debut.plusDays(30), 3), Licence.etat(neuve, debut.plusDays(30)))
        assertTrue(Licence.etat(neuve, debut.plusDays(32)).actif)
        assertEquals(EtatLicence.Termine(debut.plusDays(30)), Licence.etat(neuve, debut.plusDays(33)))
        assertFalse(Licence.etat(neuve, debut.plusDays(33)).actif)
    }

    @Test
    fun `un code achete pendant l'essai s'ajoute apres l'essai`() {
        val a = activer(neuve, code(Formule.MOIS, 1), debut.plusDays(10))
        assertEquals(debut.plusDays(60), a.fin)
        assertEquals(EtatLicence.Abonne(debut.plusDays(60), 50), Licence.etat(a.donnees, debut.plusDays(10)))
    }

    @Test
    fun `les codes s'ajoutent bout a bout, et repartent d'aujourd'hui apres la fin`() {
        val un = activer(neuve, code(Formule.MOIS, 1), debut.plusDays(40))
        assertEquals(debut.plusDays(70), un.fin)
        val deux = activer(un.donnees, code(Formule.AN, 2), debut.plusDays(50))
        assertEquals(debut.plusDays(70 + 365), deux.fin)
    }

    @Test
    fun `un code ne sert qu'une fois et seulement pour son telephone`() {
        val a = activer(neuve, code(Formule.MOIS, 7), debut)
        assertTrue(Licence.activer(a.donnees, id, code(Formule.MOIS, 7), debut) is Activation.Refusee)
        assertTrue(Licence.activer(neuve, "AAAA-BBBB", code(Formule.MOIS, 8), debut) is Activation.Refusee)
    }

    @Test
    fun `reculer l'horloge ne prolonge pas l'abonnement`() {
        val vue = Licence.vu(neuve, debut.plusDays(40))
        assertEquals(EtatLicence.Termine(debut.plusDays(30)), Licence.etat(vue, debut.plusDays(5)))
        val a = activer(vue, code(Formule.MOIS, 1), debut.plusDays(5))
        assertEquals(debut.plusDays(70), a.fin)
    }

    @Test
    fun `renouveler est propose 3 jours avant la fin`() {
        assertFalse(Licence.aRenouveler(Licence.etat(neuve, debut.plusDays(26))))
        assertTrue(Licence.aRenouveler(Licence.etat(neuve, debut.plusDays(27))))
        assertTrue(Licence.aRenouveler(Licence.etat(neuve, debut.plusDays(31))))
    }
}
