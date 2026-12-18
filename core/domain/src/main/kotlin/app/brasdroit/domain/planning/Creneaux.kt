package app.brasdroit.domain.planning

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Calcul des créneaux libres d'une journée : fenêtre de travail moins événements et plages protégées. */
object Creneaux {
    private const val PAS_ARRONDI_SECONDES = 300L

    /** Fenêtre de planification du [date], de l'heure de début à l'heure de fin des paramètres. */
    fun fenetre(
        date: LocalDate,
        p: Parametres,
    ): Creneau =
        Creneau(
            date.atTime(p.debutJournee).atZone(p.zone).toInstant(),
            date.atTime(p.finJournee).atZone(p.zone).toInstant(),
        )

    /** Journée civile entière, de minuit à minuit (heure locale). */
    fun jourComplet(
        date: LocalDate,
        zone: ZoneId,
    ): Creneau =
        Creneau(
            date.atStartOfDay(zone).toInstant(),
            date.plusDays(1).atStartOfDay(zone).toInstant(),
        )

    /** Événements qui touchent la journée civile (avec heure précise, hors « toute la journée »). */
    fun evenementsHoraires(
        date: LocalDate,
        evenements: List<Evenement>,
        zone: ZoneId,
    ): List<Evenement> {
        val jour = jourComplet(date, zone)
        return evenements
            .filter { !it.toutLaJournee && it.debut < jour.fin && it.fin > jour.debut }
            .sortedWith(compareBy({ it.debut }, { it.id }))
    }

    fun evenementsToutLaJournee(
        date: LocalDate,
        evenements: List<Evenement>,
        zone: ZoneId,
    ): List<Evenement> {
        val jour = jourComplet(date, zone)
        return evenements
            .filter { it.toutLaJournee && it.debut < jour.fin && it.fin > jour.debut }
            .sortedWith(compareBy({ it.debut }, { it.id }))
    }

    /** Paires d'événements horaires qui se chevauchent (le plus petit identifiant d'abord). */
    fun conflits(
        date: LocalDate,
        evenements: List<Evenement>,
        zone: ZoneId,
    ): List<Pair<Evenement, Evenement>> {
        val horaires = evenementsHoraires(date, evenements, zone)
        val resultat = mutableListOf<Pair<Evenement, Evenement>>()
        for (i in horaires.indices) {
            for (j in i + 1 until horaires.size) {
                val a = horaires[i]
                val b = horaires[j]
                if (a.debut < b.fin && b.debut < a.fin) {
                    resultat += if (a.id <= b.id) a to b else b to a
                }
            }
        }
        return resultat
    }

    /** Plages occupées dans la fenêtre : événements et plages protégées, fusionnées. */
    fun occupes(
        date: LocalDate,
        evenements: List<Evenement>,
        p: Parametres,
    ): List<Creneau> {
        val fenetre = fenetre(date, p)
        val bruts =
            evenementsHoraires(date, evenements, p.zone).map { Creneau(it.debut, it.fin) } +
                p.plagesProtegees.flatMap { instances(date, it, p.zone) }
        val rognes =
            bruts
                .filter { it.debut < fenetre.fin && it.fin > fenetre.debut }
                .map { Creneau(maxOf(it.debut, fenetre.debut), minOf(it.fin, fenetre.fin)) }
        return fusionner(rognes)
    }

    /**
     * Créneaux libres du [date]. Si [apres] est donné (journée en cours), rien n'est proposé
     * avant cet instant, arrondi aux 5 minutes supérieures.
     */
    fun libres(
        date: LocalDate,
        evenements: List<Evenement>,
        p: Parametres,
        apres: Instant? = null,
    ): List<Creneau> {
        val fenetre = fenetre(date, p)
        var curseur = fenetre.debut
        if (apres != null) curseur = maxOf(curseur, arrondirAuDessus(apres))
        if (curseur >= fenetre.fin) return emptyList()

        val libres = mutableListOf<Creneau>()
        for (occupe in occupes(date, evenements, p)) {
            if (occupe.fin <= curseur) continue
            if (occupe.debut > curseur) libres += Creneau(curseur, occupe.debut)
            curseur = maxOf(curseur, occupe.fin)
        }
        if (curseur < fenetre.fin) libres += Creneau(curseur, fenetre.fin)
        return libres.filter { it.minutes >= p.dureeMinimaleCreneauMin }
    }

    private fun instances(
        date: LocalDate,
        plage: PlageProtegee,
        zone: ZoneId,
    ): List<Creneau> {
        val debut = date.atTime(plage.debut).atZone(zone).toInstant()
        val fin = date.atTime(plage.fin).atZone(zone).toInstant()
        return if (plage.debut < plage.fin) {
            listOf(Creneau(debut, fin))
        } else {
            listOf(
                Creneau(date.atStartOfDay(zone).toInstant(), fin),
                Creneau(debut, date.plusDays(1).atStartOfDay(zone).toInstant()),
            )
        }
    }

    private fun fusionner(plages: List<Creneau>): List<Creneau> {
        val triees = plages.sortedBy { it.debut }
        val fusion = mutableListOf<Creneau>()
        for (plage in triees) {
            val derniere = fusion.lastOrNull()
            if (derniere != null && plage.debut <= derniere.fin) {
                fusion[fusion.lastIndex] = Creneau(derniere.debut, maxOf(derniere.fin, plage.fin))
            } else {
                fusion += plage
            }
        }
        return fusion
    }

    private fun arrondirAuDessus(instant: Instant): Instant {
        val secondes = instant.epochSecond + if (instant.nano > 0) 1 else 0
        val arrondi = (secondes + PAS_ARRONDI_SECONDES - 1) / PAS_ARRONDI_SECONDES * PAS_ARRONDI_SECONDES
        return Instant.ofEpochSecond(arrondi)
    }
}
