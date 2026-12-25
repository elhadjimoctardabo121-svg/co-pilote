package app.brasdroit.data.db

import androidx.sqlite.db.SupportSQLiteDatabase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.mockito.ArgumentMatchers.anyString
import org.mockito.Mockito.doAnswer
import org.mockito.Mockito.mock
import java.io.File

/**
 * La mise à jour depuis la version publiée (base 7) doit donner exactement la base que Room attend (8), sinon
 * l'application ne s'ouvre plus. On compare le SQL de la migration à celui que Room a écrit dans schemas/8.json.
 */
class MigrationTest {
    private val schemas = File("schemas/app.brasdroit.data.db.BaseDeDonnees")
    private val sql = Regex(""""createSql": "(.*)"""")
    private val table = Regex(""""tableName": "(.*)"""")

    /** Toutes les instructions de création, avec le vrai nom de table. */
    private fun creations(version: Int): Set<String> {
        var nom = ""
        return File(schemas, "$version.json")
            .readLines()
            .mapNotNull { ligne ->
                table.find(ligne)?.let { nom = it.groupValues[1] }
                sql
                    .find(ligne)
                    ?.groupValues
                    ?.get(1)
                    ?.replace("\${TABLE_NAME}", nom)
            }.toSet()
    }

    @Test
    fun `de la version 7 a la version 8, rien d'autre que les trois tables neuves`() {
        val faites = mutableSetOf<String>()
        val db = mock(SupportSQLiteDatabase::class.java)
        doAnswer { faites.add(it.getArgument(0)) }.`when`(db).execSQL(anyString())
        BaseDeDonnees.MIGRATION_7_8.migrate(db)
        assertEquals(creations(8) - creations(7), faites)
        assertEquals("aucune table existante n'est changée", emptySet<String>(), creations(7) - creations(8))
        assertFalse(faites.any { "DROP" in it || "DELETE FROM" in it })
    }
}
