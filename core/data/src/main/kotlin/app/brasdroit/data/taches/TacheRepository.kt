package app.brasdroit.data.taches

import app.brasdroit.data.db.CategorieDao
import app.brasdroit.data.db.CategorieEntite
import app.brasdroit.data.db.TacheAvecCategorie
import app.brasdroit.data.db.TacheDao
import app.brasdroit.data.db.TacheEntite
import app.brasdroit.domain.export.TacheExportee
import app.brasdroit.domain.planning.Energie
import app.brasdroit.domain.planning.Report
import app.brasdroit.domain.planning.Tache
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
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
    val rappelMinutes: Int? = null,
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
                    rappelMinutes = nouvelle.rappelMinutes,
                ),
            )
        }

        suspend fun terminer(
            id: Long,
            maintenant: Instant,
        ) = taches.terminer(id, maintenant.toEpochMilli())

        /**
         * Nombre de tâches terminées entre [debut] (inclus) et [fin] (exclu).
         * Celles terminées avant la version 3 de la base n'ont pas de date : elles ne comptent pas.
         */
        suspend fun termineesEntre(
            debut: Instant,
            fin: Instant,
        ): Int = taches.compterTerminees(debut.toEpochMilli(), fin.toEpochMilli())

        /** Tâches terminées pendant la journée qui contient [maintenant]. */
        suspend fun termineesAujourdhui(
            maintenant: Instant,
            zone: ZoneId,
        ): Int {
            val debut =
                maintenant
                    .atZone(zone)
                    .toLocalDate()
                    .atStartOfDay(zone)
                    .toInstant()
            return termineesEntre(
                debut,
                debut
                    .atZone(zone)
                    .toLocalDate()
                    .plusDays(1)
                    .atStartOfDay(zone)
                    .toInstant(),
            )
        }

        /** Toutes les tâches, faites ou non, pour l'export. */
        suspend fun toutesPourExport(): List<TacheExportee> =
            taches.toutes().map {
                TacheExportee(
                    titre = it.tache.titre,
                    categorie = it.categorieNom,
                    echeance = it.tache.echeanceMs?.let(Instant::ofEpochMilli),
                    dureeMinutes = it.tache.dureeMinutes,
                    importance = it.tache.importance,
                    energie = it.tache.energie,
                    faite = it.tache.faite,
                    creeLe = Instant.ofEpochMilli(it.tache.creeLeMs),
                    termineeLe = it.tache.termineeLeMs?.let(Instant::ofEpochMilli),
                    nbReports = it.tache.nbReports,
                )
            }

        suspend fun nomsCategories(): List<String> = categories.toutes().first().map { it.nom }

        suspend fun planifier(
            id: Long,
            echeance: Instant?,
        ) = taches.planifier(id, echeance?.toEpochMilli())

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
        rappelMinutes = tache.rappelMinutes,
        ordre = tache.ordre,
    )
