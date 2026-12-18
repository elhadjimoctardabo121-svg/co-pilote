package app.brasdroit.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.brasdroit.domain.CategoriesParDefaut

@Database(
    entities = [CategorieEntite::class, TacheEntite::class, NoteEntite::class],
    version = 4,
    exportSchema = true,
)
abstract class BaseDeDonnees : RoomDatabase() {
    abstract fun categorieDao(): CategorieDao

    abstract fun tacheDao(): TacheDao

    abstract fun noteDao(): NoteDao

    companion object {
        const val NOM = "bras-droit.db"

        /** Version 2 : niveau d'énergie et compteur de reports sur les tâches. */
        val MIGRATION_1_2 =
            object : Migration(1, 2) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE tache ADD COLUMN energie TEXT NOT NULL DEFAULT 'MOYENNE'")
                    db.execSQL("ALTER TABLE tache ADD COLUMN nbReports INTEGER NOT NULL DEFAULT 0")
                }
            }

        /** Version 3 : date de fin des tâches (pour compter ce qui est fait dans la journée). */
        val MIGRATION_2_3 =
            object : Migration(2, 3) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE tache ADD COLUMN termineeLeMs INTEGER")
                }
            }

        /** Version 4 : notes vocales rattachées à un jour. */
        val MIGRATION_3_4 =
            object : Migration(3, 4) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `note` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`texte` TEXT NOT NULL, `jourEpoch` INTEGER NOT NULL, `creeLeMs` INTEGER NOT NULL)",
                    )
                    db.execSQL("CREATE INDEX IF NOT EXISTS `index_note_jourEpoch` ON `note` (`jourEpoch`)")
                }
            }

        fun creer(contexte: Context): BaseDeDonnees =
            Room
                .databaseBuilder(contexte, BaseDeDonnees::class.java, NOM)
                .addCallback(SemisInitial)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4)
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
