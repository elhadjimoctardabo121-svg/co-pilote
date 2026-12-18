package app.brasdroit.domain.voix

import java.text.Normalizer

/** Ce que l'utilisateur demande à voix haute. Analyse par règles : aucune IA, résultat toujours explicable. */
sealed interface Commande {
    data object QuoiMaintenant : Commande

    data object MaJournee : Commande

    data object Bilan : Commande

    data object Repeter : Commande

    data object Silence : Commande

    /** [titre] vide : la tâche en cours. */
    data class Fait(
        val titre: String,
    ) : Commande

    data class Reporter(
        val titre: String,
    ) : Commande

    data class AjouterTache(
        val titre: String,
        val echeance: EcheanceDite,
        val dureeMinutes: Int?,
    ) : Commande

    /** Note vocale rattachée à un jour : [jour] AUCUNE veut dire aujourd'hui. */
    data class Noter(
        val texte: String,
        val jour: EcheanceDite,
    ) : Commande

    data class Inconnue(
        val texte: String,
    ) : Commande
}

enum class EcheanceDite { AUCUNE, AUJOURDHUI, DEMAIN }

object AnalyseurCommande {
    private val QUOI =
        listOf("quoi maintenant", "que dois je faire", "qu est ce que je fais", "prochaine tache", "et maintenant")
    private val JOURNEE = listOf("ma journee", "mon planning", "mon programme", "brief", "resume de la journee")
    private val BILAN = listOf("bilan", "comment s est passee ma journee")
    private val REPETER = listOf("repete", "redis")
    private val SILENCE = listOf("stop", "tais toi", "silence", "arrete")
    private val AJOUT = Regex("""^\s*(?:ajoute|ajouter|note|cree|rappelle moi(?: de| d)?)\s+(?:une tache\s+)?(.+)$""")
    private val NOTE =
        Regex(
            """^\s*(?:prends? (?:une )?note(?: vocale)?(?: que| de)?|note vocale|note que|memo|retiens que)\s+(.+)$""",
        )
    private val POUR = Regex("""^pour\s+|\s+pour$""")
    private val FAIT = Regex("""^\s*(?:j ai (?:fini|termine)|c est fait|termine|fini|fait)\b\s*(.*)$""")
    private val REPORT = Regex("""^\s*(?:reporter|reporte|repousse)\b\s*(.*?)\s*(?:a demain)?$""")
    private val DUREE = Regex("""\bpendant\s+(\d+)\s*(minutes?|min|heures?|h)\b""")
    private val DEMAIN = Regex("""\bdemain\b""")
    private val AUJOURDHUI = Regex("""\baujourd hui\b""")
    private val ARTICLES = Regex("""^(?:le|la|les|l|mon|ma|mes|un|une|de|d|du)\s+""")
    private val ESPACES = Regex("""\s+""")
    private const val MINUTES_PAR_HEURE = 60

    fun analyser(brut: String): Commande {
        val plat = aplatir(brut)
        val texte = plat.replace(ESPACES, " ").trim()
        if (texte.isEmpty() || texte == "note vocale") return Commande.Inconnue(brut)
        return exacte(texte)
            ?: NOTE.find(plat)?.let { note(brut, plat, it.groups[1]!!.range) }
            ?: AJOUT.find(plat)?.let { ajout(brut, plat, it.groups[1]!!.range) }
            ?: FAIT.find(plat)?.let { Commande.Fait(extraire(brut, plat, it.groups[1]!!.range)) }
            ?: REPORT.find(plat)?.let { Commande.Reporter(extraire(brut, plat, it.groups[1]!!.range)) }
            ?: Commande.Inconnue(brut)
    }

    private fun exacte(texte: String): Commande? =
        when {
            SILENCE.any { texte == it } -> Commande.Silence
            REPETER.any { texte.startsWith(it) } -> Commande.Repeter
            QUOI.any { texte.contains(it) } -> Commande.QuoiMaintenant
            BILAN.any { texte.contains(it) } -> Commande.Bilan
            JOURNEE.any { texte.contains(it) } -> Commande.MaJournee
            else -> null
        }

    /** Le titre garde les accents et la casse dits ; seul le repérage se fait sur le texte aplati. */
    private fun ajout(
        brut: String,
        plat: String,
        plage: IntRange,
    ): Commande {
        val masque = brut.toCharArray()

        fun effacer(r: IntRange) = r.forEach { masque[it] = ' ' }
        val duree =
            DUREE.find(plat, plage.first)?.let {
                effacer(it.range)
                val n = it.groupValues[1].toInt()
                if (it.groupValues[2].startsWith("h")) n * MINUTES_PAR_HEURE else n
            }
        val demain = DEMAIN.find(plat, plage.first)?.also { effacer(it.range) }
        val aujourdhui = AUJOURDHUI.find(plat, plage.first)?.also { effacer(it.range) }
        val echeance =
            when {
                demain != null -> EcheanceDite.DEMAIN
                aujourdhui != null -> EcheanceDite.AUJOURDHUI
                else -> EcheanceDite.AUCUNE
            }
        val titre = String(masque).substring(plage).replace(ESPACES, " ").trim()
        return if (titre.isEmpty()) Commande.Inconnue(brut) else Commande.AjouterTache(titre, echeance, duree)
    }

    /** Même repérage de la date que pour une tâche ; « pour demain » ne laisse pas de « pour » dans le texte. */
    private fun note(
        brut: String,
        plat: String,
        plage: IntRange,
    ): Commande {
        val c = ajout(brut, plat, plage) as? Commande.AjouterTache ?: return Commande.Inconnue(brut)
        val texte = c.titre.replace(POUR, "").trim()
        return if (texte.isEmpty()) Commande.Inconnue(brut) else Commande.Noter(texte, c.echeance)
    }

    private fun extraire(
        brut: String,
        plat: String,
        plage: IntRange,
    ): String {
        val platMorceau = plat.substring(plage)
        val debut = platMorceau.length - platMorceau.trimStart().length
        val article = ARTICLES.find(platMorceau.substring(debut))
        val coupe = debut + (article?.value?.length ?: 0)
        return brut.substring(plage).substring(coupe).trim()
    }

    /** Une lettre ou un chiffre de base en minuscule, sinon une espace : la longueur ne change jamais. */
    private fun aplatir(texte: String): String =
        buildString(texte.length) {
            for (c in texte) {
                val base = Normalizer.normalize(c.toString(), Normalizer.Form.NFD).first().lowercaseChar()
                append(if (base in 'a'..'z' || base in '0'..'9') base else ' ')
            }
        }

    /** Minuscules, sans accents ni ponctuation : « Qu'est-ce que… » devient « qu est ce que… ». */
    fun normaliser(texte: String): String = aplatir(texte).replace(ESPACES, " ").trim()
}
