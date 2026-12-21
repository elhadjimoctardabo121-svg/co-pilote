package app.brasdroit.domain.voix

import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Tache
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

class PhaseCTest {
    private val zone = ZoneId.of("Africa/Dakar")
    private val samedi = LocalDate.of(2026, 12, 19)
    private val maintenant = samedi.atTime(9, 0).atZone(zone).toInstant()

    private fun a(t: String) = AnalyseurCommande.analyser(t)

    private fun e(
        titre: String,
        jour: LocalDate,
        h: Int,
        duree: Long = 60,
    ) = Evenement(
        titre.hashCode().toLong() + jour.dayOfMonth,
        titre,
        jour.atTime(h, 0).atZone(zone).toInstant(),
        jour
            .atTime(h, 0)
            .plusMinutes(duree)
            .atZone(zone)
            .toInstant(),
    )

    @Test
    fun `les familles de questions sont reconnues`() {
        assertEquals(AgendaPeriode(Periode.SEMAINE), a("qu'est-ce que j'ai cette semaine"))
        assertEquals(AgendaPeriode(Periode.SEMAINE_PROCHAINE), a("mon agenda de la semaine prochaine"))
        val date = a("qu'est-ce que j'ai le 22 décembre") as AgendaPeriode
        assertEquals(22, date.date?.jour)
        assertEquals(Commande.AgendaDe(EcheanceDite.DEMAIN), a("qu'est-ce que j'ai demain"))
        assertEquals(CreneauLibre(60, Periode.SEMAINE), a("trouve-moi un créneau d'une heure cette semaine"))
        val apresMidi = a("quand suis-je libre demain après-midi") as CreneauLibre
        assertEquals(EcheanceDite.DEMAIN, apresMidi.jour)
        assertEquals(PartieJour.APRES_MIDI, apresMidi.partie)
        assertEquals(30, (a("trouve-moi un créneau d'une demi-heure") as CreneauLibre).dureeMinutes)
        assertEquals(PremierDernier(true, EcheanceDite.DEMAIN), a("à quelle heure je commence demain"))
        assertEquals(PremierDernier(false, EcheanceDite.AUJOURDHUI), a("à quelle heure je finis"))
        assertEquals(Chercher("reunion rh"), a("quand est ma prochaine réunion RH"))
        assertEquals(Chercher("reunion"), a("quand est ma prochaine réunion"))
        assertEquals(Chercher("conseil de classe"), a("c'est quand le conseil de classe"))
        assertEquals(Charge(Periode.SEMAINE), a("ma semaine est-elle chargée"))
        assertEquals(HeuresDe("cours", Periode.SEMAINE), a("combien d'heures de cours cette semaine"))
    }

    @Test
    fun `taches et dates sont reconnues`() {
        assertEquals(TachesChoisies(urgentes = true), a("qu'est-ce qui est urgent"))
        assertEquals(TachesChoisies(jour = EcheanceDite.DEMAIN), a("mes tâches de demain"))
        assertEquals(TachesChoisies(periode = Periode.SEMAINE), a("mes tâches de cette semaine"))
        assertEquals(TachesChoisies(categorie = "hopital"), a("mes tâches hôpital"))
        assertEquals(Commande.MesTaches, a("mes tâches"))
        assertEquals(QuelleDate(), a("quel jour sommes-nous"))
        assertEquals(1, (a("quel jour tombe le 1er janvier") as QuelleDate).date?.jour)
        assertEquals(10, (a("quelle date dans 10 jours") as QuelleDate).date?.dansJours)
        assertEquals(Commande.Fete("tabaski"), a("dans combien de jours est la Tabaski"))
    }

    @Test
    fun `les anciennes commandes ne sont pas volees`() {
        assertEquals(Commande.Fete("noel"), a("quand est Noël"))
        assertEquals(Commande.Prochain, a("quand est mon prochain rendez-vous"))
        assertTrue(a("ajoute réunion demain à 10h") is Commande.AjouterEvenement)
        assertTrue(a("annule la réunion de jeudi") is Commande.AnnulerEvenement)
        assertTrue(a("suis-je libre jeudi à 14h") is Commande.Disponible)
    }

    @Test
    fun `les creneaux evitent les rendez-vous`() {
        val lundi = LocalDate.of(2026, 12, 21)
        val agenda = listOf(e("Cours", lundi, 8, 120), e("Réunion", lundi, 11, 60))
        val r =
            ReponsesPeriodes.creneaux(
                60,
                listOf(lundi),
                agenda,
                Journee(LocalTime.of(7, 0), LocalTime.of(14, 0)),
                null,
                maintenant,
                zone,
            )
        assertEquals(
            "Créneaux libres de 1 h : lundi 21 décembre de 7 h à 8 h ; lundi 21 décembre de 10 h à 11 h ; " +
                "lundi 21 décembre de 12 h à 14 h.",
            r,
        )
        val court =
            ReponsesPeriodes.creneaux(
                60,
                listOf(lundi),
                agenda,
                Journee(LocalTime.of(7, 0), LocalTime.of(14, 0)),
                PartieJour.MATIN,
                maintenant,
                zone,
            )
        assertTrue(court, court.endsWith("de 7 h à 8 h ; lundi 21 décembre de 10 h à 11 h.") && !court.contains("12 h"))
    }

    @Test
    fun `premier dernier charge heures et recherche`() {
        val lundi = LocalDate.of(2026, 12, 21)
        val mardi = lundi.plusDays(1)
        val agenda =
            listOf(
                e("Cours de législation", lundi, 8, 120),
                e("Réunion RH", lundi, 14),
                e("Cours d'économie", mardi, 10, 240),
            )
        assertEquals(
            "Lundi, vous commencez à 8 h avec Cours de législation.",
            ReponsesPeriodes.premierDernier(true, "lundi", agenda.take(2), zone),
        )
        assertEquals(
            "Lundi, vous finissez à 15 h, après Réunion RH.",
            ReponsesPeriodes.premierDernier(false, "lundi", agenda.take(2), zone),
        )
        val charge = ReponsesPeriodes.charge("cette semaine", listOf(lundi, mardi), agenda, zone)
        assertTrue(
            charge,
            charge.startsWith(
                "Cette semaine : 7 heures de rendez-vous, charge normale. Le jour le plus chargé : mardi 22 décembre",
            ),
        )
        assertEquals(
            "6 heures de cours cette semaine, en 2 fois.",
            ReponsesPeriodes.heuresDe("cours", "cette semaine", agenda),
        )
        assertTrue(
            ReponsesPeriodes
                .chercher(
                    "reunion rh",
                    agenda.drop(1).take(1),
                    zone,
                ).startsWith("Réunion RH : lundi 21 décembre à 14 h."),
        )
    }

    @Test
    fun `taches choisies et dates`() {
        fun t(
            id: Long,
            titre: String,
            importance: Int,
            jour: LocalDate?,
            categorie: String = "Hôpital / Administration",
        ) = Tache(
            id,
            titre,
            categorie,
            30,
            importance,
            maintenant,
            echeance = jour?.atTime(18, 0)?.atZone(zone)?.toInstant(),
        )
        val taches =
            listOf(
                t(1, "Signer les congés", 5, samedi.plusDays(3)),
                t(2, "Corriger les copies", 3, samedi.plusDays(1), "École"),
            )
        assertEquals(
            "1 tâche urgente : Signer les congés.",
            ReponsesTaches.choisies(TachesChoisies(urgentes = true), taches, maintenant, zone),
        )
        assertEquals(
            "1 tâche pour demain : Corriger les copies.",
            ReponsesTaches.choisies(TachesChoisies(jour = EcheanceDite.DEMAIN), taches, maintenant, zone),
        )
        assertEquals(
            "1 tâche dans « hopital » : Signer les congés.",
            ReponsesTaches.choisies(TachesChoisies(categorie = "hopital"), taches, maintenant, zone),
        )
        assertEquals("Nous sommes le samedi 19 décembre 2026.", ReponsesDates.quelleDate(QuelleDate(), samedi))
        assertTrue(
            ReponsesDates
                .quelleDate(
                    QuelleDate(DateDite(jour = 1, mois = 1)),
                    samedi,
                ).startsWith("Le vendredi 1 janvier 2027, dans 13 jours."),
        )
    }
}
