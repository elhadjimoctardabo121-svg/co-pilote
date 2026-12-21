package app.brasdroit.domain.aide

/**
 * Ce qui part vers le relais d'IA pour la commande « aide » : la question, la liste réelle des fonctions
 * et les catégories de la banque. JAMAIS l'agenda, les tâches, les notes ni les e-mails : la requête est
 * construite ici, sans aucun accès à ces données.
 */
object AideIA {
    const val QUESTION_MAX = 300

    /** Ce que CO-PILOTE sait réellement faire : l'IA ne doit rien promettre d'autre. */
    val FONCTIONS: List<String> =
        listOf(
            "Dire la journée, la semaine ou un jour précis de l'agenda du téléphone",
            "Dire le prochain rendez-vous, les créneaux libres, l'heure de début et de fin d'une journée",
            "Trouver un créneau libre d'une durée donnée",
            "Ajouter, déplacer, modifier ou annuler un rendez-vous (avec confirmation)",
            "Ajouter une tâche avec échéance, urgence et rappel ; dire les tâches du jour, urgentes ou en retard",
            "Marquer une tâche faite ou la reporter",
            "Prendre et relire des notes vocales datées",
            "Rappels à l'heure, avant chaque rendez-vous, et point de contrôle réglable (3 h par défaut)",
            "Chercher dans l'agenda, les tâches et les notes les mots d'une question",
            "Dire les dates des fêtes (Tabaski, Korité, Magal…) et le jour d'une date",
            "Bilan de la journée, préparation du lendemain",
            "Lire à voix haute les e-mails Gmail importants (lecture seule, si un compte est relié)",
            "Fonctionner sans internet pour l'agenda, les tâches, les rappels et l'aide fixe",
        )

    fun requete(
        question: String,
        categories: List<String>,
        version: String,
    ): String =
        buildString {
            append("""{"question":""").append(chaine(question.take(QUESTION_MAX)))
            append(""","langue":"fr","version":""").append(chaine(version))
            append(""","fonctions":""").append(liste(FONCTIONS))
            append(""","categories":""").append(liste(categories))
            append('}')
        }

    /** Lit `{"texte":"…"}` ; `null` si la réponse est vide ou mal formée. */
    fun lire(json: String): String? {
        val m = TEXTE.find(json) ?: return null
        val brut = m.groupValues[1]
        val texte =
            ECHAPPES
                .replace(brut) {
                    when (val c = it.value[1]) {
                        'n' -> "\n"
                        't' -> " "
                        'u' ->
                            it.value
                                .substring(2)
                                .toInt(HEXA)
                                .toChar()
                                .toString()
                        else -> c.toString()
                    }
                }.trim()
        return texte.ifEmpty { null }
    }

    private const val HEXA = 16
    private val TEXTE = Regex(""""texte"\s*:\s*"((?:[^"\\]|\\.)*)"""")
    private val ECHAPPES = Regex("""\\u[0-9a-fA-F]{4}|\\.""")

    private fun liste(l: List<String>) = l.joinToString(",", "[", "]") { chaine(it) }

    private fun chaine(s: String): String =
        buildString {
            append('"')
            for (c in s) {
                when {
                    c == '"' -> append("\\\"")
                    c == '\\' -> append("\\\\")
                    c < ' ' -> append(' ')
                    else -> append(c)
                }
            }
            append('"')
        }
}
