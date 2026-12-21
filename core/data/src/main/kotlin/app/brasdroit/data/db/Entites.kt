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
    /** Rappel demandé à voix haute, en minutes avant l'échéance (ajouté en version 5). */
    val rappelMinutes: Int? = null,
    /** Place choisie à la main dans la liste (glisser-déposer, ajouté en version 6) ; vide : pas encore rangée. */
    val ordre: Long? = null,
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
    /** Heure à laquelle rappeler la note (ajouté en version 7) ; vide : jamais rappelée. */
    val rappelMs: Long? = null,
    /** Note marquée importante (ajouté en version 7). */
    val importante: Boolean = false,
)

/** Rendez-vous créé dans CO-PILOTE (voix ou note) ; il reste sur le téléphone, jamais envoyé ailleurs. */
@Entity(tableName = "evenement_local", indices = [Index(value = ["debutMs"])])
data class EvenementLocalEntite(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val titre: String,
    val debutMs: Long,
    val finMs: Long,
    val lieu: String? = null,
    val rappelMinutes: Int? = null,
    val creeLeMs: Long,
)

/** Rappel choisi à la voix pour un événement du téléphone (identifiant Android) : CO-PILOTE le sonne à sa façon. */
@Entity(tableName = "rappel_evenement")
data class RappelEvenementEntite(
    @PrimaryKey val eventId: Long,
    val minutes: Int,
)
