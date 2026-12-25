package app.brasdroit.domain.partage

import java.time.Duration
import java.time.Instant

/** Résultat d'un code entré. */
sealed interface Entree {
    data object Faite : Entree

    data class Refusee(
        val raison: String,
    ) : Entree
}

/**
 * Se lier à une personne, puis l'oublier. Moussa crée un code et l'envoie ; Awa l'entre. Le téléphone d'Awa se
 * présente, celui de Moussa répond, et le code ne sert plus à rien.
 */
class Liaisons(
    private val atelier: Atelier,
) {
    private val registre = atelier.registre

    /** Crée un code pour [nom] ; `null` s'il y a déjà trop de personnes. */
    suspend fun inviter(
        nom: String,
        maintenant: Instant,
    ): String? =
        atelier.exclusif {
            if (registre.liens().size >= PERSONNES_MAX) return@exclusif null
            val secret = CodeInvitation.nouveau()
            registre.garder(Lien(0, Messages.nom(nom), EtatLien.INVITATION, cles(secret), maintenant))
            CodeInvitation.ecrire(secret)
        }

    /** Le code d'une invitation pas encore utilisée, pour le renvoyer. */
    suspend fun code(lienId: Long): String? =
        atelier.lien(lienId)?.takeIf { it.etat == EtatLien.INVITATION }?.let { CodeInvitation.ecrire(it.secrets.code) }

    /** Entre le code reçu : ce téléphone se présente à l'autre, chiffré avec le code. */
    suspend fun entrer(
        texte: String,
        maintenant: Instant,
    ): Entree {
        val code = CodeInvitation.lire(texte) ?: return Entree.Refusee(raison(texte))
        return atelier.exclusif {
            val liens = registre.liens()
            val meme = liens.firstOrNull { it.secrets.code == code || it.secrets.code == servi(code) }
            when {
                meme?.etat == EtatLien.ACTIF ->
                    Entree.Refusee("Ce code a déjà servi : ${meme.nom} est dans vos personnes.")
                meme?.etat == EtatLien.INVITATION ->
                    Entree.Refusee("C'est votre propre code : envoyez-le à la personne, c'est à elle de l'entrer.")
                meme != null -> Entree.Refusee("Ce code est déjà entré : la réponse de l'autre téléphone est attendue.")
                liens.size >= PERSONNES_MAX -> Entree.Refusee("Vous avez déjà $PERSONNES_MAX personnes.")
                else -> {
                    val s = cles(code)
                    registre.garder(Lien(0, SANS_NOM, EtatLien.ATTENTE, s, maintenant))
                    presenter(s, Chiffre.boite(CodeInvitation.cleBoite(code)), maintenant)
                    Entree.Faite
                }
            }
        }
    }

    suspend fun renommer(
        lienId: Long,
        nom: String,
    ) = atelier.exclusif {
        val propre = Messages.nom(nom)
        val lien = atelier.lien(lienId)
        if (lien != null && propre.isNotEmpty()) registre.garder(lien.copy(nom = propre))
    }

    /** Retire la personne : elle est prévenue, sa boîte n'est plus relevée. Les tâches acceptées restent. */
    suspend fun retirer(
        lienId: Long,
        maintenant: Instant,
    ) = atelier.exclusif {
        atelier.ecrire(lienId, Message.Retirer, maintenant)
        registre.oublier(lienId)
    }

    /**
     * Un code n'expire jamais, mais le serveur efface une enveloppe après 30 jours : le téléphone qui a entré un code
     * se présente donc de nouveau tant que l'autre n'a pas répondu.
     */
    suspend fun relancer(maintenant: Instant) =
        atelier.exclusif {
            registre
                .liens()
                .filter { it.etat == EtatLien.ATTENTE && Duration.between(it.creeLe, maintenant) > RELANCE }
                .forEach {
                    presenter(it.secrets, Chiffre.boite(CodeInvitation.cleBoite(it.secrets.code)), maintenant)
                    registre.garder(it.copy(creeLe = maintenant))
                }
        }

    /** L'autre téléphone se présente. À appeler dans [Atelier.exclusif]. `null` : message à ignorer. */
    internal suspend fun presentation(
        lien: Lien,
        contenu: String,
        maintenant: Instant,
    ): Nouvelle? {
        val code = lien.secrets.code
        val boite = Chiffre.boite(cleARelever(lien))
        val lu = Chiffre.ouvrir(CodeInvitation.cleMessages(code), boite, contenu)?.let(Messages::lire)
        val p = (lu?.message as? Message.Presentation)?.takeIf { BOITE.matches(it.boite) } ?: return null
        val cle = Chiffre.cleLien(lien.secrets.clePrivee, lien.secrets.clePublique, p.clePublique, code) ?: return null
        val invitation = lien.etat == EtatLien.INVITATION
        // Celui qui invite a choisi un nom ; celui qui entre le code découvre celui de l'autre.
        val nom = lien.nom.takeIf { invitation && it.isNotEmpty() } ?: p.nom.ifEmpty { SANS_NOM }
        if (invitation) presenter(lien.secrets, p.boite, maintenant)
        val secrets = lien.secrets.copy(code = servi(code), cleLien = cle, saBoite = p.boite)
        registre.garder(lien.copy(nom = nom, etat = EtatLien.ACTIF, secrets = secrets))
        return Nouvelle.Liee(nom)
    }

    private suspend fun presenter(
        s: Secrets,
        boite: String,
        maintenant: Instant,
    ) {
        val moi = Message.Presentation(Messages.nom(registre.monNom), Chiffre.boite(s.cleBoite), s.clePublique)
        val clair = Messages.ecrire(MessageNumerote(0, moi))
        registre.poster(
            Courrier(0, boite, Chiffre.fermer(CodeInvitation.cleMessages(s.code), boite, clair), maintenant),
        )
    }

    private fun cles(code: String): Secrets {
        val (privee, publique) = Chiffre.paire()
        return Secrets(Chiffre.aleatoire(), privee, publique, code)
    }

    private fun raison(texte: String): String =
        if ("CP1." in texte) {
            "C'est un code d'abonnement : il s'entre dans Réglages, Abonnement."
        } else {
            "Aucun code reconnu. Copiez le message reçu en entier, puis réessayez."
        }

    companion object {
        const val PERSONNES_MAX = 50
        const val SANS_NOM = "Nouvelle personne"

        /** Avant les 30 jours du serveur, avec de la marge pour un téléphone éteint quelques jours. */
        private val RELANCE: Duration = Duration.ofDays(20)
        private val BOITE = Regex("[0-9a-f]{64}")

        /** Un code qui a servi n'est plus gardé : seulement son empreinte, pour le reconnaître. */
        private fun servi(code: String): String = "#" + Chiffre.boite(code)

        /** Quelle boîte relever pour ce lien : celle du code tant qu'il n'a pas servi, la mienne ensuite. */
        fun cleARelever(lien: Lien): String =
            if (lien.etat == EtatLien.INVITATION) CodeInvitation.cleBoite(lien.secrets.code) else lien.secrets.cleBoite
    }
}
