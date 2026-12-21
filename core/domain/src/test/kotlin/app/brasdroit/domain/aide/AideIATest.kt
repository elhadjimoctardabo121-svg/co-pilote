package app.brasdroit.domain.aide

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AideIATest {
    @Test
    fun `la requete ne contient que la question, les fonctions et les categories`() {
        val r = AideIA.requete("""Que sais-tu "faire" ?""", listOf("Emploi du temps"), "0.16.0")
        assertTrue(r.startsWith("""{"question":"Que sais-tu \"faire\" ?""""))
        val cles = Regex(""""(\w+)":""").findAll(r).map { it.groupValues[1] }.toSet()
        assertEquals(setOf("question", "langue", "version", "fonctions", "categories"), cles)
    }

    @Test
    fun `la reponse du relais est lue, vide ou abimee elle est ignoree`() {
        assertEquals(
            """Je gère "votre" agenda.""" + "\n" + "Et vos tâches.",
            AideIA.lire("""{"texte":"Je g\u00e8re \"votre\" agenda.\nEt vos tâches."}"""),
        )
        assertNull(AideIA.lire("""{"texte":"  "}"""))
        assertNull(AideIA.lire("erreur"))
    }
}
