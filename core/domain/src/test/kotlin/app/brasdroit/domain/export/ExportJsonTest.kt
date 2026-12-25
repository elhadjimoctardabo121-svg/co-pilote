package app.brasdroit.domain.export

import app.brasdroit.domain.notes.Note
import app.brasdroit.domain.partage.Contenu
import app.brasdroit.domain.partage.EtatLien
import app.brasdroit.domain.partage.EtatPartage
import app.brasdroit.domain.partage.Lien
import app.brasdroit.domain.partage.Partage
import app.brasdroit.domain.partage.Secrets
import app.brasdroit.domain.partage.Sens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class ExportJsonTest {
    private val t0 = Instant.parse("2026-12-18T10:00:00Z")

    private fun tache(
        titre: String = "Corriger les copies",
        termineeLe: Instant? = null,
    ) = TacheExportee(
        titre,
        "Enseignement",
        Instant.parse("2026-12-19T17:00:00Z"),
        60,
        4,
        "ELEVEE",
        false,
        t0,
        termineeLe,
        2,
    )

    private fun contient(
        json: String,
        extrait: String,
    ) = assertTrue(extrait, json.contains(extrait))

    @Test
    fun `une tache complete`() {
        val json = ExportJson.construire(t0, listOf("Enseignement"), listOf(tache()), "brief|10:00")
        contient(json, """"application": "CO-PILOTE"""")
        contient(json, """"exporteLe": "2026-12-18T10:00:00Z"""")
        contient(json, """"categories": ["Enseignement"]""")
        contient(json, """"titre": "Corriger les copies"""")
        contient(json, """"echeance": "2026-12-19T17:00:00Z"""")
        contient(json, """"dureeMinutes": 60""")
        contient(json, """"faite": false""")
        contient(json, """"termineeLe": null""")
        contient(json, """"nbReports": 2""")
    }

    @Test
    fun `une tache terminee garde sa date de fin`() {
        val json = ExportJson.construire(t0, emptyList(), listOf(tache(termineeLe = t0)), "")
        contient(json, """"termineeLe": "2026-12-18T10:00:00Z"""")
    }

    @Test
    fun `aucune tache donne une liste vide valide`() {
        val json = ExportJson.construire(t0, emptyList(), emptyList(), "")
        contient(json, """"taches": []""")
        contient(json, """"categories": []""")
    }

    @Test
    fun `les caracteres speciaux sont echappes`() {
        val brut = "a" + '"' + "b" + '\\' + "c" + '\n' + "d" + '\t' + "e"
        assertEquals("""a\"b\\c\nd\te""", ExportJson.texte(brut).trim('"'))
        assertEquals("""\u0001""", ExportJson.texte("\u0001").trim('"'))
        assertEquals("é « » ç", ExportJson.texte("é « » ç").trim('"'))
    }

    @Test
    fun `un titre qui ressemble a du json ne casse pas la structure`() {
        val json = ExportJson.construire(t0, emptyList(), listOf(tache(""""}, {"faite": true""")), "")
        assertFalse(json.contains(""""titre": ""}"""))
        contient(json, """\"}, {\"faite\": true""")
    }

    @Test
    fun `plusieurs taches sont separees par des virgules`() {
        val json = ExportJson.construire(t0, emptyList(), listOf(tache("A"), tache("B")), "")
        assertEquals(2, Regex(""""titre":""").findAll(json).count())
        assertEquals(1, Regex("""\},\n    \{""").findAll(json).count())
    }

    @Test
    fun `les personnes liees sont exportees sans leurs cles`() {
        val secrets = Secrets("SECRET1", "SECRET2", "SECRET3", "SECRET4", "SECRET5", "SECRET6")
        val lien = Lien(7, "Moussa", EtatLien.ACTIF, secrets, t0)
        val contenu = Contenu("Porter les documents", null, 30, 3, "MOYENNE", 60)
        val partage = Partage(1, 7, "SECRET7", Sens.RECUE, EtatPartage.ACCEPTEE, contenu, 3, t0)
        val personnes = ExportJson.personnes(listOf(lien), listOf(partage))
        val json = ExportJson.construire(t0, emptyList(), emptyList(), "", personnes = personnes)
        contient(json, """"personnes": [{"nom": "Moussa", "depuisLe": "2026-12-18T10:00:00Z"""")
        contient(json, """"sens": "reçue", "titre": "Porter les documents", "echeance": null, "etat": "ACCEPTEE"""")
        assertFalse(json.contains("SECRET"))
    }

    @Test
    fun `les notes sont exportees avec leur jour`() {
        val notes = listOf(Note(1, "préparer le cours", java.time.LocalDate.of(2026, 12, 19)))
        val json = ExportJson.construire(t0, emptyList(), emptyList(), "", notes)
        contient(json, """"notes": [{"jour": "2026-12-19", "texte": "préparer le cours"}]""")
    }
}
