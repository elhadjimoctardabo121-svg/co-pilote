package app.brasdroit.domain.voix

import java.time.LocalTime

/** Tout ce qu'une phrase d'ajout peut préciser en plus de son titre. */
internal data class Lecture(
    val titre: String,
    val echeance: EcheanceDite,
    val heure: LocalTime?,
    val dureeMinutes: Int?,
    val importance: Int?,
    val categorie: String?,
    val rappelMinutes: Int?,
    val lieu: String?,
    /** Une date précise dite (« le 12 janvier ») ; elle prime sur [echeance]. */
    val date: DateDite? = null,
    /** Un délai dit (« dans 2 heures »), en minutes à partir de maintenant. */
    val dansMinutes: Int? = null,
    val repetition: Repetition? = null,
)

/**
 * Repère dans une phrase dite l'heure, la durée, le jour, la date, la répétition, l'urgence, la catégorie, le rappel
 * et le lieu, et les retire du titre. Le titre garde les accents et la casse dits : seul le repérage se fait sur le
 * texte aplati.
 */
internal object Details {
    private val ESPACES = Regex("""\s+""")
    private val POUR = Regex("""^pour\s+|\s+pour$""")
    private val PENDANTS =
        Regex("""(?i)(?:\s+(?:à|a|de|du|le|la|les|au|aux|et|pour|avant|après|apres|ce|cet|cette|en|vers))+$""")
    private val DEBUT_PENDANT = Regex("""(?i)^(?:de|d['’]|que|qu['’])\s*""")
    private val CATEGORIE_DITE = Regex("""\b(?:dans (?:la )?)?categorie\s+([a-z]+)\b""")
    private val IMPORTANCES =
        listOf(
            Regex("""\b(?:peu important|secondaire|sans urgence|quand j ai le temps)\b""") to 2,
            Regex("""\bimportance\s+(?:basse|faible|minime)\b""") to 2,
            Regex("""\bimportance\s+(?:moyenne|normale)\b""") to 3,
            Regex("""\bimportance\s+(?:haute|elevee|forte|maximale|maximum|critique)\b""") to 5,
            Regex("""\b(?:tres important|tres urgente?|urgente?|critique|prioritaire)\b""") to 5,
            Regex("""\bimportante?\b""") to 4,
        )
    private const val AVANT = """(?:(?:avant|pour|d ici|au plus tard)\s+)?(?:le\s+)?"""

    /** Du plus précis au moins précis : « après demain » doit être vu avant « demain ». */
    private val DATES =
        listOf(
            Regex("""\b${AVANT}apres demain\b""") to EcheanceDite.APRES_DEMAIN,
            Regex("""\b${AVANT}demain\b""") to EcheanceDite.DEMAIN,
            Regex("""\b(?:aujourd hui|ce matin|ce soir|cet apres midi)\b""") to EcheanceDite.AUJOURDHUI,
        ) +
            EcheanceDite.entries
                .filter { it.estJourDeSemaine }
                .map { Regex("""\b$AVANT${it.libelle}(?: prochain)?\b""") to it }

    fun jourDit(texte: String): EcheanceDite? =
        DATES.firstNotNullOfOrNull { (motif, quand) -> if (motif.containsMatchIn(texte)) quand else null }

    /** Les marques posées sur la phrase : ce qui est reconnu est effacé du titre et du texte aplati. */
    private class Masque(
        brut: String,
        plat: String,
    ) {
        private val titre = brut.toCharArray()
        private val vu = plat.toCharArray()

        fun effacer(r: IntRange) =
            r.forEach {
                titre[it] = ' '
                vu[it] = ' '
            }

        fun texte() = String(vu)

        fun titre(plage: IntRange) = String(titre).substring(plage)
    }

    private data class Temps(
        val heure: LocalTime?,
        val duree: Int?,
        val rappel: Int?,
        val repetition: Repetition?,
        val delai: DelaiTrouve?,
    )

    /** L'heure, la durée, le rappel, la répétition et le délai (« dans 2 heures »). */
    private fun temps(
        m: Masque,
        debut: Int,
    ): Temps {
        val horaire = Horaires.plage(m.texte(), debut)?.also { m.effacer(it.third) }
        val duree =
            Durees.duree(m.texte(), debut, m::effacer) ?: horaire?.second?.let { Durees.entre(horaire.first, it) }
        val rappel = Durees.rappel(m.texte(), debut, m::effacer)
        val repetition = Repetitions.lire(m.texte(), debut, m::effacer)
        val delai = DatesDites.delai(m.texte(), debut)?.also { m.effacer(it.plage) }
        val heure = horaire?.first ?: Horaires.heure(m.texte(), debut)?.also { m.effacer(it.second) }?.first
        return Temps(heure, duree, rappel, repetition, delai)
    }

    /** Lit la partie [plage] de [brut] ([plat] est son aplatissement, de même longueur). */
    fun lire(
        brut: String,
        plat: String,
        plage: IntRange,
    ): Lecture {
        val m = Masque(brut, plat)
        val debut = plage.first
        val t = temps(m, debut)
        val date = DatesDites.trouver(m.texte(), debut)?.also { m.effacer(it.plage) }
        val jour =
            DATES
                .firstNotNullOfOrNull { (r, q) -> r.find(m.texte(), debut)?.let { it to q } }
                ?.also { m.effacer(it.first.range) }
        val heure = t.heure ?: Horaires.moment(m.texte(), debut)?.also { m.effacer(it.second) }?.first
        val importance = importance(m.texte(), debut, m::effacer)
        val categorie = categorie(m.texte(), debut, m::effacer)
        val lieu = Lieux.lire(brut, plat, debut)?.also { m.effacer(it.second) }?.first
        val titre = nettoyer(m.titre(plage), t.delai != null)
        return Lecture(
            titre,
            jour?.second ?: EcheanceDite.AUCUNE,
            heure,
            t.duree,
            importance,
            categorie,
            t.rappel,
            lieu,
            date?.date,
            t.delai?.minutes,
            t.repetition,
        )
    }

    private fun nettoyer(
        brut: String,
        apresDelai: Boolean,
    ): String {
        val net =
            brut
                .replace(ESPACES, " ")
                .trim()
                .replace(POUR, "")
                .trim()
                .replace(PENDANTS, "")
        return (if (apresDelai) net.replace(DEBUT_PENDANT, "") else net).trim()
    }

    private fun importance(
        plat: String,
        depuis: Int,
        effacer: (IntRange) -> Unit,
    ): Int? =
        IMPORTANCES.firstNotNullOfOrNull { (motif, valeur) ->
            motif.find(plat, depuis)?.let {
                effacer(it.range)
                valeur
            }
        }

    private fun categorie(
        plat: String,
        depuis: Int,
        effacer: (IntRange) -> Unit,
    ): String? =
        CATEGORIE_DITE.find(plat, depuis)?.let { m ->
            Domaines.categorieNommee(m.groupValues[1])?.also { effacer(m.range) }
        }
}
