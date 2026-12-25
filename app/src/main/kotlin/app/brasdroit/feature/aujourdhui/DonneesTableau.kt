package app.brasdroit.feature.aujourdhui

import app.brasdroit.domain.planning.Phrases
import app.brasdroit.domain.rappels.Rappels
import app.brasdroit.domain.rappels.SansHeure
import app.brasdroit.domain.reglages.Reglages
import java.time.Duration
import java.time.ZoneId

private const val IMPORTANCE_URGENTE = 4
private const val RAPPELS_MONTRES = 8

/** Les quatre chiffres d'Aujourd'hui et la liste que chacun ouvre. */
fun chiffresDuJour(
    e: EtatAujourdhui,
    zone: ZoneId,
): List<Chiffre> {
    val rdv = e.plan.evenements.filter { !it.toutLaJournee }
    val urgentes = e.taches.filter { it.importance >= IMPORTANCE_URGENTE }
    val libres = e.plan.creneauxLibres.filter { it.fin.isAfter(e.maintenant) }
    val minutesLibres = libres.sumOf { Duration.between(maxOf(it.debut, e.maintenant), it.fin).toMinutes() }
    return listOf(
        Chiffre(
            "${rdv.size}",
            "rendez-vous",
            false,
            "Rendez-vous du jour",
            rdv.map { "${Phrases.heure(it.debut, zone)}  ${it.titre}" },
        ),
        Chiffre("${e.taches.size}", "tâches", false, "Tâches à faire", e.taches.map { it.titre }),
        Chiffre("${urgentes.size}", "urgentes", urgentes.isNotEmpty(), "Tâches urgentes", urgentes.map { it.titre }),
        Chiffre(
            dureeCourte(Duration.ofMinutes(minutesLibres)),
            "libre",
            false,
            "Créneaux libres",
            libres.map { "${Phrases.heure(maxOf(it.debut, e.maintenant), zone)} – ${Phrases.heure(it.fin, zone)}" },
        ),
    )
}

/** Ce que la cloche montre : les prochains rappels, calculés comme le fait le programmateur. */
fun prochainsRappels(
    e: EtatAujourdhui,
    zone: ZoneId,
    reglages: Reglages,
): List<String> =
    Rappels
        .prochains(
            e.maintenant,
            zone,
            e.plan.evenements,
            SansHeure.prochains(e.maintenant, zone, e.taches, e.plan.evenements, reglages.regleRelances()),
            reglages.horaires(),
            e.taches,
        ).take(RAPPELS_MONTRES)
        .map { "${Phrases.heure(it.quand, zone)}  ${it.titre}" }
