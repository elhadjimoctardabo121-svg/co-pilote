package app.brasdroit.domain.voix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** Les phrases d'un secrétaire : dates précises, événement ou tâche, répétition, nombres dits en lettres. */
class PhaseATest {
    private fun evt(texte: String) = AnalyseurCommande.analyser(texte) as Commande.AjouterEvenement

    private fun tache(texte: String) = AnalyseurCommande.analyser(texte) as Commande.AjouterTache

    @Test
    fun `une conference a une date precise`() {
        val c = evt("ajoute conférence à l'université de Thiès le 12 janvier à 9h")
        assertEquals("Conférence à l'université de Thiès", c.titre)
        assertEquals(DateDite(12, 1), c.dateDite)
        assertEquals(LocalTime.of(9, 0), c.heure)
    }

    @Test
    fun `une tache avec date precise garde un titre net`() {
        val c = tache("ajoute envoyer le rapport au ministère pour le 30 décembre")
        assertEquals("envoyer le rapport au ministère", c.titre)
        assertEquals(DateDite(30, 12), c.date)
        val d = tache("rappelle-moi de payer les salaires le 25")
        assertEquals("payer les salaires", d.titre)
        assertEquals(DateDite(25), d.date)
    }

    @Test
    fun `dans deux heures et dans trois jours`() {
        val a = tache("rappelle-moi dans 2 heures de relancer le client")
        assertEquals(120, a.dansMinutes)
        assertEquals("relancer le client", a.titre)
        val b = tache("ajoute appeler le directeur dans 3 jours")
        assertEquals(DateDite(dansJours = 3), b.date)
        assertEquals("appeler le directeur", b.titre)
    }

    @Test
    fun `un jour et une heure sans verbe font un evenement`() {
        val a = evt("ajoute conseil de classe jeudi 17h")
        assertEquals(EcheanceDite.JEUDI, a.jour)
        assertEquals(LocalTime.of(17, 0), a.heure)
        assertEquals("Conseil de classe", a.titre)
        val b = evt("ajoute vol Dakar Paris le 20 janvier à 23h")
        assertEquals(DateDite(20, 1), b.dateDite)
        assertEquals(LocalTime.of(23, 0), b.heure)
        val c = evt("ajoute déjeuner avec le client demain midi")
        assertEquals(EcheanceDite.DEMAIN, c.jour)
        assertEquals(LocalTime.NOON, c.heure)
        assertEquals("Déjeuner avec le client", c.titre)
    }

    @Test
    fun `un verbe d'action reste une tache`() {
        val c = tache("ajoute appeler Moussa à 16h aujourd'hui")
        assertEquals("appeler Moussa", c.titre)
        assertEquals(LocalTime.of(16, 0), c.heure)
    }

    @Test
    fun `tous les mardis est une repetition`() {
        val c = evt("ajoute cours tous les mardis de 10h à 12h")
        assertEquals("Cours", c.titre)
        assertEquals(Frequence.SEMAINE, c.repetition?.frequence)
        assertEquals(setOf(DayOfWeek.TUESDAY), c.repetition?.jours)
        assertEquals(120, c.dureeMinutes)
        val d = evt("réunion de direction tous les lundis à 8h")
        assertEquals("Réunion de direction", d.titre)
        assertEquals(setOf(DayOfWeek.MONDAY), d.repetition?.jours)
    }

    @Test
    fun `plusieurs jours et une fin`() {
        val c = evt("ajoute cours tous les lundis et jeudis à 8h jusqu'au 30 juin")
        assertEquals(setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), c.repetition?.jours)
        assertEquals(DateDite(30, 6), c.repetition?.jusqua)
        assertEquals("Cours", c.titre)
        assertEquals("tous les lundis et jeudis jusqu'au 30 juin", c.repetition?.dit())
    }

    @Test
    fun `chaque jour et chaque mois`() {
        assertEquals(Frequence.JOUR, evt("ajoute point équipe chaque jour à 9h").repetition?.frequence)
        assertEquals(Frequence.MOIS, evt("ajoute comité tous les mois à 15h").repetition?.frequence)
    }

    @Test
    fun `lieu, rappel et titre nets`() {
        val c = evt("ajoute réunion avec les fournisseurs lundi à 9h salle du conseil rappel une heure avant")
        assertEquals("Réunion avec les fournisseurs", c.titre)
        assertEquals("salle du conseil", c.lieu)
        assertEquals(60, c.rappelMinutes)
        val d = evt("ajoute rendez-vous chez le notaire lundi prochain à 11h")
        assertEquals("Rendez-vous chez le notaire", d.titre)
        assertEquals("chez le notaire", d.lieu)
    }

    @Test
    fun `urgence dite et mot tache`() {
        val c = tache("tâche urgente signer les arrêtés aujourd'hui")
        assertEquals("signer les arrêtés", c.titre)
        assertEquals(5, c.importance)
        assertEquals(EcheanceDite.AUJOURDHUI, c.echeance)
        val d = evt("ajoute convocation du comité mardi prochain à 10h importance haute")
        assertEquals("Convocation du comité", d.titre)
    }

    @Test
    fun `demain matin donne une heure par defaut`() {
        val c = tache("rappelle-moi d'appeler la banque demain matin")
        assertEquals("appeler la banque", c.titre)
        assertEquals(LocalTime.of(9, 0), c.heure)
    }

    @Test
    fun `les nombres dits en lettres`() {
        val a = evt("ajoute réunion demain à quatorze heures trente")
        assertEquals(LocalTime.of(14, 30), a.heure)
        val b = evt("ajoute réunion le douze janvier à neuf heures pendant deux heures")
        assertEquals(DateDite(12, 1), b.dateDite)
        assertEquals(LocalTime.of(9, 0), b.heure)
        assertEquals(120, b.dureeMinutes)
        assertEquals(LocalTime.of(7, 45), evt("ajoute réunion demain à huit heures moins le quart").heure)
        assertEquals(LocalTime.of(15, 30), evt("ajoute réunion demain à trois heures et demie").heure)
        assertEquals(LocalTime.of(5, 0), evt("ajoute réunion demain à cinq heures du matin").heure)
        assertEquals(LocalTime.of(20, 0), evt("ajoute réunion demain à huit heures du soir").heure)
        assertEquals(DateDite(31, 12), evt("ajoute réunion le trente et un décembre à dix heures").dateDite)
    }

    @Test
    fun `convertisseur de nombres`() {
        assertEquals("97", Nombres.enChiffres("quatre-vingt-dix-sept"))
        assertEquals("2027", Nombres.enChiffres("deux mille vingt-sept"))
        assertEquals("71", Nombres.enChiffres("soixante et onze"))
        assertEquals("120", Nombres.enChiffres("cent vingt"))
        assertEquals("un rendez-vous", Nombres.enChiffres("un rendez-vous"))
        assertEquals("le 1 janvier", Nombres.enChiffres("le premier janvier"))
        assertEquals("à 14 heures 30", Nombres.enChiffres("à quatorze heures trente"))
    }

    @Test
    fun `calcul des dates`() {
        val auj = LocalDate.of(2026, 12, 19)
        assertEquals(LocalDate.of(2027, 1, 12), DateDite(12, 1).resoudre(auj))
        assertEquals(LocalDate.of(2026, 12, 25), DateDite(25).resoudre(auj))
        assertEquals(LocalDate.of(2027, 1, 18), DateDite(18).resoudre(auj))
        assertEquals(LocalDate.of(2026, 12, 22), DateDite(dansJours = 3).resoudre(auj))
        assertEquals(LocalDate.of(2026, 12, 31), DateDite(finDeMois = true).resoudre(auj))
        assertEquals(LocalDate.of(2026, 12, 19), DateDite(19, 12).resoudre(auj))
        assertNull(DateDite(30, 2).resoudre(auj))
        assertEquals(LocalDate.of(2028, 2, 29), DateDite(29, 2, 2028).resoudre(auj))
    }

    @Test
    fun `dates d'une serie`() {
        val r = Repetition(Frequence.SEMAINE, setOf(DayOfWeek.TUESDAY))
        val dates = r.dates(LocalDate.of(2026, 12, 22), LocalDate.of(2027, 1, 12), 40)
        assertEquals(
            listOf(
                LocalDate.of(2026, 12, 22),
                LocalDate.of(2026, 12, 29),
                LocalDate.of(2027, 1, 5),
                LocalDate.of(2027, 1, 12),
            ),
            dates,
        )
        assertTrue(Repetition(Frequence.JOUR).dates(LocalDate.of(2026, 12, 22), null, 5).size == 5)
    }

    @Test
    fun `une note du calendrier avec une date precise`() {
        val c = Evenements.depuisNote("conférence le 12 janvier à 9h", LocalDate.of(2026, 12, 19))
        assertEquals(LocalDate.of(2027, 1, 12), c?.date)
    }
}

class ComptageTest {
    private fun a(t: String) = AnalyseurCommande.analyser(t)

    @Test
    fun `combien de reunions`() {
        assertEquals(Commande.Compter("reunions", Periode.SEMAINE), a("combien de réunions ai-je cette semaine"))
        assertEquals(Commande.Compter("reunions", Periode.DEMAIN), a("combien de réunions demain"))
        assertEquals(Commande.Compter("cours", Periode.SEMAINE_PROCHAINE), a("combien de cours la semaine prochaine"))
        assertEquals(Commande.Compter("reunions", Periode.DEMAIN), a("ai-je des réunions demain"))
        assertEquals(Commande.Compter("rendez vous", Periode.SEMAINE), a("combien de rendez-vous cette semaine"))
    }

    @Test
    fun `les bornes d'une semaine vont du lundi au dimanche`() {
        val samedi = LocalDate.of(2026, 12, 19)
        assertEquals(LocalDate.of(2026, 12, 14) to LocalDate.of(2026, 12, 21), Periode.SEMAINE.bornes(samedi))
        assertEquals(LocalDate.of(2026, 12, 21) to LocalDate.of(2026, 12, 28), Periode.SEMAINE_PROCHAINE.bornes(samedi))
        assertEquals(LocalDate.of(2026, 12, 1) to LocalDate.of(2027, 1, 1), Periode.MOIS.bornes(samedi))
    }

    @Test
    fun `le compte ignore ce qui n'est pas une reunion`() {
        val zone = java.time.ZoneId.of("Africa/Dakar")

        fun e(
            id: Long,
            titre: String,
            h: Int,
        ) = app.brasdroit.domain.planning.Evenement(
            id,
            titre,
            LocalDate
                .of(2026, 12, 21)
                .atTime(h, 0)
                .atZone(zone)
                .toInstant(),
            LocalDate
                .of(2026, 12, 21)
                .atTime(h + 1, 0)
                .atZone(zone)
                .toInstant(),
        )
        val liste = listOf(e(1, "Réunion budget", 9), e(2, "Envoyer l'annonce WhatsApp", 10), e(3, "Réunion RH", 14))
        val phrase = Reponses.compter("reunions", Periode.SEMAINE, liste, zone)
        assertTrue(phrase, phrase.startsWith("2 réunions cette semaine"))
        val cours = Reponses.compter("cours", Periode.SEMAINE, liste, zone)
        assertTrue(cours, cours.startsWith("Aucun cours cette semaine dans les titres de l'agenda. Il y a 3 autres"))
        val tous = Reponses.compter("rendez vous", Periode.SEMAINE, liste, zone)
        assertTrue(tous, tous.startsWith("3 rendez-vous cette semaine : lundi 21 à 09:00, Réunion budget"))
        val une = Reponses.compter("reunions", Periode.SEMAINE, liste.take(1), zone)
        assertTrue(une, une.startsWith("1 réunion cette semaine"))
        val aucune = Reponses.compter("reunions", Periode.SEMAINE, liste.drop(1).take(1), zone)
        assertTrue(aucune, aucune.startsWith("Aucune réunion cette semaine"))
        assertEquals("Rien dans l'agenda demain.", Reponses.compter("reunions", Periode.DEMAIN, emptyList(), zone))
    }
}

class QuestionsAgendaTest {
    private val zone = java.time.ZoneId.of("Africa/Dakar")
    private val jeudi = LocalDate.of(2026, 12, 24)

    private fun e(
        titre: String,
        h: Int,
        m: Int = 0,
        duree: Long = 60,
    ) = app.brasdroit.domain.planning.Evenement(
        titre.hashCode().toLong(),
        titre,
        jeudi.atTime(h, m).atZone(zone).toInstant(),
        jeudi
            .atTime(h, m)
            .plusMinutes(duree)
            .atZone(zone)
            .toInstant(),
    )

    @Test
    fun `les questions de disponibilite sont reconnues`() {
        val q = AnalyseurCommande.analyser("suis-je libre jeudi à 14h")
        assertEquals(Commande.Disponible(EcheanceDite.JEUDI, null, java.time.LocalTime.of(14, 0)), q)
        val r = AnalyseurCommande.analyser("est-ce que je suis disponible le 22 décembre")
        assertTrue(r.toString(), r is Commande.Disponible && r.date?.jour == 22 && r.heure == null)
        assertEquals(Commande.TempsLibre, AnalyseurCommande.analyser("combien de temps libre"))
    }

    @Test
    fun `fetes et evenement sans heure`() {
        assertEquals(Commande.Fete("noel"), AnalyseurCommande.analyser("quand est Noël"))
        assertEquals(Commande.Fete("tabaski"), AnalyseurCommande.analyser("c'est quand la Tabaski"))
        assertEquals(Commande.Fete(null), AnalyseurCommande.analyser("quels sont les prochains jours fériés"))
        assertTrue(AnalyseurCommande.analyser("un événement pour le 22") is Commande.Incomplet)
        assertTrue(AnalyseurCommande.analyser("ajoute un événement pour le 22") is Commande.Incomplet)
        assertTrue(AnalyseurCommande.analyser("ajoute un événement le 22 à 10h") !is Commande.Incomplet)
    }

    @Test
    fun `la disponibilite se lit dans l'agenda du jour`() {
        val jour = listOf(e("Réunion RH", 13, 30, 90), e("Cours", 16))
        assertEquals(
            "Non, jeudi 24 décembre à 14 h vous avez : Réunion RH (13:30-15:00). C'est Noël, jour férié."
                .replace(
                    "Noël",
                    "Noël",
                ).let { it.substringBefore(" C'est") },
            ReponsesAgenda.disponible(jeudi, java.time.LocalTime.of(14, 0), jour, zone).substringBefore(" C'est"),
        )
        val libre = ReponsesAgenda.disponible(jeudi, java.time.LocalTime.of(10, 0), jour, zone)
        assertTrue(libre, libre.startsWith("Oui, vous êtes libre jeudi 24 décembre à 10 h. Ensuite : Réunion RH"))
        val noel = ReponsesAgenda.disponible(LocalDate.of(2026, 12, 25), null, emptyList(), zone)
        assertEquals("Rien dans l'agenda vendredi 25 décembre : vous êtes libre. C'est Noël, jour férié.", noel)
    }

    @Test
    fun `les fetes sont datees`() {
        val noel = ReponsesAgenda.fete("noel", LocalDate.of(2026, 12, 19))
        assertEquals("Noël le vendredi 25 décembre 2026 (dans 6 jours, férié).", noel)
        val prochains = ReponsesAgenda.fete(null, LocalDate.of(2026, 12, 19))
        assertTrue(prochains, prochains.startsWith("Prochains jours fériés : Noël le vendredi 25 décembre 2026"))
        assertTrue(ReponsesAgenda.alerteFerie(LocalDate.of(2026, 12, 25)).contains("Noël"))
        assertEquals("", ReponsesAgenda.alerteFerie(LocalDate.of(2026, 12, 24)))
    }

    @Test
    fun `un rendez-vous generique prend son lieu dans le titre`() {
        val c =
            AnalyseurCommande.analyser(
                "ajoute rendez-vous chez le notaire le 25 à 10h",
            ) as Commande.AjouterEvenement
        assertEquals("Rendez-vous chez le notaire", c.titre)
    }
}

class FetesPiegesTest {
    @Test
    fun `un mot proche d'une fete ne la declenche pas`() {
        val r = AnalyseurCommande.analyser("quand est-ce que je travaille demain")
        assertTrue(r.toString(), r !is Commande.Fete)
    }
}

class ChangementsAgendaTest {
    private val zone = java.time.ZoneId.of("Africa/Dakar")
    private val samedi = LocalDate.of(2026, 12, 19)
    private val maintenant = samedi.atTime(15, 0).atZone(zone).toInstant()

    private fun e(
        id: Long,
        titre: String,
        jour: LocalDate,
        h: Int,
    ) = app.brasdroit.domain.planning.Evenement(
        id * 1000,
        titre,
        jour.atTime(h, 0).atZone(zone).toInstant(),
        jour.atTime(h + 1, 0).atZone(zone).toInstant(),
        serieId = id,
    )

    private val agenda =
        listOf(
            e(1, "Réunion RH", LocalDate.of(2026, 12, 24), 14),
            e(2, "Réunion budget", LocalDate.of(2026, 12, 22), 10),
            e(3, "Conseil de classe", LocalDate.of(2026, 12, 22), 17),
            e(4, "Rendez-vous chez le notaire", LocalDate.of(2026, 12, 28), 10),
        )

    private fun a(t: String) = AnalyseurCommande.analyser(t)

    @Test
    fun `annuler et deplacer sont compris`() {
        val annule = a("annule la réunion de jeudi") as Commande.AnnulerEvenement
        assertEquals("reunion", annule.cible.mots)
        assertEquals(EcheanceDite.JEUDI, annule.cible.quand.jour)
        val deplace = a("déplace le conseil de classe à 18h") as Commande.DeplacerEvenement
        assertEquals("conseil classe", deplace.cible.mots)
        assertEquals(java.time.LocalTime.of(18, 0), deplace.vers.heure)
        val vers = a("déplace la réunion de jeudi à vendredi 10h") as Commande.DeplacerEvenement
        assertEquals(EcheanceDite.JEUDI, vers.cible.quand.jour)
        assertEquals(EcheanceDite.VENDREDI, vers.vers.jour)
        val reporte = a("reporte le rendez-vous chez le notaire au 30") as Commande.DeplacerEvenement
        assertTrue(reporte.reporte)
        assertEquals(30, reporte.vers.date?.jour)
    }

    @Test
    fun `un report de tache reste un report de tache`() {
        assertTrue(a("reporte appeler le maçon à demain") !is Commande.DeplacerEvenement)
        assertTrue(a("supprime la tâche acheter du pain") !is Commande.AnnulerEvenement)
    }

    @Test
    fun `le bon rendez-vous est trouve`() {
        val jeudi = (a("annule la réunion de jeudi") as Commande.AnnulerEvenement).cible
        assertEquals(listOf(1L), ChangementsAgenda.trouver(jeudi, agenda, maintenant, zone).map { it.serieId })
        val toutes = (a("annule la réunion") as Commande.AnnulerEvenement).cible
        assertEquals(2, ChangementsAgenda.trouver(toutes, agenda, maintenant, zone).size)
        val notaire = (a("annule mon rendez-vous chez le notaire") as Commande.AnnulerEvenement).cible
        assertEquals(listOf(4L), ChangementsAgenda.trouver(notaire, agenda, maintenant, zone).map { it.serieId })
        val budget = (a("annule la réunion de 10h") as Commande.AnnulerEvenement).cible
        assertEquals(listOf(2L), ChangementsAgenda.trouver(budget, agenda, maintenant, zone).map { it.serieId })
    }

    @Test
    fun `le deplacement garde la duree et signale les conflits`() {
        val c = a("déplace la réunion budget à 17h") as Commande.DeplacerEvenement
        val budget = agenda[1]
        val nouveau = ChangementsAgenda.nouveauDebut(budget, c.vers, samedi, zone)!!
        assertEquals(
            LocalDate
                .of(2026, 12, 22)
                .atTime(17, 0)
                .atZone(zone)
                .toInstant(),
            nouveau,
        )
        val genes = ChangementsAgenda.genes(budget, nouveau, agenda)
        assertEquals(listOf("Conseil de classe"), genes.map { it.titre })
        val q = ChangementsAgenda.questionDeplacement(budget, nouveau, genes, zone)
        assertTrue(
            q,
            q.startsWith("Je déplace « Réunion budget » du mardi 22 décembre à 10 h au mardi 22 décembre à 17 h."),
        )
        assertTrue(q, q.contains("déjà pris par : Conseil de classe"))
    }
}

class BrouillonsTest {
    private val samedi = LocalDate.of(2026, 12, 19)
    private val jeudi = LocalDate.of(2026, 12, 24)

    @Test
    fun `la dictee pre-remplit un rendez-vous du jour touche`() {
        val b = Brouillons.dicte("réunion des parents d'élèves à 15h salle B rappel 30 minutes avant", jeudi, samedi)
        assertEquals(TypeActivite.RENDEZ_VOUS, b.type)
        assertEquals(jeudi, b.date)
        assertEquals(java.time.LocalTime.of(15, 0), b.heure)
        assertEquals("salle B", b.lieu)
        assertEquals(30, b.rappelMinutes)
        assertTrue(b.complet)
    }

    @Test
    fun `un jour dit remplace le jour touche`() {
        val b = Brouillons.dicte("conseil de classe le 22 décembre à 17h", jeudi, samedi)
        assertEquals(LocalDate.of(2026, 12, 22), b.date)
        val serie = Brouillons.dicte("cours de géographie tous les mardis de 10h à 12h", jeudi, samedi)
        assertEquals(Frequence.SEMAINE, serie.repetition?.frequence)
        assertEquals(120, serie.dureeMinutes)
    }

    @Test
    fun `une tache dictee garde son urgence et sa categorie`() {
        val b = Brouillons.dicte("signer les congés du personnel urgent", jeudi, samedi)
        assertEquals(TypeActivite.TACHE, b.type)
        assertEquals("Signer les congés du personnel", b.titre)
        assertEquals(jeudi, b.date)
        assertTrue(b.importance != null && b.importance!! >= 4)
        assertTrue(b.complet)
    }

    @Test
    fun `une repetition choisie a la main est ancree sur le jour`() {
        val r = Brouillons.repetition(Frequence.SEMAINE, jeudi, LocalDate.of(2027, 6, 30))!!
        assertEquals(setOf(java.time.DayOfWeek.THURSDAY), r.jours)
        assertEquals(LocalDate.of(2027, 6, 30), r.jusqua?.resoudre(jeudi))
        assertEquals(null, Brouillons.repetition(null, jeudi, null))
        assertTrue(!Brouillon(date = jeudi, titre = "Réunion").complet)
    }
}
