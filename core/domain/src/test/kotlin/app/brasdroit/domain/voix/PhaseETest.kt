package app.brasdroit.domain.voix

import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Tache
import app.brasdroit.domain.rappels.Horaires
import app.brasdroit.domain.rappels.Rappels
import app.brasdroit.domain.rappels.TypeRappel
import app.brasdroit.domain.reglages.Reglages
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class PhaseETest {
    private val zone = ZoneId.of("Africa/Dakar")
    private val samedi = LocalDate.of(2026, 12, 19)
    private val maintenant = samedi.atTime(9, 0).atZone(zone).toInstant()

    private fun e(
        titre: String,
        jour: LocalDate,
        h: Int,
    ) = Evenement(
        titre.hashCode().toLong(),
        titre,
        jour.atTime(h, 0).atZone(zone).toInstant(),
        jour.atTime(h + 1, 0).atZone(zone).toInstant(),
    )

    @Test
    fun `les reglages du mode secretaire se gardent`() {
        val r = Reglages(resume = true, finReunion = true)
        assertEquals(r, Reglages.decoder(r.encoder()))
        assertEquals(Reglages(), Reglages.decoder("brief=10:00"))
        val silence =
            Reglages(
                silenceDebut = java.time.LocalTime.of(21, 30),
                silenceFin = java.time.LocalTime.of(7, 0),
                verificationHeures = 5,
            )
        assertEquals(silence, Reglages.decoder(silence.encoder()))
        assertEquals(3, Reglages().verificationHeures)
        assertTrue(r.horaires().finReunion)
    }

    @Test
    fun `la fin d'un rendez-vous n'est rappelee qu'en mode secretaire`() {
        val reunion = e("Réunion RH", samedi, 14)
        val sans = Rappels.prochains(maintenant, zone, listOf(reunion), emptyList())
        assertTrue(sans.none { it.type == TypeRappel.FIN })
        val avec = Rappels.prochains(maintenant, zone, listOf(reunion), emptyList(), Horaires(finReunion = true))
        val fin = avec.single { it.type == TypeRappel.FIN }
        assertEquals(reunion.fin, fin.quand)
        assertTrue(Rappels.phrase(fin, zone).startsWith("« Réunion RH » est terminé."))
    }

    @Test
    fun `le resume dit le prochain rendez-vous et les taches du jour`() {
        val taches =
            listOf(
                Tache(
                    1,
                    "Signer",
                    "Hôpital",
                    30,
                    3,
                    maintenant,
                    echeance = samedi.atTime(18, 0).atZone(zone).toInstant(),
                ),
            )
        assertEquals(
            "Prochain : Réunion RH, à 14 h · 1 tâche due aujourd'hui",
            Secretaire.resume(listOf(e("Réunion RH", samedi, 14)), taches, maintenant, zone),
        )
        assertEquals(
            "Prochain : Cours, demain à 8 h · aucune tâche due aujourd'hui",
            Secretaire.resume(listOf(e("Cours", samedi.plusDays(1), 8)), emptyList(), maintenant, zone),
        )
        assertEquals(
            "Plus de rendez-vous prévu · aucune tâche due aujourd'hui",
            Secretaire.resume(emptyList(), emptyList(), maintenant, zone),
        )
    }
}
