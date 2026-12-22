package app.brasdroit.domain.abonnement

/**
 * Les formules d'abonnement : 790 FCFA le mois, 2 370 les 3 mois, 7 900 les 12 mois.
 * [octet] est écrit dans le code d'activation : ne jamais le réutiliser pour une autre formule.
 */
enum class Formule(
    val octet: Int,
    val jours: Long,
    val prixFcfa: Int,
    val libelle: String,
) {
    MOIS(1, 30, 790, "1 mois"),
    TRIMESTRE(2, 90, 2370, "3 mois"),
    AN(3, 365, 7900, "12 mois"),
    ;

    /** « 1 500 FCFA » : les milliers séparés par une espace, comme on l'écrit au Sénégal. */
    val prix: String get() = "%,d FCFA".format(java.util.Locale.ROOT, prixFcfa).replace(',', ' ')

    companion object {
        fun deOctet(o: Int): Formule? = entries.firstOrNull { it.octet == o }

        /** Formule citée dans un message (« 12 mois », « 3 mois », « 1 mois »), ou `null`. */
        fun citee(texte: String): Formule? {
            val t = texte.lowercase()
            return entries
                .sortedByDescending { it.jours }
                .firstOrNull { Regex("""(?<!\d)${it.libelle.substringBefore(' ')}\s*mois""").containsMatchIn(t) }
        }
    }
}
