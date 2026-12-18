package app.brasdroit.domain.planning

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

internal val DAKAR: ZoneId = ZoneId.of("Africa/Dakar")
internal val PARIS: ZoneId = ZoneId.of("Europe/Paris")

/** Un lundi, en hiver : Dakar est en UTC+0, Paris en UTC+1. */
internal val JOUR: LocalDate = LocalDate.of(2026, 12, 21)
internal val PARAMS = Parametres()

internal fun h(
    heure: Int,
    minute: Int = 0,
    date: LocalDate = JOUR,
    zone: ZoneId = DAKAR,
): Instant = date.atTime(heure, minute).atZone(zone).toInstant()

/** Avant le début de la journée de travail : aucun rognage du premier créneau. */
internal val MAINTENANT: Instant = h(6)

@Suppress("LongParameterList")
internal fun tache(
    id: Long,
    duree: Int = 30,
    importance: Int = 3,
    categorie: String = "Personnel",
    energie: Energie = Energie.MOYENNE,
    echeance: Instant? = null,
    dependDe: Set<Long> = emptySet(),
    faite: Boolean = false,
    creeLe: Instant = h(8, date = JOUR.minusDays(1)),
): Tache = Tache(id, "Tâche $id", categorie, duree, importance, creeLe, energie, echeance, dependDe, faite)

/** Tâche à faire aujourd'hui avant 18 h. */
internal fun dueAujourdhui(
    id: Long,
    duree: Int = 30,
    importance: Int = 3,
    categorie: String = "Personnel",
    energie: Energie = Energie.MOYENNE,
): Tache = tache(id, duree, importance, categorie, energie, echeance = h(18))

internal fun evt(
    id: Long,
    debut: Instant,
    fin: Instant,
    toutLaJournee: Boolean = false,
    serieId: Long? = null,
): Evenement = Evenement(id, "Événement $id", debut, fin, toutLaJournee, serieId)

internal fun chevauche(
    a: Creneau,
    b: Creneau,
): Boolean = a.debut < b.fin && b.debut < a.fin
