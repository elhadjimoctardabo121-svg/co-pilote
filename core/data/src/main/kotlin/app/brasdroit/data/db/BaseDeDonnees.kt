package app.brasdroit.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import app.brasdroit.domain.CategoriesParDefaut

@Database(
    entities = [CategorieEntite::class, TacheEntite::class],
    version = 1,
    exportSchema = true,
)
abstract class BaseDeDonnees : RoomDatabase() {
    abstract fun categorieDao(): CategorieDao

    abstract fun tacheDao(): TacheDao

    companion object {
        const val NOM = "bras-droit.db"

        fun creer(contexte: Context): BaseDeDonnees =
            Room
                .databaseBuilder(contexte, BaseDeDonnees::class.java, NOM)
                .addCallback(SemisInitial)
                .build()
    }

    /** Insère les 8 catégories par défaut à la création de la base. */
    private object SemisInitial : Callback() {
        override fun onCreate(db: SupportSQLiteDatabase) {
            CategoriesParDefaut.noms.forEachIndexed { ordre, nom ->
                db.execSQL("INSERT INTO categorie (nom, ordre) VALUES (?, ?)", arrayOf<Any>(nom, ordre))
            }
        }
    }
}
