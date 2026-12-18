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

    @Query("SELECT * FROM tache WHERE faite = 0 AND echeanceMs >= :debutMs AND echeanceMs < :finMs ORDER BY echeanceMs")
    fun duJour(
        debutMs: Long,
        finMs: Long,
    ): Flow<List<TacheEntite>>

    @Query("SELECT COUNT(*) FROM tache")
    suspend fun compter(): Int
}
