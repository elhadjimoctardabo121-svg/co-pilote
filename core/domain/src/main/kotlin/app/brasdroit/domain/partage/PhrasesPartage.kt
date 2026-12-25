package app.brasdroit.domain.partage

/** Les phrases du partage, courtes et sans jargon. */
object PhrasesPartage {
    /** Le message WhatsApp qui porte le code : la personne le copie en entier, l'application y trouve le code. */
    fun invitation(code: String): String =
        """
        Bonjour, je vous invite à partager des tâches avec moi dans CO-PILOTE.

        1. Copiez ce message.
        2. Dans CO-PILOTE, onglet Tâches, ouvrez « Ajouter une personne », puis touchez « J'ai reçu un code ».
        3. Touchez « Coller le code ».

        Code : $code

        Il n'expire pas et sert une seule fois, pour vous.
        """.trimIndent()

    /** L'état d'une personne dans « Mes personnes ». */
    fun etat(
        lien: EtatLien,
        partages: List<Partage>,
    ): String {
        val aAccepter = partages.count { it.sens == Sens.RECUE && it.etat == EtatPartage.PROPOSEE }
        val enCours = partages.count { it.sens == Sens.RECUE && it.etat == EtatPartage.ACCEPTEE }
        val confiees = partages.filter { it.sens == Sens.ENVOYEE && (it.etat.ouvert || it.etat == EtatPartage.FAITE) }
        val faites = confiees.count { it.etat == EtatPartage.FAITE }
        val morceaux =
            listOfNotNull(
                "Vous confie ${taches(aAccepter)} : à accepter".takeIf { aAccepter > 0 },
                "${taches(confiees.size)} ${accord(confiees.size, "confiée")}, ${accordNombre(faites, "faite")}"
                    .takeIf { confiees.size > faites },
                "${taches(enCours)} ${accord(enCours, "reçue")} en cours".takeIf { enCours > 0 },
            )
        return when {
            lien == EtatLien.INVITATION -> "Code envoyé, pas encore utilisé"
            lien == EtatLien.ATTENTE -> "Code entré, en attente de sa réponse"
            morceaux.isEmpty() -> "Aucune tâche en cours"
            else -> morceaux.joinToString(" · ")
        }
    }

    /** Une tâche confiée ou reçue, dans la fiche de la personne. */
    fun etat(p: Partage): String =
        when (p.etat) {
            EtatPartage.PROPOSEE -> if (p.sens == Sens.ENVOYEE) "En attente de sa réponse" else "À accepter"
            EtatPartage.ACCEPTEE -> if (p.sens == Sens.ENVOYEE) "Acceptée" else "Dans vos tâches"
            EtatPartage.REFUSEE -> "Refusée"
            EtatPartage.FAITE -> "Faite"
            EtatPartage.ANNULEE -> "Annulée"
        }

    /** Titre et texte de la notification ; [quand] dit l'échéance (« demain à 10:00 »). */
    fun annonce(
        n: Nouvelle,
        quand: (Partage) -> String,
    ): Pair<String, String> =
        when (n) {
            is Nouvelle.Liee -> "${n.nom} est dans vos personnes" to "Vous pouvez maintenant vous confier des tâches."
            is Nouvelle.Partie ->
                "${n.nom} ne partage plus avec vous" to "Les tâches déjà acceptées restent sur votre téléphone."
            is Nouvelle.Proposee ->
                "${n.nom} vous confie une tâche" to
                    "${n.partage.contenu.titre} · ${quand(n.partage)}"
            is Nouvelle.Changee -> changement(n, quand)
        }

    private fun changement(
        n: Nouvelle.Changee,
        quand: (Partage) -> String,
    ): Pair<String, String> {
        val p = n.partage
        val recue = p.sens == Sens.RECUE
        return when (p.etat) {
            EtatPartage.REFUSEE -> "${n.nom} a refusé la tâche" to p.contenu.titre
            EtatPartage.FAITE -> "Tâche faite par ${n.nom}" to p.contenu.titre
            EtatPartage.ANNULEE ->
                if (recue) {
                    "${n.nom} a annulé la tâche" to "${p.contenu.titre} : retirée de votre liste."
                } else {
                    "${n.nom} n'a plus la tâche" to "${p.contenu.titre} : elle reste dans votre liste."
                }
            EtatPartage.ACCEPTEE ->
                if (recue) {
                    "${n.nom} a changé la tâche" to "${p.contenu.titre} · ${quand(p)}"
                } else {
                    "${n.nom} a accepté la tâche" to p.contenu.titre
                }
            EtatPartage.PROPOSEE -> "${n.nom} a changé la tâche à accepter" to "${p.contenu.titre} · ${quand(p)}"
        }
    }

    private fun taches(n: Int): String = if (n > 1) "$n tâches" else "$n tâche"

    private fun accord(
        n: Int,
        mot: String,
    ): String = if (n > 1) mot + "s" else mot

    private fun accordNombre(
        n: Int,
        mot: String,
    ): String = if (n == 0) "aucune $mot" else "$n ${accord(n, mot)}"
}
