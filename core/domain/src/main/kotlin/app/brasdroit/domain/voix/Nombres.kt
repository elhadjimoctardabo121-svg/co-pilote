package app.brasdroit.domain.voix

import java.text.Normalizer

/**
 * La reconnaissance vocale française écrit les nombres en lettres (« quatorze heures trente », « le douze janvier »).
 * Cet outil les remet en chiffres avant l'analyse. Seul un nombre net est converti : « un » et « une » seuls restent
 * des mots (« un rendez-vous »), une suite mal formée est laissée telle quelle.
 */
internal object Nombres {
    private const val CENT = 100
    private const val MILLE = 1000
    private const val QUATRE_VINGT = 80
    private const val DIX = 10
    private const val VINGT = 20
    private const val SOIXANTE = 60
    private const val SEIZE = 16
    private const val MAX_UNITE = 9

    private val MOT = Regex("""\p{L}+""")
    private val PREMIER =
        Regex(
            """\ble premier(?=\s+(?:janvier|f[eé]vrier|mars|avril|mai|juin|juillet|ao[uû]t|septembre|octobre""" +
                """|novembre|d[eé]cembre)\b)""",
            RegexOption.IGNORE_CASE,
        )
    private val UNITES =
        mapOf(
            "zero" to 0,
            "un" to 1,
            "une" to 1,
            "deux" to 2,
            "trois" to 3,
            "quatre" to 4,
            "cinq" to 5,
            "six" to 6,
            "sept" to 7,
            "huit" to 8,
            "neuf" to 9,
            "dix" to 10,
            "onze" to 11,
            "douze" to 12,
            "treize" to 13,
            "quatorze" to 14,
            "quinze" to 15,
            "seize" to SEIZE,
        )
    private val DIZAINES =
        mapOf(
            "vingt" to VINGT,
            "vingts" to VINGT,
            "trente" to 30,
            "quarante" to 40,
            "cinquante" to 50,
            "soixante" to SOIXANTE,
        )
    private val GRANDS = setOf("cent", "cents", "mille")

    private data class Mot(
        val brut: String,
        val plage: IntRange,
    ) {
        val plat: String =
            Normalizer
                .normalize(brut, Normalizer.Form.NFD)
                .filter { it in 'a'..'z' || it in 'A'..'Z' }
                .lowercase()
        val estNombre: Boolean get() = plat in UNITES || plat in DIZAINES || plat in GRANDS
    }

    fun enChiffres(brut: String): String {
        val texte = PREMIER.replace(brut, "le 1")
        val mots = MOT.findAll(texte).map { Mot(it.value, it.range) }.toList()
        val sortie = StringBuilder()
        var curseur = 0
        var i = 0
        while (i < mots.size) {
            val fin = if (mots[i].estNombre) finDeSuite(texte, mots, i) else i
            val valeur = if (fin >= i && mots[i].estNombre) valeur(mots.subList(i, fin + 1)) else null
            if (valeur != null) {
                sortie.append(texte, curseur, mots[i].plage.first).append(valeur)
                curseur = mots[fin].plage.last + 1
                i = fin + 1
            } else {
                i += 1
            }
        }
        return sortie.append(texte, curseur, texte.length).toString()
    }

    /** Dernier mot de la suite de mots-nombres qui commence en [debut] (séparés par des espaces, tirets ou « et »). */
    private fun finDeSuite(
        texte: String,
        mots: List<Mot>,
        debut: Int,
    ): Int = prolongement(texte, mots, debut)?.let { finDeSuite(texte, mots, it) } ?: debut

    private fun prolongement(
        texte: String,
        mots: List<Mot>,
        fin: Int,
    ): Int? {
        val suivant = mots.getOrNull(fin + 1) ?: return null
        val ecart = texte.substring(mots[fin].plage.last + 1, suivant.plage.first)
        return when {
            ecart.isNotBlank() && ecart != "-" -> null
            suivant.estNombre -> fin + 1
            suivant.plat == "et" && mots.getOrNull(fin + 2)?.estNombre == true -> fin + 2
            else -> null
        }
    }

    private data class Etat(
        val total: Int,
        val reste: Int,
    )

    /** La valeur de la suite, ou `null` si elle n'est pas un nombre français correct (ou un simple « un »). */
    private fun valeur(suite: List<Mot>): Int? {
        val mots = suite.map { it.plat }.filter { it != "et" }
        if (mots.size == 1 && (mots[0] == "un" || mots[0] == "une")) return null
        var etat: Etat? = Etat(0, 0)
        for (mot in mots) etat = etat?.let { pas(it, mot) }
        return etat?.let { it.total + it.reste }
    }

    private fun pas(
        e: Etat,
        mot: String,
    ): Etat? =
        when {
            (mot == "vingt" || mot == "vingts") && e.reste == 4 -> e.copy(reste = QUATRE_VINGT)
            mot == "cent" || mot == "cents" ->
                if (e.reste >= DIX) null else Etat(e.total + maxOf(1, e.reste) * CENT, 0)
            mot == "mille" -> if (e.reste >= CENT) null else Etat(milliers(e), 0)
            else -> (UNITES[mot] ?: DIZAINES[mot])?.let { v -> ajouter(e.reste, v)?.let { e.copy(reste = it) } }
        }

    private fun milliers(e: Etat): Int =
        if (e.reste == 0 && e.total > 0) e.total * MILLE else e.total + maxOf(1, e.reste) * MILLE

    /** Ajoute [v] à [reste] (0 à 99) si l'enchaînement est du français correct : « dix-sept », « soixante-douze »… */
    private fun ajouter(
        reste: Int,
        v: Int,
    ): Int? =
        when {
            reste == 0 -> v
            reste == DIX && v in 1..MAX_UNITE -> reste + v
            (reste == SOIXANTE || reste == QUATRE_VINGT) && v in DIX..SEIZE -> reste + v
            reste >= VINGT && reste % DIX == 0 && reste != DIX && v in 1..MAX_UNITE -> reste + v
            else -> null
        }
}
