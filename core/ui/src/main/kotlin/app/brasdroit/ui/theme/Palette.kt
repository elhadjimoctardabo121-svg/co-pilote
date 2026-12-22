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

    /** Modèle A (21/12/2026) : lignes, contours, texte secondaire et l'orangé réservé à l'urgence. */
    const val BLEU_NUIT_3: Long = 0xFF22344D
    const val CONTOUR: Long = 0xFF3A4E6B
    const val TEXTE_DOUX: Long = 0xFFC9D2DE
    const val ORANGE_URGENT: Long = 0xFFF2B66D

    /** Thème clair du modèle A : étiquettes marron, texte secondaire, contours, orangé foncé pour l'urgence. */
    const val MARRON: Long = 0xFF5A4A2E
    const val TEXTE_DOUX_CLAIR: Long = 0xFF4A5566
    const val CONTOUR_CLAIR: Long = 0xFFB9A47D
    const val ORANGE_URGENT_CLAIR: Long = 0xFF9A4F00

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
            Triple("sombre : carte beige / texte", BEIGE_CLAIR, BLEU_NUIT),
            Triple("sombre : carte / texte doux", BLEU_NUIT_2, TEXTE_DOUX),
            Triple("sombre : carte / urgent", BLEU_NUIT_2, ORANGE_URGENT),
            Triple("sombre : urgent / texte", ORANGE_URGENT, BLEU_NUIT),
            Triple("clair : carte / étiquette", BLANC, MARRON),
            Triple("clair : fond / étiquette", BEIGE_CLAIR, MARRON),
            Triple("clair : carte / texte doux", BLANC, TEXTE_DOUX_CLAIR),
            Triple("clair : carte / urgent", BLANC, ORANGE_URGENT_CLAIR),
            Triple("clair : fond / urgent", BEIGE_CLAIR, ORANGE_URGENT_CLAIR),
            Triple("clair : urgent / texte", ORANGE_URGENT_CLAIR, BLANC),
            Triple("critique proposé / blanc", CRITIQUE_PROPOSE, BLANC),
        )
}
