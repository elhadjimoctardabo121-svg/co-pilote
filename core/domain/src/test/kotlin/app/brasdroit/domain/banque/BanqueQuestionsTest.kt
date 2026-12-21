package app.brasdroit.domain.banque

import app.brasdroit.domain.langage.Interprete
import app.brasdroit.domain.voix.Commande
import app.brasdroit.domain.voix.Periode
import app.brasdroit.domain.voix.QuestionOuverte
import app.brasdroit.domain.voix.QuestionsOuvertes
import app.brasdroit.domain.voix.Trouvaille
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class BanqueQuestionsTest {
    @Test
    fun `la banque complete est livree`() {
        assertEquals(2100, BanqueQuestions.toutes.size)
        assertEquals(14, BanqueQuestions.secteurs.size)
        BanqueQuestions.secteurs.forEach { s ->
            val q = BanqueQuestions.duSecteur(s)
            assertEquals(150, q.size)
            assertEquals(15, q.map { it.categorie }.distinct().size)
        }
    }

    @Test
    fun `chaque question de chaque secteur recoit une reponse et ne modifie rien`() {
        val lecture = setOf(Commande.MaJournee, Commande.Bilan, Commande.QuoiMaintenant)
        val autres =
            BanqueQuestions.toutes
                .map { it to runBlocking { Interprete.interpreter(it.question, null).commande } }
                .filter { (_, c) -> c !is Commande.Question && c !in lecture }
        assertTrue(autres.joinToString("\n") { "${it.first.id} ${it.second} ${it.first.question}" }, autres.isEmpty())
    }

    @Test
    fun `trois questions par jour, differentes le lendemain`() {
        val s = BanqueQuestions.secteurs.first()
        val lundi = BanqueQuestions.duJour(s, LocalDate.of(2026, 12, 21))
        assertEquals(3, lundi.size)
        assertEquals(3, lundi.map { it.categorie }.distinct().size)
        assertEquals(lundi, BanqueQuestions.duJour(s, LocalDate.of(2026, 12, 21)))
        assertTrue(lundi != BanqueQuestions.duJour(s, LocalDate.of(2026, 12, 22)))
    }

    @Test
    fun `sans choix de metier, trois questions de trois secteurs differents`() {
        val jour = BanqueQuestions.duJour(LocalDate.of(2026, 12, 21))
        assertEquals(3, jour.size)
        assertEquals(3, jour.map { it.secteur }.distinct().size)
        assertTrue(jour != BanqueQuestions.duJour(LocalDate.of(2026, 12, 22)))
    }

    @Test
    fun `une question ouverte cherche ses mots et dit quand rien n'est note`() {
        val q =
            runBlocking {
                Interprete.interpreter("Dans quelle salle ai-je cours à 10 h ?", null).commande
            } as QuestionOuverte
        assertEquals(listOf("salle", "cours"), q.mots)
        val vide = QuestionsOuvertes.repondre(q, emptyList(), ZoneId.of("Africa/Dakar"))
        assertTrue(vide, vide.startsWith("Je n'ai rien noté sur « salle, cours »"))
        val note = Trouvaille("note", "Cours de 3e B en salle 12", LocalDate.of(2026, 12, 21))
        val autre = Trouvaille("tâche", "Acheter des craies", null)
        assertEquals(listOf(note), QuestionsOuvertes.meilleures(q.mots, listOf(autre, note)))
    }

    @Test
    fun `la periode dite est retenue`() {
        val q =
            runBlocking {
                Interprete.interpreter("Quelles fiches pédagogiques sont à préparer cette semaine ?", null).commande
            } as QuestionOuverte
        assertEquals(Periode.SEMAINE, q.periode)
    }
}
