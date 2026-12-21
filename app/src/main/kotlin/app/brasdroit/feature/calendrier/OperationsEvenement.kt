package app.brasdroit.feature.calendrier

import app.brasdroit.data.agenda.AgendaEdition
import app.brasdroit.data.agenda.EvenementLocalRepository
import app.brasdroit.data.agenda.Modifiable
import app.brasdroit.domain.planning.Evenement
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.temporal.ChronoUnit
import javax.inject.Inject
import javax.inject.Singleton

/** Ce qui défait une opération ; `null` : l'opération n'a pas eu lieu. */
typealias Defaire = (suspend () -> Unit)?

/** Les opérations sur un rendez-vous ; chacune renvoie de quoi l'annuler. */
@Singleton
class OperationsEvenement
    @Inject
    constructor(
        private val edition: AgendaEdition,
        private val locaux: EvenementLocalRepository,
    ) {
        suspend fun modifierLocal(
            ev: Evenement,
            titre: String,
            debut: Instant,
            fin: Instant,
        ): Defaire {
            val avant = locaux.lire(ev.id) ?: return null
            locaux.remplacer(avant.copy(titre = titre, debutMs = debut.toEpochMilli(), finMs = fin.toEpochMilli()))
            return { locaux.remplacer(avant) }
        }

        suspend fun supprimerLocal(ev: Evenement): Defaire {
            val avant = locaux.lire(ev.id) ?: return null
            locaux.supprimer(ev.id)
            return { locaux.remplacer(avant) }
        }

        /** Une seule occurrence d'une série : une exception, que l'annulation efface. */
        suspend fun occurrence(
            ev: Evenement,
            titre: String,
            debut: Instant,
            fin: Instant,
            origineMs: Long,
        ): Defaire {
            val serie = ev.serieId ?: return null
            val id = edition.modifierOccurrence(serie, origineMs, titre, debut.toEpochMilli(), fin.toEpochMilli())
            return id?.let { { edition.effacerException(it) } }
        }

        suspend fun supprimerOccurrence(
            ev: Evenement,
            origineMs: Long,
        ): Defaire {
            val serie = ev.serieId ?: return null
            val id = edition.supprimerOccurrence(serie, origineMs) ?: return null
            return { edition.effacerException(id) }
        }

        /** La série entière (ou un rendez-vous simple) : décalée du même écart que l'occurrence touchée. */
        suspend fun serie(
            ev: Evenement,
            titre: String,
            debut: Instant,
            fin: Instant,
            depart: Instant,
        ): Defaire {
            val serie = ev.serieId ?: return null
            val avant = edition.instantane(serie) ?: return null
            val ok =
                edition.modifierTout(
                    avant,
                    serie,
                    titre,
                    Duration.between(depart, debut),
                    Duration.between(debut, fin),
                )
            return if (ok) ({ edition.restaurer(serie, avant) }) else null
        }

        suspend fun supprimerSerie(ev: Evenement): Defaire {
            val serie = ev.serieId ?: return null
            val avant = edition.instantane(serie) ?: return null
            return if (edition.supprimerTout(serie)) ({ edition.recreer(avant) }) else null
        }
    }

/** Calculs de dates de l'édition, sans accès aux données. */
class CalculsEdition(
    private val zone: ZoneId,
) {
    /** Début et fin saisis ; une journée entière reste en UTC, de minuit à minuit, comme Android la range. */
    fun bornes(
        ev: Evenement,
        s: Saisie,
    ): Pair<Instant, Instant>? {
        if (ev.toutLaJournee) {
            val jours = ChronoUnit.DAYS.between(ev.debut.atZone(zone).toLocalDate(), ev.fin.atZone(zone).toLocalDate())
            val debut = s.date.atStartOfDay(ZoneOffset.UTC).toInstant()
            return debut to debut.plus(Duration.ofDays(jours.coerceAtLeast(1)))
        }
        val debut =
            s.date
                .atTime(s.debut ?: return null)
                .atZone(zone)
                .toInstant()
        val fin =
            s.date
                .atTime(s.fin ?: return null)
                .atZone(zone)
                .toInstant()
        return if (fin.isAfter(debut)) debut to fin else null
    }

    /** Début de l'occurrence tel qu'Android le connaît (minuit UTC pour une journée entière). */
    fun depart(ev: Evenement): Instant =
        if (ev.toutLaJournee) {
            ev.debut
                .atZone(zone)
                .toLocalDate()
                .atStartOfDay(ZoneOffset.UTC)
                .toInstant()
        } else {
            ev.debut
        }

    fun origine(ev: Evenement): Long = depart(ev).toEpochMilli()

    fun telephone(
        ev: Evenement,
        etat: Modifiable,
    ): EnEdition =
        when (etat) {
            Modifiable.OUI -> EnEdition(ev, local = false, repetitif = false)
            Modifiable.REPETITIF -> EnEdition(ev, local = false, repetitif = true)
            Modifiable.LECTURE_SEULE -> EnEdition(ev, false, false, LECTURE_SEULE)
            Modifiable.SANS_AUTORISATION -> EnEdition(ev, false, false, SANS_DROIT)
            Modifiable.ABSENT -> EnEdition(ev, false, false, "Ce rendez-vous n'existe plus dans l'agenda.")
        }

    companion object {
        const val FERIE = "Jour férié calculé par CO-PILOTE : il ne se modifie pas."
        const val LECTURE_SEULE = "Cet agenda est en lecture seule : modifiez-le depuis son application."
        const val SANS_DROIT = "Autorisez d'abord l'écriture dans l'agenda (écran Aujourd'hui)."
    }
}
