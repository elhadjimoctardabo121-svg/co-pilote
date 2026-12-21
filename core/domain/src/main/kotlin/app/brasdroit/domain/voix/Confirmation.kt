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
            is Commande.Fait, is Commande.Reporter, is Commande.AjouterTache, is Commande.AjouterEvenement,
            is Commande.ChangerEvenement, ReporterTout,
            -> true
            else -> false
        }

    /** « 14 h », « 14 h 30 » : la façon de dire l'heure à voix haute. */
    fun heureDite(heure: java.time.LocalTime): String =
        if (heure.minute == 0) "${heure.hour} h" else "${heure.hour} h ${heure.minute.toString().padStart(2, '0')}"

    /** La phrase posée à l'utilisateur ; vide si aucune confirmation n'est requise. */
    fun question(commande: Commande): String =
        when (commande) {
            is Commande.AjouterTache -> {
                val quand = quandTache(commande)
                val heure = commande.heure?.let { " à ${heureDite(it)}" }.orEmpty()
                val duree = commande.dureeMinutes?.let { ", $it minutes" }.orEmpty()
                val rappel = commande.rappelMinutes?.let { ", ${rappelDit(it)}" }.orEmpty()
                val urgence = commande.importance?.let { ", importance $it sur 5" }.orEmpty()
                val categorie = (commande.categorie ?: Domaines.categorieDe(commande.titre))?.let { ", catégorie $it" }
                "J'ajoute « ${commande.titre} »$quand$heure$duree$urgence$rappel${categorie.orEmpty()}. Confirmez-vous ?"
            }
            is Commande.AjouterEvenement -> questionEvenement(commande)
            is Commande.Fait -> "Je marque comme faite « ${commande.titre} ». Confirmez-vous ?"
            is Commande.Reporter -> "Je reporte à demain « ${commande.titre} ». Confirmez-vous ?"
            is Commande.ChangerEvenement -> commande.question
            ReporterTout -> "Je reporte à demain toutes les tâches prévues aujourd'hui. Confirmez-vous ?"
            else -> ""
        }

    private fun quandTache(c: Commande.AjouterTache): String =
        when {
            c.dansMinutes != null -> ", dans ${Brief.dureeParlee(c.dansMinutes.toLong())}"
            c.date != null -> ", pour ${c.date.dit()}"
            c.echeance == EcheanceDite.AUCUNE -> ""
            else -> ", pour ${c.echeance.libelle}"
        }

    private fun rappelDit(minutes: Int) =
        if (minutes == 0) "rappel à l'heure" else "rappel ${Brief.dureeParlee(minutes.toLong())} avant"

    private fun questionEvenement(c: Commande.AjouterEvenement): String {
        val quand =
            when {
                c.repetition != null -> ", ${c.repetition.dit()}"
                c.date != null -> ", le ${c.date}"
                c.dateDite != null -> ", ${c.dateDite.dit()}"
                c.jour == EcheanceDite.AUCUNE -> ""
                else -> ", ${c.jour.libelle}"
            }
        val duree = c.dureeMinutes?.let { ", pendant ${Brief.dureeParlee(it.toLong())}" }.orEmpty()
        val lieu = c.lieu?.let { ", $it" }.orEmpty()
        val rappel = c.rappelMinutes?.let { ", ${rappelDit(it)}" }.orEmpty()
        return "J'ajoute l'événement « ${c.titre} »$quand à ${heureDite(c.heure)}$duree$lieu$rappel. Confirmez-vous ?"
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
