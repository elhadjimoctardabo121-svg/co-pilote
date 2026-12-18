package app.brasdroit.data.db

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "categorie", indices = [Index(value = ["nom"], unique = true)])
data class CategorieEntite(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nom: String,
    val ordre: Int,
)

/** Une tâche. Les instants sont stockés en millisecondes UTC (l'affichage applique Africa/Dakar). */
@Entity(
    tableName = "tache",
    foreignKeys = [
        ForeignKey(
            entity = CategorieEntite::class,
            parentColumns = ["id"],
            childColumns = ["categorieId"],
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [Index("categorieId"), Index("echeanceMs")],
)
data class TacheEntite(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val titre: String,
    val categorieId: Long? = null,
    val echeanceMs: Long? = null,
    val dureeMinutes: Int = 30,
    /** De 1 (faible) à 5 (critique). */
    val importance: Int = 3,
    val faite: Boolean = false,
    val creeLeMs: Long,
    /** ELEVEE, MOYENNE ou FAIBLE (ajouté en version 2). */
    val energie: String = "MOYENNE",
    /** Nombre de fois où la tâche a été reportée (ajouté en version 2). */
    val nbReports: Int = 0,
    /** Instant où la tâche a été terminée ; vide pour les tâches terminées avant la version 3. */
    val termineeLeMs: Long? = null,
)

/** Résultat d'une jointure : la tâche et le nom de sa catégorie. */
data class TacheAvecCategorie(
    @Embedded val tache: TacheEntite,
    val categorieNom: String?,
)

/** Note rattachée à un jour (nombre de jours depuis 1970, indépendant du fuseau). */
@Entity(tableName = "note", indices = [Index(value = ["jourEpoch"])])
data class NoteEntite(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val texte: String,
    val jourEpoch: Long,
    val creeLeMs: Long,
)
