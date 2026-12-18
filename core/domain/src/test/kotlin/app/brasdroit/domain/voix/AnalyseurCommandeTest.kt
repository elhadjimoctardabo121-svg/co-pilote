package app.brasdroit.domain.voix

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AnalyseurCommandeTest {
    private fun a(s: String) = AnalyseurCommande.analyser(s)

    @Test
    fun `quoi maintenant sous plusieurs formes`() {
        assertEquals(Commande.QuoiMaintenant, a("Quoi maintenant ?"))
        assertEquals(Commande.QuoiMaintenant, a("Qu'est-ce que je fais"))
        assertEquals(Commande.QuoiMaintenant, a("c'est quoi ma prochaine tâche"))
    }

    @Test
    fun `journee et bilan`() {
        assertEquals(Commande.MaJournee, a("Donne-moi ma journée"))
        assertEquals(Commande.Bilan, a("le bilan"))
    }

    @Test
    fun `repeter et silence`() {
        assertEquals(Commande.Repeter, a("répète"))
        assertEquals(Commande.Silence, a("Stop"))
        assertEquals(Commande.Silence, a("tais-toi"))
    }

    @Test
    fun `ajout simple`() {
        assertEquals(
            Commande.AjouterTache("appeler le maçon", EcheanceDite.AUCUNE, null),
            a("ajoute appeler le maçon"),
        )
    }

    @Test
    fun `ajout avec echeance et duree`() {
        assertEquals(
            Commande.AjouterTache("corriger les copies", EcheanceDite.DEMAIN, 90),
            a("Ajoute une tâche corriger les copies demain pendant 90 minutes"),
        )
        assertEquals(
            Commande.AjouterTache("preparer le cours", EcheanceDite.AUJOURDHUI, 120),
            a("ajoute preparer le cours aujourd'hui pendant 2 heures"),
        )
    }

    @Test
    fun `rappelle moi`() {
        assertEquals(
            Commande.AjouterTache("passer au poulailler", EcheanceDite.AUCUNE, null),
            a("rappelle-moi de passer au poulailler"),
        )
    }

    @Test
    fun `fait avec et sans titre`() {
        assertEquals(Commande.Fait(""), a("c'est fait"))
        assertEquals(Commande.Fait("copies"), a("j'ai fini les copies"))
        assertEquals(Commande.Fait("rapport"), a("terminé le rapport"))
    }

    @Test
    fun `reporter`() {
        assertEquals(Commande.Reporter("rapport"), a("reporte le rapport à demain"))
        assertEquals(Commande.Reporter(""), a("reporter"))
    }

    @Test
    fun `texte inconnu ou vide n est jamais devine`() {
        assertTrue(a("quelle est la capitale du Mali") is Commande.Inconnue)
        assertTrue(a("   ") is Commande.Inconnue)
        assertTrue(a("ajoute") is Commande.Inconnue)
    }

    @Test
    fun `normalisation retire accents et ponctuation`() {
        assertEquals("qu est ce que je fais", AnalyseurCommande.normaliser("Qu'est-ce que je fais ?"))
    }

    @Test
    fun `une note vocale garde son texte et sa date`() {
        assertEquals(
            Commande.Noter("préparer le cours de géographie", EcheanceDite.DEMAIN),
            a("note vocale pour demain préparer le cours de géographie"),
        )
        assertEquals(
            Commande.Noter("appeler le directeur", EcheanceDite.AUCUNE),
            a("Prends note que appeler le directeur"),
        )
        assertEquals(Commande.Noter("acheter du riz", EcheanceDite.AUJOURDHUI), a("mémo acheter du riz aujourd'hui"))
    }

    @Test
    fun `note seul reste une tache et une note vide est refusee`() {
        assertTrue(a("note appeler le maçon") is Commande.AjouterTache)
        assertTrue(a("note vocale") is Commande.Inconnue)
    }

    @Test
    fun `de nouvelles facons de demander une tache`() {
        fun t(
            titre: String,
            e: EcheanceDite = EcheanceDite.AUCUNE,
            d: Int? = null,
        ) = Commande.AjouterTache(titre, e, d)
        assertEquals(t("appeler le directeur", EcheanceDite.DEMAIN), a("Rappelle-moi d'appeler le directeur demain"))
        assertEquals(t("corrige les copies", EcheanceDite.VENDREDI), a("il faut que je corrige les copies vendredi"))
        assertEquals(t("envoyer le rapport", EcheanceDite.LUNDI), a("n'oublie pas d'envoyer le rapport lundi"))
        assertEquals(t("acheter du pain", EcheanceDite.AUJOURDHUI), a("pense à acheter du pain ce soir"))
        assertEquals(
            t("préparer le cours", EcheanceDite.APRES_DEMAIN, 60),
            a("mets préparer le cours après-demain pendant 1 heure"),
        )
        assertEquals(t("appeler Paul", EcheanceDite.MARDI), a("je dois appeler Paul pour mardi prochain"))
    }

    @Test
    fun `de nouvelles facons de dire fait, reporter, journee`() {
        assertEquals(Commande.Fait("rapport"), a("c'est terminé le rapport"))
        assertEquals(Commande.Fait("rapport"), a("j'ai fait le rapport"))
        assertEquals(Commande.Reporter("rapport"), a("décale le rapport"))
        assertEquals(Commande.MaJournee, a("mon agenda"))
        assertEquals(Commande.QuoiMaintenant, a("je fais quoi"))
        assertEquals(Commande.Bilan, a("où j'en suis"))
    }

    @Test
    fun `les jours de semaine donnent leur prochaine occurrence`() {
        val vendredi = java.time.LocalDate.of(2026, 12, 18)
        assertEquals(java.time.LocalDate.of(2026, 12, 21), EcheanceDite.LUNDI.date(vendredi))
        assertEquals(java.time.LocalDate.of(2026, 12, 25), EcheanceDite.VENDREDI.date(vendredi))
        assertEquals(java.time.LocalDate.of(2026, 12, 20), EcheanceDite.APRES_DEMAIN.date(vendredi))
        assertEquals(null, EcheanceDite.AUCUNE.date(vendredi))
    }
}
