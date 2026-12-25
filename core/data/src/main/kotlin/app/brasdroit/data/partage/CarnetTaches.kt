package app.brasdroit.data.partage

import app.brasdroit.data.db.PartageDao
import app.brasdroit.data.db.TacheDao
import app.brasdroit.data.db.TacheEntite
import app.brasdroit.domain.partage.Carnet
import app.brasdroit.domain.partage.Contenu
import app.brasdroit.domain.partage.TacheLocale
import app.brasdroit.domain.planning.Energie
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Les tâches du téléphone, vues par le partage. Une tâche acceptée devient une tâche comme les autres. */
@Singleton
class CarnetTaches
    @Inject
    constructor(
        private val taches: TacheDao,
        private val partages: PartageDao,
    ) : Carnet {
        override suspend fun lire(id: Long): TacheLocale? =
            taches.parId(id)?.let { t ->
                val echeance = t.echeanceMs?.let(Instant::ofEpochMilli)
                TacheLocale(
                    Contenu(t.titre, echeance, t.dureeMinutes, t.importance, t.energie, t.rappelMinutes),
                    t.faite,
                    t.termineeLeMs?.let(Instant::ofEpochMilli),
                )
            }

        override suspend fun ajouter(
            contenu: Contenu,
            maintenant: Instant,
        ): Long =
            taches.inserer(
                TacheEntite(
                    titre = contenu.titre,
                    echeanceMs = contenu.echeance?.toEpochMilli(),
                    dureeMinutes = contenu.dureeMinutes,
                    importance = contenu.importance,
                    creeLeMs = maintenant.toEpochMilli(),
                    energie = (Energie.entries.firstOrNull { it.name == contenu.energie } ?: Energie.MOYENNE).name,
                    rappelMinutes = contenu.rappelMinutes,
                ),
            )

        override suspend fun changer(
            id: Long,
            contenu: Contenu,
        ) {
            val t = taches.parId(id) ?: return
            val echeance = contenu.echeance?.toEpochMilli()
            taches.mettreAJour(
                t.copy(titre = contenu.titre, echeanceMs = echeance, rappelMinutes = contenu.rappelMinutes),
            )
        }

        override suspend fun terminer(
            id: Long,
            maintenant: Instant,
        ) {
            if (taches.parId(id)?.faite == false) taches.terminer(id, maintenant.toEpochMilli())
        }

        override suspend fun supprimer(id: Long) = partages.supprimerTache(id)
    }
