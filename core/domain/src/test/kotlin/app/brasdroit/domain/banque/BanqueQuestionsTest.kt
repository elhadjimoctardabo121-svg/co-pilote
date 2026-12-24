package app.brasdroit.domain.banque

import app.brasdroit.domain.langage.Interprete
import app.brasdroit.domain.langage.ModeleLangage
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
    fun `avec le modele de langage installe, aucune question de la banque ne l'attend`() {
        val appelees = mutableListOf<String>()
        val modele =
            object : ModeleLangage {
                override val disponible = true

                override suspend fun completer(
                    invite: String,
                    grammaire: String,
                ): String? = null.also { appelees += invite }
            }
        val lentes =
            BanqueQuestions.toutes.filter { q ->
                runBlocking { Interprete.interpreter(q.question, modele).commande } is Commande.Libre
            }
        assertTrue(lentes.joinToString("\n") { it.question }, lentes.isEmpty())
        assertTrue(appelees.isEmpty())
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

    private val ouvertes by lazy {
        BanqueQuestions.toutes.mapNotNull { q ->
            (runBlocking { Interprete.interpreter(q.question, null).commande } as? QuestionOuverte)?.let { q to it }
        }
    }

    @Test
    fun `chaque question dit son sujet ou sa periode`() {
        val vides =
            ouvertes.filter { (_, o) -> QuestionsOuvertes.motsSujet(o.mots).isEmpty() && o.periode == null }
        assertTrue(vides.joinToString("\n") { it.first.question }, vides.isEmpty())
    }

    /**
     * Pour chacune des questions traitées par la recherche générale : une note sur son sujet, écrite au singulier
     * ou au pluriel, noyée parmi 40 autres, doit être retrouvée (sauf si une autre note partage plus de mots).
     */
    @Test
    fun `chaque question retrouve ce qui a ete note sur son sujet`() {
        val sujets = ouvertes.map { (_, o) -> QuestionsOuvertes.motsSujet(o.mots).ifEmpty { o.mots } }
        val manquees =
            ouvertes.withIndex().filter { (i, paire) ->
                val (_, o) = paire
                val cible = Trouvaille("note", "À voir : ${autreNombre(sujets[i].first())} avec Fatou Diop", null)
                val autres =
                    (1..40)
                        .map { k -> sujets[(i + k * 37) % sujets.size] }
                        .filter { it.first() != sujets[i].first() }
                        .map { Trouvaille("note", it.joinToString(" "), null) }
                val retenues = QuestionsOuvertes.meilleures(o.mots, autres + cible)
                val mieux =
                    retenues.isNotEmpty() &&
                        QuestionsOuvertes.score(o.mots, retenues.first().texte) >
                        QuestionsOuvertes.score(o.mots, cible.texte)
                cible !in retenues && !mieux
            }
        assertTrue(manquees.joinToString("\n") { it.value.first.question }, manquees.isEmpty())
        assertTrue(ouvertes.size > 2000)
    }

    @Test
    fun `hier, la semaine derniere et le mois prochain sont compris`() {
        fun periode(t: String) = (runBlocking { Interprete.interpreter(t, null).commande } as QuestionOuverte).periode
        assertEquals(Periode.HIER, periode("Quelles notes de chantier ai-je prises hier ?"))
        assertEquals(Periode.SEMAINE_DERNIERE, periode("Quels clients ai-je vus la semaine dernière ?"))
        assertEquals(Periode.MOIS_PROCHAIN, periode("Quelles factures arrivent à échéance le mois prochain ?"))
        val lundi = LocalDate.of(2026, 12, 21)
        assertEquals(LocalDate.of(2026, 12, 14) to lundi, Periode.SEMAINE_DERNIERE.bornes(lundi.plusDays(2)))
    }

    @Test
    fun `singulier et pluriel se rejoignent, sigles compris`() {
        listOf("dons" to "don", "sols" to "sol", "canaux" to "canal", "travaux" to "travail", "reunions" to "reunion")
            .forEach { (a, b) -> assertEquals(a, QuestionsOuvertes.racine(a), QuestionsOuvertes.racine(b)) }
        assertTrue(QuestionsOuvertes.motsCles("quels td ou tp ont lieu").containsAll(listOf("td", "tp")))
    }

    private fun autreNombre(mot: String) =
        when {
            mot.length <= 3 -> mot
            mot == "travaux" -> "travail"
            mot.endsWith("aux") -> mot.dropLast(3) + "al"
            mot.endsWith("ss") || mot.endsWith("ix") -> mot
            mot.endsWith("s") || mot.endsWith("x") -> mot.dropLast(1)
            else -> mot + "s"
        }
}
