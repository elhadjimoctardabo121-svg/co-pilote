package app.brasdroit.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import app.brasdroit.domain.CategoriesParDefaut

@Database(
    entities =
        [
            CategorieEntite::class,
            TacheEntite::class,
            NoteEntite::class,
            EvenementLocalEntite::class,
            RappelEvenementEntite::class,
        ],
    version = 7,
    exportSchema = true,
)
abstract class BaseDeDonnees : RoomDatabase() {
    abstract fun categorieDao(): CategorieDao

    abstract fun tacheDao(): TacheDao

    abstract fun noteDao(): NoteDao

    abstract fun evenementLocalDao(): EvenementLocalDao

    abstract fun rappelEvenementDao(): RappelEvenementDao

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

        /** Version 5 : rendez-vous créés dans l'application, et rappel choisi pour une tâche. */
        val MIGRATION_4_5 =
            object : Migration(4, 5) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `evenement_local` " +
                            "(`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                            "`titre` TEXT NOT NULL, `debutMs` INTEGER NOT NULL, `finMs` INTEGER NOT NULL, " +
                            "`lieu` TEXT, `rappelMinutes` INTEGER, `creeLeMs` INTEGER NOT NULL)",
                    )
                    db.execSQL(
                        "CREATE INDEX IF NOT EXISTS `index_evenement_local_debutMs` ON `evenement_local` (`debutMs`)",
                    )
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS `rappel_evenement` " +
                            "(`eventId` INTEGER PRIMARY KEY NOT NULL, `minutes` INTEGER NOT NULL)",
                    )
                    db.execSQL("ALTER TABLE tache ADD COLUMN rappelMinutes INTEGER")
                }
            }

        /** Version 6 : ordre des tâches choisi à la main. Aucune donnée existante n'est touchée. */
        val MIGRATION_5_6 =
            object : Migration(5, 6) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE tache ADD COLUMN ordre INTEGER")
                }
            }

        /** Version 7 : heure de rappel et importance des notes. Aucune donnée existante n'est touchée. */
        val MIGRATION_6_7 =
            object : Migration(6, 7) {
                override fun migrate(db: SupportSQLiteDatabase) {
                    db.execSQL("ALTER TABLE note ADD COLUMN rappelMs INTEGER")
                    db.execSQL("ALTER TABLE note ADD COLUMN importante INTEGER NOT NULL DEFAULT 0")
                }
            }

        fun creer(contexte: Context): BaseDeDonnees =
            Room
                .databaseBuilder(contexte, BaseDeDonnees::class.java, NOM)
                .addCallback(SemisInitial)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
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
