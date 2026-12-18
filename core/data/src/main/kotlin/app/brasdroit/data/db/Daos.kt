package app.brasdroit.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CategorieDao {
    @Query("SELECT * FROM categorie ORDER BY ordre")
    fun toutes(): Flow<List<CategorieEntite>>

    @Query("SELECT COUNT(*) FROM categorie")
    suspend fun compter(): Int
}

@Dao
interface TacheDao {
    @Insert
    suspend fun inserer(tache: TacheEntite): Long

    @Query(
        "SELECT tache.*, categorie.nom AS categorieNom FROM tache " +
            "LEFT JOIN categorie ON categorie.id = tache.categorieId " +
            "WHERE tache.faite = 0 ORDER BY tache.echeanceMs IS NULL, tache.echeanceMs, tache.id",
    )
    fun actives(): Flow<List<TacheAvecCategorie>>

    @Query("SELECT * FROM tache WHERE id = :id")
    suspend fun parId(id: Long): TacheEntite?

    @Query("UPDATE tache SET faite = 1 WHERE id = :id")
    suspend fun terminer(id: Long)

    @Query("UPDATE tache SET echeanceMs = :echeanceMs, nbReports = nbReports + 1 WHERE id = :id")
    suspend fun reporter(
        id: Long,
        echeanceMs: Long,
    )

    @Query("SELECT COUNT(*) FROM tache")
    suspend fun compter(): Int
}
