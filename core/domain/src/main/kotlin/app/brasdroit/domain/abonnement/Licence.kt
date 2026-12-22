package app.brasdroit.domain.abonnement

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Ce que le téléphone garde de l'abonnement. Les dates de fin désignent le premier jour non couvert. */
data class DonneesLicence(
    val premierJour: LocalDate,
    val finAbonnement: LocalDate? = null,
    val derniereDateVue: LocalDate = premierJour,
    val codesUtilises: Set<Long> = emptySet(),
)

/** Où en est l'utilisateur. [actif] : les fonctions réservées sont ouvertes. */
sealed interface EtatLicence {
    val actif: Boolean

    data class Essai(
        val fin: LocalDate,
        val joursRestants: Long,
    ) : EtatLicence {
        override val actif = true
    }

    data class Abonne(
        val fin: LocalDate,
        val joursRestants: Long,
    ) : EtatLicence {
        override val actif = true
    }

    /** Couverture finie depuis peu : encore ouvert [joursRestants] jours, avec un avertissement. */
    data class Grace(
        val fin: LocalDate,
        val joursRestants: Long,
    ) : EtatLicence {
        override val actif = true
    }

    data class Termine(
        val depuis: LocalDate,
    ) : EtatLicence {
        override val actif = false
    }
}

/** Résultat d'une activation. */
sealed interface Activation {
    data class Faite(
        val donnees: DonneesLicence,
        val fin: LocalDate,
    ) : Activation

    data class Refusee(
        val raison: String,
    ) : Activation
}

/**
 * Règles de l'abonnement, sans réseau : essai de [JOURS_ESSAI] jours, puis codes ajoutés bout à bout. Reculer
 * l'horloge du téléphone ne prolonge rien : on compte à partir de la date la plus récente déjà vue.
 */
object Licence {
    const val JOURS_ESSAI = 30L
    const val JOURS_GRACE = 3L

    /** Jours restants à partir desquels l'application propose de renouveler. */
    const val PREVENIR = 3L

    fun jourEffectif(
        d: DonneesLicence,
        aujourdhui: LocalDate,
    ): LocalDate = maxOf(aujourdhui, d.derniereDateVue)

    fun finEssai(d: DonneesLicence): LocalDate = d.premierJour.plusDays(JOURS_ESSAI)

    fun finCouverture(d: DonneesLicence): LocalDate = maxOf(finEssai(d), d.finAbonnement ?: finEssai(d))

    fun vu(
        d: DonneesLicence,
        aujourdhui: LocalDate,
    ): DonneesLicence = d.copy(derniereDateVue = jourEffectif(d, aujourdhui))

    fun etat(
        d: DonneesLicence,
        aujourdhui: LocalDate,
    ): EtatLicence {
        val j = jourEffectif(d, aujourdhui)
        val fin = finCouverture(d)
        val abonnement = d.finAbonnement
        return when {
            abonnement != null && j < abonnement -> EtatLicence.Abonne(abonnement, jours(j, abonnement))
            j < finEssai(d) -> EtatLicence.Essai(finEssai(d), jours(j, finEssai(d)))
            j < fin.plusDays(JOURS_GRACE) -> EtatLicence.Grace(fin, jours(j, fin.plusDays(JOURS_GRACE)))
            else -> EtatLicence.Termine(fin)
        }
    }

    /** Vrai s'il est temps de proposer « Renouveler » (fin proche, ou délai de grâce). */
    fun aRenouveler(e: EtatLicence): Boolean =
        when (e) {
            is EtatLicence.Essai -> e.joursRestants <= PREVENIR
            is EtatLicence.Abonne -> e.joursRestants <= PREVENIR
            is EtatLicence.Grace, is EtatLicence.Termine -> true
        }

    /** Ajoute la durée du code après la couverture en cours (essai compris) ; un code ne sert qu'une fois. */
    fun activer(
        d: DonneesLicence,
        identifiant: String,
        c: Contenu,
        aujourdhui: LocalDate,
    ): Activation {
        if (!Identifiant.memes(identifiant, c.identifiant)) {
            return Activation.Refusee(
                "Ce code a été fait pour un autre téléphone (identifiant ${c.identifiant}). " +
                    "Votre identifiant est $identifiant.",
            )
        }
        if (c.numero in d.codesUtilises) return Activation.Refusee("Ce code a déjà été utilisé sur ce téléphone.")
        val depart = maxOf(jourEffectif(d, aujourdhui), finCouverture(d))
        val fin = depart.plusDays(c.formule.jours)
        val nouvelles = vu(d, aujourdhui).copy(finAbonnement = fin, codesUtilises = d.codesUtilises + c.numero)
        return Activation.Faite(nouvelles, fin)
    }

    private fun jours(
        de: LocalDate,
        a: LocalDate,
    ) = ChronoUnit.DAYS.between(de, a)
}
