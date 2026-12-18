package app.brasdroit.domain.voix

/** Réponse à une demande de confirmation. */
enum class Reponse { OUI, NON, AUTRE }

/**
 * La reconnaissance vocale se trompe souvent (20 à 27 % d'erreurs mesurées pour le modèle choisi) :
 * toute commande dite à voix haute qui modifie des données est répétée à l'utilisateur avant d'agir.
 */
object Confirmation {
    private val OUI = setOf("oui", "ouais", "ok", "d accord", "confirme", "vas y", "c est ca", "exact")
    private val NON = setOf("non", "annule", "laisse tomber", "stop", "pas du tout", "c est faux")

    /** Vrai si la commande change des données (ajout, tâche faite, report). Les lectures n'en ont pas besoin. */
    fun necessaire(commande: Commande): Boolean =
        when (commande) {
            is Commande.Fait, is Commande.Reporter, is Commande.AjouterTache -> true
            else -> false
        }

    /** La phrase posée à l'utilisateur ; vide si aucune confirmation n'est requise. */
    fun question(commande: Commande): String =
        when (commande) {
            is Commande.AjouterTache -> {
                val quand =
                    when (commande.echeance) {
                        EcheanceDite.AUCUNE -> ""
                        EcheanceDite.AUJOURDHUI -> ", pour aujourd'hui"
                        EcheanceDite.DEMAIN -> ", pour demain"
                    }
                val duree = commande.dureeMinutes?.let { ", $it minutes" }.orEmpty()
                "J'ajoute « ${commande.titre} »$quand$duree. Confirmez-vous ?"
            }
            is Commande.Fait -> "Je marque comme faite « ${commande.titre} ». Confirmez-vous ?"
            is Commande.Reporter -> "Je reporte à demain « ${commande.titre} ». Confirmez-vous ?"
            else -> ""
        }

    /** Lit un « oui » ou un « non » dit (ou tapé). Tout autre texte est AUTRE : on ne devine pas. */
    fun lire(texte: String): Reponse {
        val mots = AnalyseurCommande.normaliser(texte)
        return when {
            mots.isBlank() -> Reponse.AUTRE
            NON.any { contient(mots, it) } -> Reponse.NON
            OUI.any { contient(mots, it) } -> Reponse.OUI
            else -> Reponse.AUTRE
        }
    }

    private fun contient(
        texte: String,
        expression: String,
    ): Boolean = " $texte ".contains(" $expression ")
}
