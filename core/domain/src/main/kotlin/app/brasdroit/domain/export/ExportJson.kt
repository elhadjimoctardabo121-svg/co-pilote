package app.brasdroit.domain.export

import app.brasdroit.domain.notes.Note
import java.time.Instant

/** Une tâche telle qu'elle est exportée : tout ce que l'application sait d'elle, rien d'autre. */
data class TacheExportee(
    val titre: String,
    val categorie: String?,
    val echeance: Instant?,
    val dureeMinutes: Int,
    val importance: Int,
    val energie: String,
    val faite: Boolean,
    val creeLe: Instant,
    val termineeLe: Instant?,
    val nbReports: Int,
)

/**
 * Export des données de l'utilisateur au format JSON, écrit à la main (aucune dépendance, testable sans Android).
 * Ne contient jamais de secret : ni jeton Gmail, ni clé, ni identifiant. Les dates sont en ISO 8601 (UTC).
 */
object ExportJson {
    const val VERSION_FORMAT = 1

    fun construire(
        exporteLe: Instant,
        categories: List<String>,
        taches: List<TacheExportee>,
        reglages: String,
        notes: List<Note> = emptyList(),
    ): String {
        val lignes = taches.map { "    " + tache(it) }
        val liste = if (lignes.isEmpty()) "[]" else "[\n" + lignes.joinToString(",\n") + "\n  ]"
        return listOf(
            "{",
            """  "application": "Bras droit",""",
            """  "versionFormat": $VERSION_FORMAT,""",
            """  "exporteLe": ${texte(exporteLe.toString())},""",
            """  "categories": [${categories.joinToString(", ") { texte(it) }}],""",
            """  "reglages": ${texte(reglages)},""",
            """  "notes": [${notes.joinToString(
                ", ",
            ) { """{"jour": "${it.jour}", "texte": ${texte(it.texte)}}""" }}],""",
            """  "taches": $liste""",
            "}",
            "",
        ).joinToString("\n")
    }

    private fun tache(t: TacheExportee): String =
        listOf(
            "titre" to texte(t.titre),
            "categorie" to optionnel(t.categorie),
            "echeance" to optionnel(t.echeance?.toString()),
            "dureeMinutes" to t.dureeMinutes.toString(),
            "importance" to t.importance.toString(),
            "energie" to texte(t.energie),
            "faite" to t.faite.toString(),
            "creeLe" to texte(t.creeLe.toString()),
            "termineeLe" to optionnel(t.termineeLe?.toString()),
            "nbReports" to t.nbReports.toString(),
        ).joinToString(", ", "{", "}") { (cle, valeur) -> """"$cle": $valeur""" }

    private fun optionnel(valeur: String?): String = valeur?.let { texte(it) } ?: "null"

    /** Chaîne JSON : guillemets, barre oblique inverse et caractères de contrôle échappés. */
    internal fun texte(valeur: String): String {
        val sb = StringBuilder("\"")
        for (c in valeur) {
            when {
                c == '"' -> sb.append("\\\"")
                c == '\\' -> sb.append("\\\\")
                c == '\n' -> sb.append("\\n")
                c == '\r' -> sb.append("\\r")
                c == '\t' -> sb.append("\\t")
                c < ' ' -> sb.append("\\u%04x".format(c.code))
                else -> sb.append(c)
            }
        }
        return sb.append('"').toString()
    }
}
