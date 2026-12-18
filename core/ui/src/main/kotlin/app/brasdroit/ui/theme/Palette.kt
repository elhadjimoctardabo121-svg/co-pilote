package app.brasdroit.ui.theme

/**
 * Palette imposée : bleu nuit, blanc et beige (aucun vert).
 * Valeurs ARGB brutes pour pouvoir tester les contrastes sans dépendre de Compose.
 */
object Palette {
    const val BLEU_NUIT: Long = 0xFF0E1A2B
    const val BLEU_NUIT_2: Long = 0xFF16263B
    const val BLANC: Long = 0xFFFFFFFF
    const val BEIGE_CLAIR: Long = 0xFFF3EBDD
    const val BEIGE_SOUTENU: Long = 0xFFE6D8BF

    /** Proposition de rouge brique pour le seul niveau « critique » : en attente de validation. */
    const val CRITIQUE_PROPOSE: Long = 0xFFA63D2F

    /** Paires (fond, texte) réellement utilisées par les thèmes. Vérifiées par test (≥ 4,5:1). */
    val pairesFondTexte: List<Triple<String, Long, Long>> =
        listOf(
            Triple("clair : fond / texte", BEIGE_CLAIR, BLEU_NUIT),
            Triple("clair : carte / texte", BLANC, BLEU_NUIT),
            Triple("clair : bouton / texte", BLEU_NUIT, BLANC),
            Triple("clair : accent / texte", BEIGE_SOUTENU, BLEU_NUIT),
            Triple("sombre : fond / texte", BLEU_NUIT, BLANC),
            Triple("sombre : carte / texte", BLEU_NUIT_2, BLANC),
            Triple("sombre : bouton / texte", BEIGE_SOUTENU, BLEU_NUIT),
            Triple("critique proposé / blanc", CRITIQUE_PROPOSE, BLANC),
        )
}
