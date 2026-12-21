package app.brasdroit.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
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

    /** Date et heure choisies par l'utilisateur : ce n'est pas un report, le compteur ne bouge pas. */
    @Query("UPDATE tache SET echeanceMs = :echeanceMs WHERE id = :id")
    suspend fun planifier(
        id: Long,
        echeanceMs: Long?,
    )

    @Query("UPDATE tache SET echeanceMs = :echeanceMs, nbReports = nbReports + 1 WHERE id = :id")
    suspend fun reporter(
        id: Long,
        echeanceMs: Long,
    )

    @Query("SELECT COUNT(*) FROM tache")
    suspend fun compter(): Int

    /** Remplace la tâche entière : sert à la modification et à l'annulation. */
    @Update
    suspend fun mettreAJour(tache: TacheEntite)

    @Query("UPDATE tache SET ordre = :ordre WHERE id = :id")
    suspend fun ordonner(
        id: Long,
        ordre: Long,
    )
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

    /** Notes dont le rappel est encore à venir. */
    @Query("SELECT * FROM note WHERE rappelMs > :apresMs ORDER BY rappelMs")
    suspend fun aRappeler(apresMs: Long): List<NoteEntite>
}

@Dao
interface EvenementLocalDao {
    @Insert
    suspend fun inserer(evenement: EvenementLocalEntite): Long

    @Query("DELETE FROM evenement_local WHERE id = :id")
    suspend fun supprimer(id: Long)

    @Query("SELECT * FROM evenement_local WHERE id = :id")
    suspend fun parId(id: Long): EvenementLocalEntite?

    /** Modification, ou remise en place à l'identique (annulation d'une suppression). */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun remplacer(evenement: EvenementLocalEntite)

    /** Appel bloquant, comme la lecture de l'agenda du téléphone : à lancer hors du fil principal. */
    @Query("SELECT * FROM evenement_local WHERE finMs > :debutMs AND debutMs < :finMs ORDER BY debutMs")
    fun entre(
        debutMs: Long,
        finMs: Long,
    ): List<EvenementLocalEntite>

    /** Émet à chaque ajout ou suppression : sert à recalculer le plan et les rappels. */
    @Query("SELECT id FROM evenement_local")
    fun identifiants(): Flow<List<Long>>

    /** Appel bloquant : les rendez-vous encore à venir, à envoyer dans l'agenda du téléphone. */
    @Query("SELECT * FROM evenement_local WHERE finMs > :maintenantMs ORDER BY debutMs")
    fun avenir(maintenantMs: Long): List<EvenementLocalEntite>
}

@Dao
interface RappelEvenementDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enregistrer(rappel: RappelEvenementEntite)

    /** Appel bloquant : à lancer hors du fil principal. */
    @Query("SELECT * FROM rappel_evenement")
    fun tous(): List<RappelEvenementEntite>

    @Query("SELECT minutes FROM rappel_evenement WHERE eventId = :eventId")
    suspend fun de(eventId: Long): Int?
}
