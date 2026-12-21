package app.brasdroit.domain.voix

import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Tache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class PhaseDTest {
    private val zone = ZoneId.of("Africa/Dakar")
    private val samedi = LocalDate.of(2026, 12, 19)
    private val maintenant = samedi.atTime(9, 0).atZone(zone).toInstant()

    private fun a(t: String) = AnalyseurCommande.analyser(t)

    private fun e(
        titre: String,
        jour: LocalDate,
        h: Int,
        m: Int = 0,
        duree: Long = 60,
    ) = Evenement(
        titre.hashCode().toLong(),
        titre,
        jour.atTime(h, m).atZone(zone).toInstant(),
        jour
            .atTime(h, m)
            .plusMinutes(duree)
            .atZone(zone)
            .toInstant(),
    )

    private fun t(
        id: Long,
        titre: String,
        importance: Int,
        jour: LocalDate?,
    ) = Tache(
        id,
        titre,
        "Hôpital",
        30,
        importance,
        maintenant,
        echeance = jour?.atTime(18, 0)?.atZone(zone)?.toInstant(),
    )

    @Test
    fun `les gestes de secretariat sont compris`() {
        assertEquals(Preparer(EcheanceDite.DEMAIN), a("que dois-je préparer pour demain"))
        assertEquals(Preparer(EcheanceDite.LUNDI), a("que dois-je préparer pour lundi"))
        assertEquals(Prioriser, a("par quoi je commence"))
        assertEquals(ReporterTout, a("reporte tout à demain"))
        val cr =
            a(
                "compte rendu : il faut envoyer le planning aux infirmiers. La réunion s'est bien passée.",
            ) as CompteRendu
        assertTrue(cr.texte, cr.texte.startsWith("Il faut envoyer le planning aux infirmiers"))
        val m = a("prépare un message pour annoncer la réunion de jeudi") as Message
        assertEquals("reunion", m.cible.mots)
        assertEquals(EcheanceDite.JEUDI, m.cible.quand.jour)
        assertTrue(a("reporte appeler le maçon à demain") !is ReporterTout)
    }

    @Test
    fun `preparation selon le type de rendez-vous`() {
        val lundi = LocalDate.of(2026, 12, 21)
        val r =
            Secretaire.preparer(
                "pour demain",
                listOf(e("Réunion RH", lundi, 9), e("Conseil de classe", lundi, 17)),
                listOf(t(1, "Signer les congés", 3, lundi)),
                zone,
            )
        assertEquals(
            "Pour demain : 9 h Réunion RH, préparez l'ordre du jour et les documents ; " +
                "17 h Conseil de classe, préparez les bulletins et les moyennes. " +
                "tâches à échéance : Signer les congés.",
            r,
        )
        assertEquals(
            "Rien de prévu pour demain : rien à préparer.",
            Secretaire.preparer("pour demain", emptyList(), emptyList(), zone),
        )
    }

    @Test
    fun `priorites, actions et alerte du soir`() {
        val taches =
            listOf(
                t(1, "Corriger les copies", 3, samedi.plusDays(2)),
                t(2, "Signer les congés", 5, samedi.plusDays(4)),
                t(3, "Rapport", 2, samedi.minusDays(1)),
            )
        assertEquals(
            "Commencez par : 1, Rapport (en retard) ; 2, Signer les congés (urgence 5/5) ; " +
                "3, Corriger les copies (urgence 3/5).",
            Secretaire.prioriser(taches, maintenant, zone),
        )
        val actions =
            Secretaire.actions(
                "La réunion s'est bien passée. Il faut envoyer le planning. " +
                    "Moussa doit relancer le fournisseur; rien d'autre",
            )
        assertEquals(listOf("Il faut envoyer le planning", "Moussa doit relancer le fournisseur"), actions)
        val demain = samedi.plusDays(1)
        assertEquals("", Secretaire.alerteDemain(listOf(e("Cours", demain, 10)), zone))
        val tot =
            Secretaire.alerteDemain(
                listOf(e("Surveillance", demain, 7, 30, 180), e("Cours", demain, 11, 0, 240)),
                zone,
            )
        assertTrue(tot, tot.contains("le premier à 7 h 30") && tot.contains("journée chargée"))
    }
}
