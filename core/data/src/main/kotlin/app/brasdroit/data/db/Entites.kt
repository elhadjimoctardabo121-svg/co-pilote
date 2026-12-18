package app.brasdroit.data.db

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
)
