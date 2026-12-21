package app.brasdroit.data.taches

import app.brasdroit.data.db.TacheDao
import app.brasdroit.data.db.TacheEntite
import app.brasdroit.domain.planning.Energie
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Ce qu'on peut changer sur une tâche existante. */
data class ChangementTache(
    val titre: String,
    val echeance: Instant?,
    val importance: Int,
    val energie: Energie,
    val dureeMinutes: Int? = null,
    /** Rappel : minutes avant l'échéance (60 : 1 h avant puis toutes les 30 min ; 0 : à l'heure) ; `null` : aucun. */
    val rappelMinutes: Int? = null,
)

/**
 * Modifier, terminer, reporter ou ranger une tâche, en gardant chaque fois l'état d'avant pour le bouton
 * « Annuler ». Les tâches restent sur le téléphone.
 */
@Singleton
class TacheEdition
    @Inject
    constructor(
        private val taches: TacheDao,
    ) {
        suspend fun avant(id: Long): TacheEntite? = taches.parId(id)

        /** Renvoie la tâche telle qu'elle était, pour pouvoir annuler ; `null` si elle n'existe plus. */
        suspend fun modifier(
            id: Long,
            c: ChangementTache,
        ): TacheEntite? {
            val avant = taches.parId(id) ?: return null
            taches.mettreAJour(
                avant.copy(
                    titre = c.titre.trim().ifEmpty { avant.titre },
                    echeanceMs = c.echeance?.toEpochMilli(),
                    importance = c.importance.coerceIn(1, IMPORTANCE_MAX),
                    energie = c.energie.name,
                    dureeMinutes = c.dureeMinutes ?: avant.dureeMinutes,
                    rappelMinutes = c.rappelMinutes,
                ),
            )
            return avant
        }

        /** Remet la tâche exactement comme elle était (annulation). */
        suspend fun restaurer(avant: TacheEntite) = taches.mettreAJour(avant)

        /** Range les tâches dans l'ordre donné (glisser-déposer). */
        suspend fun ordonner(ids: List<Long>) = ids.forEachIndexed { i, id -> taches.ordonner(id, i.toLong()) }

        private companion object {
            const val IMPORTANCE_MAX = 5
        }
    }
