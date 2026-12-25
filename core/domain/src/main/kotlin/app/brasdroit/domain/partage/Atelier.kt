package app.brasdroit.domain.partage

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant

/**
 * Le registre et ses outils communs. Une seule opération à la fois, enregistrée d'un bloc : si le téléphone s'éteint
 * au milieu, rien n'est à moitié fait. Aucun accès au réseau ici.
 */
class Atelier(
    val registre: Registre,
) {
    private val verrou = Mutex()

    suspend fun <T> exclusif(bloc: suspend () -> T): T = verrou.withLock { registre.ensemble(bloc) }

    suspend fun lien(id: Long): Lien? = registre.liens().firstOrNull { it.id == id }

    /** Chiffre [message] pour la personne liée et le met au courrier. À appeler dans [exclusif]. */
    suspend fun ecrire(
        lienId: Long,
        message: Message,
        maintenant: Instant,
    ) {
        val lien = lien(lienId)?.takeIf { it.etat == EtatLien.ACTIF } ?: return
        val numero = lien.numeroEnvoi + 1
        registre.garder(lien.copy(numeroEnvoi = numero))
        val clair = Messages.ecrire(MessageNumerote(numero, message))
        val s = lien.secrets
        registre.poster(Courrier(0, s.saBoite, Chiffre.fermer(s.cleLien, s.saBoite, clair), maintenant))
    }
}
