package app.brasdroit.domain.banque

import java.time.LocalDate

data class QuestionBanque(
    val id: String,
    val secteur: String,
    val categorie: String,
    val question: String,
)

/**
 * Les 2 100 questions de la banque (14 secteurs × 15 catégories × 10), livrées avec l'application et lues
 * sans réseau. La carte du jour en montre trois, prises dans toute la banque, renouvelées chaque jour.
 */
object BanqueQuestions {
    const val PAR_JOUR = 3
    private const val FICHIER = "/banque/questions.tsv"
    private const val COLONNES = 4
    private const val SAUT = 47 // premier avec 150 : les trois questions du jour viennent de catégories différentes
    private const val SAUT_TOUTES = 701 // premier avec 2 100 : trois secteurs différents chaque jour

    val toutes: List<QuestionBanque> by lazy { lire() }

    val secteurs: List<String> by lazy { toutes.map { it.secteur }.distinct() }

    val categories: List<String> by lazy { toutes.map { it.categorie }.distinct() }

    fun duSecteur(secteur: String): List<QuestionBanque> = toutes.filter { it.secteur == secteur }

    /** Trois questions du secteur, les mêmes toute la journée, d'autres le lendemain. */
    fun duJour(
        secteur: String,
        jour: LocalDate,
    ): List<QuestionBanque> {
        val liste = duSecteur(secteur).ifEmpty { return emptyList() }
        val depart = Math.floorMod(jour.toEpochDay() * PAR_JOUR, liste.size.toLong()).toInt()
        return (0 until PAR_JOUR).map { liste[(depart + it * SAUT) % liste.size] }
    }

    /** Trois questions de toute la banque (tous secteurs), les mêmes toute la journée, d'autres le lendemain. */
    fun duJour(
        jour: LocalDate,
        nombre: Int = PAR_JOUR,
    ): List<QuestionBanque> {
        val liste = toutes.ifEmpty { return emptyList() }
        val depart = Math.floorMod(jour.toEpochDay() * nombre, liste.size.toLong()).toInt()
        return (0 until nombre).map { liste[(depart + it * SAUT_TOUTES) % liste.size] }.distinct()
    }

    private fun lire(): List<QuestionBanque> {
        val flux = BanqueQuestions::class.java.getResourceAsStream(FICHIER) ?: return emptyList()
        return flux.bufferedReader(Charsets.UTF_8).useLines { lignes ->
            lignes
                .drop(1)
                .map { it.split('\t') }
                .filter { it.size == COLONNES }
                .map { QuestionBanque(it[0], it[1], it[2], it[3]) }
                .toList()
        }
    }
}
