package app.brasdroit.data.taches

import app.brasdroit.data.db.CategorieDao
import app.brasdroit.data.db.CategorieEntite
import app.brasdroit.data.db.TacheAvecCategorie
import app.brasdroit.data.db.TacheDao
import app.brasdroit.data.db.TacheEntite
import app.brasdroit.domain.planning.Energie
import app.brasdroit.domain.planning.Report
import app.brasdroit.domain.planning.Tache
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton

/** Saisie d'une nouvelle tâche, déjà validée côté écran. */
data class NouvelleTache(
    val titre: String,
    val categorieId: Long?,
    val echeance: Instant?,
    val dureeMinutes: Int,
    val importance: Int,
    val energie: Energie,
)

@Singleton
class TacheRepository
    @Inject
    constructor(
        private val taches: TacheDao,
        private val categories: CategorieDao,
    ) {
        fun actives(): Flow<List<Tache>> = taches.actives().map { liste -> liste.map { it.versDomaine() } }

        fun categories(): Flow<List<CategorieEntite>> = categories.toutes()

        suspend fun ajouter(
            nouvelle: NouvelleTache,
            maintenant: Instant,
        ): Long {
            require(nouvelle.titre.isNotBlank()) { "Le titre ne peut pas être vide." }
            return taches.inserer(
                TacheEntite(
                    titre = nouvelle.titre.trim(),
                    categorieId = nouvelle.categorieId,
                    echeanceMs = nouvelle.echeance?.toEpochMilli(),
                    dureeMinutes = nouvelle.dureeMinutes,
                    importance = nouvelle.importance,
                    creeLeMs = maintenant.toEpochMilli(),
                    energie = nouvelle.energie.name,
                ),
            )
        }

        suspend fun terminer(id: Long) = taches.terminer(id)

        suspend fun reporterADemain(
            id: Long,
            maintenant: Instant,
            zone: ZoneId,
        ) {
            val tache = taches.parId(id) ?: return
            val actuelle = tache.echeanceMs?.let(Instant::ofEpochMilli)
            taches.reporter(id, Report.nouvelleEcheance(actuelle, maintenant, zone).toEpochMilli())
        }
    }

internal fun TacheAvecCategorie.versDomaine(): Tache =
    Tache(
        id = tache.id,
        titre = tache.titre,
        categorie = categorieNom ?: "Sans catégorie",
        dureeMinutes = tache.dureeMinutes,
        importance = tache.importance,
        creeLe = Instant.ofEpochMilli(tache.creeLeMs),
        energie = Energie.entries.firstOrNull { it.name == tache.energie } ?: Energie.MOYENNE,
        echeance = tache.echeanceMs?.let(Instant::ofEpochMilli),
        faite = tache.faite,
    )
