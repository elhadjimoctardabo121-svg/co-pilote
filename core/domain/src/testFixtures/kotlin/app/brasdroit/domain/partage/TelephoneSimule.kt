package app.brasdroit.domain.partage

import java.time.Instant

/** Un registre en mémoire, pour les tests. */
class RegistreMemoire(
    override var monNom: String,
) : Registre {
    private val liens = mutableMapOf<Long, Lien>()
    private val partages = mutableMapOf<Long, Partage>()
    private val courrier = mutableMapOf<Long, Courrier>()
    private var suivant = 1L

    override suspend fun <T> ensemble(bloc: suspend () -> T): T = bloc()

    override suspend fun liens() = liens.values.toList()

    override suspend fun garder(lien: Lien): Long {
        val id = lien.id.takeIf { it > 0 } ?: suivant++
        liens[id] = lien.copy(id = id)
        return id
    }

    override suspend fun oublier(lienId: Long) {
        liens.remove(lienId)
        partages.values.removeAll { it.lienId == lienId }
    }

    override suspend fun partages() = partages.values.toList()

    override suspend fun garder(partage: Partage): Long {
        val id = partage.id.takeIf { it > 0 } ?: suivant++
        partages[id] = partage.copy(id = id)
        return id
    }

    override suspend fun courrier() = courrier.values.toList()

    override suspend fun poster(courrier: Courrier) {
        val id = suivant++
        this.courrier[id] = courrier.copy(id = id)
    }

    override suspend fun retirer(courrierId: Long) {
        courrier.remove(courrierId)
    }
}

/** Les tâches d'un téléphone simulé. */
class CarnetMemoire : Carnet {
    val taches = mutableMapOf<Long, TacheLocale>()
    private var suivant = 100L

    override suspend fun lire(id: Long) = taches[id]

    override suspend fun ajouter(
        contenu: Contenu,
        maintenant: Instant,
    ): Long = suivant++.also { taches[it] = TacheLocale(contenu, false, null) }

    override suspend fun changer(
        id: Long,
        contenu: Contenu,
    ) {
        taches[id]?.let { taches[id] = it.copy(contenu = contenu) }
    }

    override suspend fun terminer(
        id: Long,
        maintenant: Instant,
    ) {
        taches[id]?.let { taches[id] = it.copy(faite = true, termineeLe = maintenant) }
    }

    override suspend fun supprimer(id: Long) {
        taches.remove(id)
    }
}

/** Un téléphone complet, sans Android : le vrai code du partage, sur des données en mémoire. */
class TelephoneSimule(
    nom: String,
    facteur: Facteur,
) {
    val registre = RegistreMemoire(nom)
    val carnet = CarnetMemoire()
    private val atelier = Atelier(registre)
    val liaisons = Liaisons(atelier)
    val echanges = Echanges(atelier, carnet)
    private val tournee = Tournee(atelier, liaisons, echanges, facteur)

    suspend fun passage(maintenant: Instant): Bilan = tournee.faire(maintenant)

    suspend fun personne(): Lien = registre.liens().single()

    suspend fun partage(): Partage = registre.partages().single()
}
