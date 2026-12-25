package app.brasdroit.domain.partage

import java.time.Duration
import java.time.Instant

/**
 * Confier une tâche, répondre, et garder les deux téléphones d'accord. Les changements faits n'importe où dans
 * l'application (écran, voix, bouton d'un rappel) sont trouvés en comparant la tâche à ce qui a été envoyé :
 * voir [rapprocher]. Ainsi, aucun chemin ne peut être oublié.
 */
class Echanges(
    private val atelier: Atelier,
    private val carnet: Carnet,
) {
    private val registre = atelier.registre

    /** Confie la tâche ; renvoie `null` si c'est fait, sinon la raison du refus. */
    suspend fun confier(
        tacheId: Long,
        lienId: Long,
        maintenant: Instant,
    ): String? =
        atelier.exclusif {
            val tache = carnet.lire(tacheId)
            val dejaConfiee = registre.partages().any { it.envoyee(tacheId) && it.etat.ouvert }
            when {
                tache == null || tache.faite -> "Cette tâche n'est plus à faire."
                atelier.lien(lienId)?.etat != EtatLien.ACTIF -> "Cette personne n'est pas encore liée."
                dejaConfiee -> "Cette tâche est déjà confiée."
                tache.contenu.titre.length > Messages.TITRE_MAX ->
                    "Cette tâche est trop longue pour être confiée (${Messages.TITRE_MAX} caractères au plus)."
                else -> {
                    val ref = Chiffre.aleatoire(REF)
                    val p =
                        Partage(
                            0,
                            lienId,
                            ref,
                            Sens.ENVOYEE,
                            EtatPartage.PROPOSEE,
                            tache.contenu,
                            tacheId,
                            maintenant,
                        )
                    registre.garder(p)
                    atelier.ecrire(lienId, Message.Confier(ref, tache.contenu), maintenant)
                    null
                }
            }
        }

    /** Accepter ajoute la tâche à ce téléphone, avec ses rappels ; refuser n'ajoute rien. L'autre est prévenu. */
    suspend fun repondre(
        partageId: Long,
        accepte: Boolean,
        maintenant: Instant,
    ) = atelier.exclusif {
        val p = registre.partages().firstOrNull { it.id == partageId }
        if (p != null && p.sens == Sens.RECUE && p.etat == EtatPartage.PROPOSEE) {
            val tache = if (accepte) carnet.ajouter(p.contenu, maintenant) else null
            passer(p.copy(tacheId = tache), if (accepte) EtatPartage.ACCEPTEE else EtatPartage.REFUSEE, maintenant)
        }
    }

    /** Celui qui a confié reprend sa tâche : elle disparaît chez l'autre et reste ici. */
    suspend fun reprendre(
        partageId: Long,
        maintenant: Instant,
    ) = atelier.exclusif {
        val p = registre.partages().firstOrNull { it.id == partageId }
        if (p != null && p.sens == Sens.ENVOYEE && p.etat.ouvert) passer(p, EtatPartage.ANNULEE, maintenant)
    }

    /**
     * Compare chaque tâche confiée à son état actuel et prévient l'autre téléphone de ce qui a changé. Un « Fait »
     * de moins de [MURISSEMENT] attend : le bouton « Annuler » de l'écran peut encore le défaire.
     */
    suspend fun rapprocher(maintenant: Instant) =
        atelier.exclusif {
            registre.partages().filter { it.etat.ouvert && it.tacheId != null }.forEach { p ->
                val t = p.tacheId?.let { carnet.lire(it) }
                when {
                    t == null -> passer(p, EtatPartage.ANNULEE, maintenant)
                    t.faite -> if (mure(t, maintenant)) passer(p, EtatPartage.FAITE, maintenant)
                    p.sens == Sens.ENVOYEE && differe(p.contenu, t.contenu) -> {
                        val tronque = t.contenu.copy(titre = t.contenu.titre.take(Messages.TITRE_MAX))
                        registre.garder(p.copy(contenu = t.contenu, majLe = maintenant))
                        atelier.ecrire(p.lienId, Message.Modifier(p.ref, tronque), maintenant)
                    }
                }
            }
        }

    /** Un message d'une personne liée. À appeler dans [Atelier.exclusif]. `null` : rien à annoncer. */
    internal suspend fun recevoir(
        lien: Lien,
        message: Message,
        maintenant: Instant,
    ): Nouvelle? {
        val siens = registre.partages().filter { it.lienId == lien.id }
        return when (message) {
            is Message.Confier -> proposition(lien, message, siens, maintenant)
            is Message.Modifier ->
                siens
                    .firstOrNull { it.ref == message.ref && it.sens == Sens.RECUE && it.etat.ouvert }
                    ?.let { modification(lien, it, message.contenu, maintenant) }
            is Message.Etat ->
                siens
                    .firstOrNull { it.ref == message.ref && permis(it, message.etat) }
                    ?.let { etat(lien, it, message.etat, maintenant) }
            Message.Retirer -> {
                registre.oublier(lien.id)
                Nouvelle.Partie(lien.nom)
            }
            is Message.Presentation -> null
        }
    }

    private suspend fun proposition(
        lien: Lien,
        m: Message.Confier,
        siens: List<Partage>,
        maintenant: Instant,
    ): Nouvelle? {
        val enAttente = siens.count { it.sens == Sens.RECUE && it.etat == EtatPartage.PROPOSEE }
        if (siens.any { it.ref == m.ref } || enAttente >= PROPOSITIONS_MAX) return null
        val p = Partage(0, lien.id, m.ref, Sens.RECUE, EtatPartage.PROPOSEE, m.contenu, null, maintenant)
        return Nouvelle.Proposee(lien.nom, p.copy(id = registre.garder(p)))
    }

    /** Titre et moment suivent celui qui a confié ; durée, priorité et rappels restent ceux du destinataire. */
    private suspend fun modification(
        lien: Lien,
        p: Partage,
        recu: Contenu,
        maintenant: Instant,
    ): Nouvelle {
        p.tacheId?.let { id ->
            carnet.lire(id)?.let { t ->
                val memeSorte = (t.contenu.rappelMinutes == null) == (recu.rappelMinutes == null)
                val rappel = if (memeSorte) t.contenu.rappelMinutes else recu.rappelMinutes
                carnet.changer(
                    id,
                    t.contenu.copy(titre = recu.titre, echeance = recu.echeance, rappelMinutes = rappel),
                )
            }
        }
        val nouveau = p.copy(contenu = recu, majLe = maintenant)
        registre.garder(nouveau)
        return Nouvelle.Changee(lien.nom, nouveau)
    }

    private suspend fun etat(
        lien: Lien,
        p: Partage,
        etat: EtatPartage,
        maintenant: Instant,
    ): Nouvelle {
        when (etat) {
            EtatPartage.FAITE -> p.tacheId?.let { carnet.terminer(it, maintenant) }
            EtatPartage.ANNULEE -> if (p.sens == Sens.RECUE) p.tacheId?.let { carnet.supprimer(it) }
            else -> Unit
        }
        val nouveau = p.copy(etat = etat, majLe = maintenant)
        registre.garder(nouveau)
        return Nouvelle.Changee(lien.nom, nouveau)
    }

    private suspend fun passer(
        p: Partage,
        etat: EtatPartage,
        maintenant: Instant,
    ) {
        registre.garder(p.copy(etat = etat, majLe = maintenant))
        atelier.ecrire(p.lienId, Message.Etat(p.ref, etat), maintenant)
    }

    companion object {
        val MURISSEMENT: Duration = Duration.ofSeconds(11)
        const val PROPOSITIONS_MAX = 50
        private const val REF = 16
    }
}

internal fun Partage.envoyee(tache: Long): Boolean = sens == Sens.ENVOYEE && tacheId == tache

/** Qui a le droit de dire quoi : le destinataire accepte ou refuse, les deux peuvent finir ou annuler. */
private fun permis(
    p: Partage,
    etat: EtatPartage,
): Boolean =
    when (etat) {
        EtatPartage.ACCEPTEE, EtatPartage.REFUSEE -> p.sens == Sens.ENVOYEE && p.etat == EtatPartage.PROPOSEE
        EtatPartage.FAITE, EtatPartage.ANNULEE -> p.etat.ouvert
        EtatPartage.PROPOSEE -> false
    }

private fun mure(
    t: TacheLocale,
    maintenant: Instant,
): Boolean = t.termineeLe == null || Duration.between(t.termineeLe, maintenant) >= Echanges.MURISSEMENT

private fun differe(
    a: Contenu,
    b: Contenu,
): Boolean = a.titre != b.titre || a.echeance != b.echeance || (a.rappelMinutes == null) != (b.rappelMinutes == null)
