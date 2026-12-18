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

    @Query("UPDATE tache SET faite = 1, termineeLeMs = :quandMs WHERE id = :id")
    suspend fun terminer(
        id: Long,
        quandMs: Long,
    )

    @Query("SELECT COUNT(*) FROM tache WHERE faite = 1 AND termineeLeMs >= :debutMs AND termineeLeMs < :finMs")
    suspend fun compterTerminees(
        debutMs: Long,
        finMs: Long,
    ): Int

    @Query(
        "SELECT tache.*, categorie.nom AS categorieNom FROM tache " +
            "LEFT JOIN categorie ON categorie.id = tache.categorieId ORDER BY tache.id",
    )
    suspend fun toutes(): List<TacheAvecCategorie>

    @Query("UPDATE tache SET echeanceMs = :echeanceMs, nbReports = nbReports + 1 WHERE id = :id")
    suspend fun reporter(
        id: Long,
        echeanceMs: Long,
    )

    @Query("SELECT COUNT(*) FROM tache")
    suspend fun compter(): Int
}

@Dao
interface NoteDao {
    @Insert
    suspend fun inserer(note: NoteEntite): Long

    @Query("DELETE FROM note WHERE id = :id")
    suspend fun supprimer(id: Long)

    @Query("SELECT * FROM note WHERE jourEpoch BETWEEN :debut AND :fin ORDER BY jourEpoch, id")
    fun entre(
        debut: Long,
        fin: Long,
    ): Flow<List<NoteEntite>>

    @Query("SELECT * FROM note ORDER BY jourEpoch, id")
    suspend fun toutes(): List<NoteEntite>
}
