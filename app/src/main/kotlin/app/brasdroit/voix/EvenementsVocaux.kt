package app.brasdroit.voix

import app.brasdroit.data.agenda.AgendaEcriture
import app.brasdroit.data.agenda.Destination
import app.brasdroit.domain.voix.Brief
import app.brasdroit.domain.voix.Commande
import app.brasdroit.domain.voix.Confirmation
import app.brasdroit.domain.voix.EcheanceDite
import app.brasdroit.domain.voix.Frequence
import app.brasdroit.domain.voix.ReponsesAgenda
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Crée les rendez-vous dits à voix haute. Ils restent sur le téléphone, dans l'agenda de CO-PILOTE. */
@Singleton
class EvenementsVocaux
    @Inject
    constructor(
        private val agenda: AgendaEcriture,
    ) {
        suspend fun creer(
            c: Commande.AjouterEvenement,
            ctx: ContexteVocal,
        ): String {
            val debut =
                premierDebut(c, ctx)
                    ?: return "Je n'ai pas compris quand placer ${c.titre}."
            val duree = c.dureeMinutes ?: DUREE_DEFAUT
            val fin = debut.plus(Duration.ofMinutes(duree.toLong()))
            val destination =
                agenda.creer(c.titre, debut, fin, c.lieu, c.rappelMinutes, ctx.zone, ctx.maintenant, c.repetition)
            val jour = debut.atZone(ctx.zone).toLocalDate()
            val aujourdhui = ctx.maintenant.atZone(ctx.zone).toLocalDate()
            val serie = c.repetition
            val quand =
                if (serie != null) "${serie.dit()}, dès ${jourDit(jour, aujourdhui)}" else jourDit(jour, aujourdhui)
            val avance = c.rappelMinutes
            val rappel =
                when {
                    avance == null -> ""
                    avance == 0 -> ", rappel à l'heure"
                    else -> ", rappel ${Brief.dureeParlee(avance.toLong())} avant"
                }
            val ou =
                when (destination) {
                    Destination.GOOGLE_AGENDA -> " Il est dans Google Agenda."
                    Destination.AGENDA_TELEPHONE -> " Il est dans l'agenda du téléphone."
                    Destination.CO_PILOTE -> SEULEMENT_ICI
                }
            return "Événement ajouté : ${c.titre}, $quand à ${Confirmation.heureDite(c.heure)}, " +
                "${Brief.dureeParlee(duree.toLong())}${c.lieu?.let { ", $it" }.orEmpty()}$rappel.$ou" +
                ReponsesAgenda.alerteFerie(jour)
        }

        /** Début du premier rendez-vous ; pour « tous les mardis », le prochain mardi dont l'heure n'est pas passée. */
        private fun premierDebut(
            c: Commande.AjouterEvenement,
            ctx: ContexteVocal,
        ): Instant? {
            val jours =
                c.repetition
                    ?.takeIf { it.frequence == Frequence.SEMAINE }
                    ?.jours
                    .orEmpty()
            val sansJourDit = c.jour == EcheanceDite.AUCUNE && c.date == null && c.dateDite == null
            if (jours.isEmpty() || !sansJourDit) {
                return instantDit(c.jour, c.date, c.heure, ctx.maintenant, ctx.zone, c.dateDite)
            }
            val aujourdhui = ctx.maintenant.atZone(ctx.zone).toLocalDate()
            return (0L..JOURS_DE_RECHERCHE)
                .map { aujourdhui.plusDays(it) }
                .filter { it.dayOfWeek in jours }
                .map { it.atTime(c.heure).atZone(ctx.zone).toInstant() }
                .firstOrNull { it.isAfter(ctx.maintenant) }
        }

        private fun jourDit(
            jour: LocalDate,
            aujourdhui: LocalDate,
        ): String =
            when (jour) {
                aujourdhui -> "aujourd'hui"
                aujourdhui.plusDays(1) -> EcheanceDite.DEMAIN.libelle
                else -> "le " + jour.format(FORMAT_JOUR)
            }

        private companion object {
            const val JOURS_DE_RECHERCHE = 7L
            val FORMAT_JOUR: DateTimeFormatter = DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)
            const val DUREE_DEFAUT = 60
            const val SEULEMENT_ICI =
                " Il reste dans CO-PILOTE : autorisez l'écriture de l'agenda (écran Aujourd'hui) pour l'envoyer dans Google Agenda."
        }
    }
