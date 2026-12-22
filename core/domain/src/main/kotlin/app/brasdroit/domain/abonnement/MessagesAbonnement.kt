package app.brasdroit.domain.abonnement

/** Messages échangés par WhatsApp entre le client et le vendeur. Le client les envoie toujours lui-même. */
object MessagesAbonnement {
    /** Demande du client, écrite par CO-PILOTE : formule, identifiant, et la référence du paiement si donnée. */
    fun demande(
        f: Formule,
        identifiant: String,
        reference: String,
    ): String =
        buildString {
            appendLine("Bonjour, je souhaite activer CO-PILOTE.")
            appendLine("Formule : ${f.libelle} (${f.prix})")
            append("Identifiant : $identifiant")
            if (reference.isNotBlank()) append("\nRéférence du paiement : ${reference.trim()}")
        }

    /** Réponse du vendeur, écrite par le générateur. */
    fun reponse(
        f: Formule,
        code: String,
    ): String =
        listOf(
            "Merci ! Votre code CO-PILOTE (${f.libelle}) :",
            code,
            "Copiez ce message, puis dans CO-PILOTE : Réglages → Abonnement → Coller le code.",
        ).joinToString("\n\n")

    /** Ce que le générateur retrouve dans la demande collée : identifiant, formule et référence (chacun facultatif). */
    fun lire(texte: String): DemandeLue =
        DemandeLue(
            Identifiant.trouver(texte),
            Formule.citee(texte),
            Regex("""(?i)r[ée]f[ée]rence[^:\n]*:\s*(.+)""")
                .find(texte)
                ?.groupValues
                ?.get(1)
                ?.trim(),
        )
}

data class DemandeLue(
    val identifiant: String?,
    val formule: Formule?,
    val reference: String?,
)
