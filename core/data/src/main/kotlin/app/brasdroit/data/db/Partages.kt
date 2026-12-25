package app.brasdroit.data.db

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Une personne liée (ajouté en version 8). [secrets] est chiffré avec une clé du matériel sécurisé du téléphone. */
@Entity(tableName = "lien")
data class LienEntite(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nom: String,
    /** INVITATION, ATTENTE ou ACTIF. */
    val etat: String,
    val secrets: String,
    val creeLeMs: Long,
    val numeroEnvoi: Long,
    val numeroRecu: Long,
)

/** Ce que l'écran montre d'une personne : jamais ses clés. */
data class LienVu(
    val id: Long,
    val nom: String,
    val etat: String,
)

/** Une tâche confiée ou reçue (ajouté en version 8). */
@Entity(
    tableName = "partage",
    foreignKeys = [
        ForeignKey(
            entity = LienEntite::class,
            parentColumns = ["id"],
            childColumns = ["lienId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("lienId"), Index("tacheId")],
)
data class PartageEntite(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val lienId: Long,
    val ref: String,
    val sens: String,
    val etat: String,
    val tacheId: Long?,
    val titre: String,
    val echeanceMs: Long?,
    val dureeMinutes: Int,
    val importance: Int,
    val energie: String,
    val rappelMinutes: Int?,
    val majLeMs: Long,
)

/** Une enveloppe chiffrée qui attend le réseau (ajouté en version 8). */
@Entity(tableName = "courrier")
data class CourrierEntite(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val boite: String,
    val contenu: String,
    val creeLeMs: Long,
)

@Dao
interface LienDao {
    @Query("SELECT id, nom, etat FROM lien ORDER BY nom COLLATE NOCASE, id")
    fun personnes(): Flow<List<LienVu>>

    @Query("SELECT * FROM lien ORDER BY id")
    suspend fun liens(): List<LienEntite>

    @Upsert
    suspend fun garderLien(lien: LienEntite): Long

    @Query("DELETE FROM lien WHERE id = :id")
    suspend fun oublierLien(id: Long)
}

@Dao
interface PartageDao {
    @Query("SELECT * FROM partage ORDER BY majLeMs DESC, id DESC")
    fun partagesSuivis(): Flow<List<PartageEntite>>

    @Query("SELECT * FROM partage ORDER BY id")
    suspend fun partages(): List<PartageEntite>

    @Upsert
    suspend fun garderPartage(partage: PartageEntite): Long

    @Query("DELETE FROM partage WHERE etat NOT IN ('PROPOSEE', 'ACCEPTEE') AND majLeMs < :avantMs")
    suspend fun purger(avantMs: Long)

    @Query("SELECT * FROM courrier ORDER BY id")
    suspend fun courrier(): List<CourrierEntite>

    @Insert
    suspend fun poster(courrier: CourrierEntite)

    @Query("DELETE FROM courrier WHERE id = :id")
    suspend fun retirer(id: Long)

    /** Seulement pour une tâche reçue que la personne qui l'a confiée vient d'annuler. */
    @Query("DELETE FROM tache WHERE id = :id")
    suspend fun supprimerTache(id: Long)

    /** Émet dès qu'une tâche confiée ou reçue change sur ce téléphone, quel que soit l'endroit du changement. */
    @Query(
        "SELECT tache.id || '|' || tache.titre || '|' || IFNULL(tache.echeanceMs, '') || '|' || tache.faite " +
            "FROM partage JOIN tache ON tache.id = partage.tacheId " +
            "WHERE partage.etat IN ('PROPOSEE', 'ACCEPTEE') ORDER BY partage.id",
    )
    fun changements(): Flow<List<String>>
}
