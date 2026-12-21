package app.brasdroit.domain.voix

import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Tache
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Horaires de la journée de travail, pour chercher des créneaux libres. */
data class Journee(
    val debut: LocalTime,
    val fin: LocalTime,
)

/** Réponses sur l'agenda d'une période : liste, créneaux, charge, heures, recherche. Rien n'est inventé. */
object ReponsesPeriodes {
    private const val MAX_LIGNES = 8
    private const val MAX_CRENEAUX = 3
    private const val HEURES_LEGERE = 3.0
    private const val HEURES_CHARGEE = 6.0
    private const val MINUTES_PAR_HEURE = 60.0
    private val MIDI = LocalTime.NOON
    private val SOIR = LocalTime.of(18, 0)

    private fun horaires(evenements: List<Evenement>) = evenements.filter { !it.toutLaJournee }.sortedBy { it.debut }

    private fun h(
        instant: Instant,
        zone: ZoneId,
    ) = Confirmation.heureDite(instant.atZone(zone).toLocalTime())

    /** « Cette semaine, 6 rendez-vous : lundi 21 : 9 h Budget, 14 h RH ; mardi 22 : … » */
    fun agenda(
        libelle: String,
        evenements: List<Evenement>,
        zone: ZoneId,
    ): String {
        val liste = horaires(evenements)
        if (liste.isEmpty()) return "Rien dans l'agenda $libelle.".replace("  ", " ")
        val parJour =
            liste
                .take(
                    MAX_LIGNES,
                ).groupBy { it.debut.atZone(zone).toLocalDate() }
                .entries
                .joinToString(" ; ") { (jour, dans) ->
                    "${ReponsesAgenda.jourDit(jour)} : " +
                        dans.joinToString(", ") { "${h(it.debut, zone)} ${it.titre}" }
                }
        val reste = liste.size - MAX_LIGNES
        val suite = if (reste > 0) " Et $reste autres." else ""
        val nb = if (liste.size > 1) "${liste.size} rendez-vous" else "1 rendez-vous"
        return "${libelle.replaceFirstChar { it.uppercase() }}, $nb : $parJour.$suite"
    }

    /** Les premiers créneaux libres d'au moins [duree] minutes, dans [jours], entre les horaires de [journee]. */
    fun creneaux(
        duree: Int,
        jours: List<LocalDate>,
        evenements: List<Evenement>,
        journee: Journee,
        partie: PartieJour?,
        maintenant: Instant,
        zone: ZoneId,
    ): String {
        val (de, a) = bornes(journee, partie)
        val trouves =
            jours
                .asSequence()
                .flatMap { jour ->
                    val debut = maxOf(jour.atTime(de).atZone(zone).toInstant(), maintenant)
                    val fin = jour.atTime(a).atZone(zone).toInstant()
                    libres(debut, fin, horaires(evenements)).filter {
                        Duration.between(it.first, it.second).toMinutes() >=
                            duree
                    }
                }.take(MAX_CRENEAUX)
                .toList()
        val combien =
            if (duree % MINUTES_PAR_HEURE.toInt() ==
                0
            ) {
                "de ${duree / MINUTES_PAR_HEURE.toInt()} h"
            } else {
                "de $duree minutes"
            }
        if (trouves.isEmpty()) return "Je ne trouve pas de créneau libre $combien sur cette période, dans vos horaires."
        val dits =
            trouves.joinToString(" ; ") { (d, f) ->
                "${ReponsesAgenda.jourDit(d.atZone(zone).toLocalDate())} de ${h(d, zone)} à ${h(f, zone)}"
            }
        return "Créneaux libres $combien : $dits."
    }

    private fun bornes(
        journee: Journee,
        partie: PartieJour?,
    ): Pair<LocalTime, LocalTime> =
        when (partie) {
            null -> journee.debut to journee.fin
            PartieJour.MATIN -> journee.debut to minOf(MIDI, journee.fin)
            PartieJour.APRES_MIDI -> maxOf(MIDI, journee.debut) to minOf(SOIR, journee.fin)
            PartieJour.SOIR -> maxOf(SOIR, journee.debut) to journee.fin
        }

    /** Les trous entre [debut] et [fin] une fois les rendez-vous retirés. */
    private fun libres(
        debut: Instant,
        fin: Instant,
        pris: List<Evenement>,
    ): List<Pair<Instant, Instant>> {
        val trous = mutableListOf<Pair<Instant, Instant>>()
        var curseur = debut
        pris.filter { it.fin > debut && it.debut < fin }.forEach { e ->
            if (e.debut > curseur) trous += curseur to minOf(e.debut, fin)
            if (e.fin > curseur) curseur = e.fin
        }
        if (curseur < fin) trous += curseur to fin
        return trous
    }

    /** « Demain, vous commencez à 8 h avec Surveillance. » */
    fun premierDernier(
        premier: Boolean,
        libelle: String,
        evenements: List<Evenement>,
        zone: ZoneId,
    ): String {
        val liste = horaires(evenements)
        val e =
            (if (premier) liste.firstOrNull() else liste.maxByOrNull { it.fin })
                ?: return "Rien dans l'agenda $libelle."
        val debut = libelle.replaceFirstChar { it.uppercase() }
        return if (premier) {
            "$debut, vous commencez à ${h(e.debut, zone)} avec ${e.titre}."
        } else {
            "$debut, vous finissez à ${h(e.fin, zone)}, après ${e.titre}."
        }
    }

    /** Heures de rendez-vous par jour, jour le plus chargé et verdict. */
    fun charge(
        libelle: String,
        jours: List<LocalDate>,
        evenements: List<Evenement>,
        zone: ZoneId,
    ): String {
        val parJour =
            jours.associateWith { jour ->
                horaires(evenements)
                    .filter {
                        it.debut.atZone(zone).toLocalDate() == jour
                    }.sumOf { Duration.between(it.debut, it.fin).toMinutes() } /
                    MINUTES_PAR_HEURE
            }
        val total = parJour.values.sum()
        if (total == 0.0) return "Rien dans l'agenda $libelle : c'est léger."
        val (pic, heures) = parJour.maxBy { it.value }
        val moyenne = total / parJour.count { it.value > 0 }
        val verdict =
            when {
                moyenne < HEURES_LEGERE -> "plutôt légère"
                moyenne < HEURES_CHARGEE -> "normale"
                else -> "chargée"
            }
        val jour =
            if (jours.size >
                1
            ) {
                " Le jour le plus chargé : ${ReponsesAgenda.jourDit(pic)}, ${heuresDites(heures)}."
            } else {
                ""
            }
        return "${libelle.replaceFirstChar { it.uppercase() }} : ${heuresDites(
            total,
        )} de rendez-vous, charge $verdict.$jour"
    }

    /** « 6 h de cours cette semaine, en 4 séances. » */
    fun heuresDe(
        nom: String,
        libelle: String,
        evenements: List<Evenement>,
    ): String {
        val cle = AnalyseurCommande.normaliser(nom).removeSuffix("s")
        val voulus = horaires(evenements).filter { AnalyseurCommande.normaliser(it.titre).contains(cle) }
        if (voulus.isEmpty()) return "Aucun « $nom » $libelle dans les titres de l'agenda."
        val total = voulus.sumOf { Duration.between(it.debut, it.fin).toMinutes() } / MINUTES_PAR_HEURE
        return "${heuresDites(total)} de $nom $libelle, en ${voulus.size} fois."
    }

    /** La prochaine occurrence d'un rendez-vous nommé, et la suivante s'il y en a une. */
    fun chercher(
        mots: String,
        trouves: List<Evenement>,
        zone: ZoneId,
    ): String {
        val liste = horaires(trouves)
        val e = liste.firstOrNull() ?: return "Je ne trouve pas « $mots » dans l'agenda des deux prochains mois."
        val quand = "${ReponsesAgenda.jourDit(e.debut.atZone(zone).toLocalDate())} à ${h(e.debut, zone)}"
        val suivant =
            liste
                .getOrNull(1)
                ?.let {
                    " Puis le ${ReponsesAgenda.jourDit(it.debut.atZone(zone).toLocalDate())}."
                }.orEmpty()
        return "${e.titre} : $quand.$suivant"
    }

    fun heuresDites(heures: Double): String {
        val minutes = (heures * MINUTES_PAR_HEURE).toLong()
        return Brief.dureeParlee(minutes)
    }
}

/** Réponses sur les tâches choisies (urgentes, d'un jour, d'une période, d'une catégorie). */
object ReponsesTaches {
    private const val MAX_DITES = 5
    private const val URGENCE = 4

    fun choisies(
        q: TachesChoisies,
        taches: List<Tache>,
        maintenant: Instant,
        zone: ZoneId,
    ): String {
        val aujourdhui = maintenant.atZone(zone).toLocalDate()
        val jour = q.jour.date(aujourdhui)
        val voulues =
            taches
                .filter { garder(q, it, jour, maintenant, zone) }
                .sortedWith(compareBy<Tache> { it.echeance ?: Instant.MAX }.thenByDescending { it.importance })
        val quoi =
            when {
                q.urgentes -> if (voulues.size > 1) "urgentes" else "urgente"
                jour != null -> "pour ${q.jour.libelle}"
                q.periode != null -> q.periode.libelle
                else -> "dans « ${q.categorie} »"
            }
        if (voulues.isEmpty()) return "Aucune tâche $quoi."
        val dites = voulues.take(MAX_DITES).joinToString(", ") { it.titre }
        val reste = if (voulues.size > MAX_DITES) " Et ${voulues.size - MAX_DITES} autres." else ""
        val nb = if (voulues.size > 1) "${voulues.size} tâches" else "1 tâche"
        return "$nb $quoi : $dites.$reste"
    }

    private fun garder(
        q: TachesChoisies,
        t: Tache,
        jour: LocalDate?,
        maintenant: Instant,
        zone: ZoneId,
    ): Boolean {
        val date = t.echeance?.atZone(zone)?.toLocalDate()
        val bornes = q.periode?.bornes(maintenant.atZone(zone).toLocalDate())
        return when {
            q.urgentes -> t.importance >= URGENCE || t.echeance?.isBefore(maintenant) == true
            jour != null -> date == jour
            bornes != null -> date != null && !date.isBefore(bornes.first) && date.isBefore(bornes.second)
            else -> AnalyseurCommande.normaliser(t.categorie).contains(q.categorie.orEmpty())
        }
    }
}

/** Réponses de calendrier pur : la date du jour, le jour d'une date, un compte de jours. */
object ReponsesDates {
    private val COMPLETE = DateTimeFormatter.ofPattern("EEEE d MMMM yyyy", Locale.FRENCH)

    fun quelleDate(
        q: QuelleDate,
        aujourdhui: LocalDate,
    ): String {
        if (q.date == null) return "Nous sommes le ${aujourdhui.format(COMPLETE)}."
        val date = q.date.resoudre(aujourdhui) ?: return "Cette date n'existe pas dans le calendrier."
        val dans = ChronoUnit.DAYS.between(aujourdhui, date)
        val quand =
            when {
                dans == 0L -> "aujourd'hui"
                dans == 1L -> "demain"
                dans > 1 -> "dans $dans jours"
                else -> "il y a ${-dans} jours"
            }
        return "Le ${date.format(COMPLETE)}, $quand.${ReponsesAgenda.alerteFerie(date)}"
    }
}
