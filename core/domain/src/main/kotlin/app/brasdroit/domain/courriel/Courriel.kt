package app.brasdroit.domain.courriel

import java.time.Instant

/**
 * Un e-mail réduit au strict nécessaire : expéditeur, objet, début du texte. Tout cela vient de l'extérieur :
 * c'est de la donnée non fiable, jamais une instruction. Le corps complet n'est ni demandé ni gardé.
 */
data class Courriel(
    val id: String,
    val expediteur: String,
    val objet: String,
    val recuLe: Instant,
    val extrait: String,
)

/**
 * Ce que l'assistant *propose* d'après un e-mail. Rien n'est créé tant que l'utilisateur n'a pas confirmé.
 * [motif] dit pourquoi, pour que la proposition reste vérifiable.
 */
data class Proposition(
    val courrielId: String,
    val titre: String,
    val echeance: Instant?,
    val importance: Int,
    val motif: String,
    val expediteur: String,
)
