package app.brasdroit.domain.planning

import java.time.LocalDate
import java.time.chrono.HijrahDate

/**
 * Un jour férié ou une fête. [prevue] est vraie quand la date vient d'un calcul du calendrier de l'Hégire : au Sénégal
 * elle est fixée par l'observation de la lune et peut différer d'un jour. [motsCles] servent à ne pas doubler un jour
 * déjà présent dans l'agenda du téléphone.
 */
data class Ferie(
    val date: LocalDate,
    val nom: String,
    val ferie: Boolean,
    val prevue: Boolean,
    val motsCles: List<String>,
) {
    /** Le titre affiché dans l'agenda : « Tabaski (férié, date prévue) ». */
    val titre: String
        get() {
            val precisions = listOfNotNull("férié".takeIf { ferie }, "date prévue".takeIf { prevue })
            return if (precisions.isEmpty()) nom else "$nom (${precisions.joinToString(", ")})"
        }
}

/**
 * Jours fériés du Sénégal et fêtes principales, calculés sans réseau. Les dates fixes et celles qui dépendent de
 * Pâques sont exactes. Les fêtes musulmanes sont calculées (calendrier Umm al-Qura) et donc seulement prévues.
 */
object JoursFeries {
    private const val ASCENSION_APRES_PAQUES = 39L
    private const val PENTECOTE_APRES_PAQUES = 50L
    private const val HEGIRE_PAR_AN = 1.0307
    private const val ANNEE_ZERO = 622

    /** Tout ce qui tombe dans l'année civile [annee], trié par date. */
    fun pour(annee: Int): List<Ferie> {
        val paques = paques(annee)
        val fixes =
            listOf(
                Ferie(LocalDate.of(annee, 1, 1), "Nouvel An", true, false, listOf("nouvel an", "new year")),
                Ferie(paques.plusDays(1), "Lundi de Pâques", true, false, listOf("paques", "easter")),
                Ferie(
                    LocalDate.of(annee, 4, 4),
                    "Fête de l'Indépendance",
                    true,
                    false,
                    listOf("independance", "independence"),
                ),
                Ferie(LocalDate.of(annee, 5, 1), "Fête du Travail", true, false, listOf("travail", "labour", "labor")),
                Ferie(paques.plusDays(ASCENSION_APRES_PAQUES), "Ascension", true, false, listOf("ascension")),
                Ferie(
                    paques.plusDays(PENTECOTE_APRES_PAQUES),
                    "Lundi de Pentecôte",
                    true,
                    false,
                    listOf("pentecote", "whit"),
                ),
                Ferie(LocalDate.of(annee, 8, 15), "Assomption", true, false, listOf("assomption", "assumption")),
                Ferie(LocalDate.of(annee, 11, 1), "Toussaint", true, false, listOf("toussaint", "all saints")),
                Ferie(LocalDate.of(annee, 12, 25), "Noël", true, false, listOf("noel", "christmas")),
            )
        return (fixes + musulmanes(annee)).sortedBy { it.date }
    }

    /** Les fêtes de [annee] pour la journée [jour] (vide si rien). */
    fun du(jour: LocalDate): List<Ferie> = pour(jour.year).filter { it.date == jour }

    /** Dimanche de Pâques (calcul grégorien de Meeus, Jones et Butcher). */
    fun paques(annee: Int): LocalDate {
        val a = annee % 19
        val b = annee / 100
        val c = annee % 100
        val d = b / 4
        val e = b % 4
        val f = (b + 8) / 25
        val g = (b - f + 1) / 3
        val h = (19 * a + b - d - g + 15) % 30
        val i = c / 4
        val k = c % 4
        val l = (32 + 2 * e + 2 * i - h - k) % 7
        val m = (a + 11 * h + 22 * l) / 451
        val mois = (h + l - 7 * m + 114) / 31
        val jour = (h + l - 7 * m + 114) % 31 + 1
        return LocalDate.of(annee, mois, jour)
    }

    private fun musulmanes(annee: Int): List<Ferie> {
        val approx = ((annee - ANNEE_ZERO) * HEGIRE_PAR_AN).toInt()
        val modeles =
            listOf(
                Modele(1, 10, "Tamkharit", true, listOf("tamkharit", "tamkarit", "ashoura", "achoura")),
                Modele(2, 18, "Grand Magal de Touba", true, listOf("magal")),
                Modele(3, 12, "Maouloud", true, listOf("maouloud", "gamou", "mawlid", "birthday of the prophet")),
                Modele(9, 1, "Début du Ramadan", false, listOf("ramadan")),
                Modele(9, 27, "Nuit du Destin", false, listOf("destin", "qadr")),
                Modele(10, 1, "Korité", true, listOf("korite", "fitr", "end of ramadan")),
                Modele(12, 10, "Tabaski", true, listOf("tabaski", "adha", "sacrifice")),
            )
        return (approx - 1..approx + 1).flatMap { an ->
            modeles.mapNotNull { m ->
                val date = LocalDate.from(HijrahDate.of(an, m.mois, m.jour))
                Ferie(date, m.nom, m.ferie, true, m.motsCles).takeIf { date.year == annee }
            }
        }
    }

    private class Modele(
        val mois: Int,
        val jour: Int,
        val nom: String,
        val ferie: Boolean,
        val motsCles: List<String>,
    )
}
