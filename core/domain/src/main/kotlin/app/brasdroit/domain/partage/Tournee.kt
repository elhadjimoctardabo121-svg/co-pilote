package app.brasdroit.domain.partage

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Duration
import java.time.Instant

/** Ce qu'a donné un passage du facteur. */
data class Bilan(
    val nouvelles: List<Nouvelle>,
    val serveurJoint: Boolean,
)

/**
 * Un passage du facteur : on prépare ce qui a changé, on dépose, on relève, on répond. Sans réseau, le courrier
 * reste au téléphone et part au passage suivant. Un seul passage à la fois.
 */
class Tournee(
    private val atelier: Atelier,
    private val liaisons: Liaisons,
    private val echanges: Echanges,
    private val facteur: Facteur,
) {
    private val passage = Mutex()
    private val registre = atelier.registre

    suspend fun faire(maintenant: Instant): Bilan =
        passage.withLock {
            val nouvelles = mutableListOf<Nouvelle>()
            echanges.rapprocher(maintenant)
            liaisons.relancer(maintenant)
            expedier(maintenant)
            val joint =
                registre.liens().map(Liaisons::cleARelever).chunked(Facteur.CLES_MAX).all {
                    relever(it, maintenant, nouvelles)
                }
            expedier(maintenant)
            Bilan(nouvelles, joint)
        }

    /** Dépose le courrier, dans l'ordre. Une boîte en échec n'empêche pas les autres ; sans réseau, on arrête. */
    private suspend fun expedier(maintenant: Instant) {
        val bloquees = mutableSetOf<String>()
        for (c in registre.courrier()) {
            if (c.boite in bloquees) continue
            val vieux = Duration.between(c.creeLe, maintenant) > GARDE
            when (if (vieux) Depot.REFUSE else facteur.deposer(c.boite, c.contenu)) {
                Depot.FAIT, Depot.REFUSE -> registre.retirer(c.id)
                Depot.PLUS_TARD -> bloquees += c.boite
            }
            if (bloquees.size >= ECHECS_MAX) return
        }
    }

    /** Faux si le serveur n'a pas répondu. */
    private suspend fun relever(
        cles: List<String>,
        maintenant: Instant,
        nouvelles: MutableList<Nouvelle>,
    ): Boolean {
        repeat(LOTS_MAX) {
            val lot = facteur.relever(cles) ?: return false
            lot.forEach { e -> ouvrir(e, maintenant)?.let(nouvelles::add) }
            // Effacée seulement après enregistrement : une coupure ici fait relire l'enveloppe, déjà connue.
            if (lot.isNotEmpty() && !facteur.effacer(cles, lot.map { it.id })) return false
            if (lot.size < Facteur.LOT) return true
        }
        return true
    }

    private suspend fun ouvrir(
        e: Enveloppe,
        maintenant: Instant,
    ): Nouvelle? =
        atelier.exclusif {
            val lien =
                registre.liens().firstOrNull { Chiffre.boite(Liaisons.cleARelever(it)) == e.boite }
                    ?: return@exclusif null
            if (lien.etat != EtatLien.ACTIF) return@exclusif liaisons.presentation(lien, e.contenu, maintenant)
            val lu = Chiffre.ouvrir(lien.secrets.cleLien, e.boite, e.contenu)?.let(Messages::lire)
            if (lu == null || lu.numero <= lien.numeroRecu) return@exclusif null
            val aJour = lien.copy(numeroRecu = lu.numero)
            registre.garder(aJour)
            echanges.recevoir(aJour, lu.message, maintenant)
        }

    private companion object {
        /** Au-delà, le serveur aurait déjà effacé l'enveloppe. */
        val GARDE: Duration = Duration.ofDays(30)
        const val ECHECS_MAX = 2
        const val LOTS_MAX = 5
    }
}
