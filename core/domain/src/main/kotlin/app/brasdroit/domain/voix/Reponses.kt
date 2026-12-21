package app.brasdroit.domain.voix

import app.brasdroit.domain.planning.Creneau
import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Phrases
import app.brasdroit.domain.planning.Tache
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale

/** Les phrases dites en réponse aux questions de l'utilisateur. Tout vient des données données : rien n'est inventé. */
object Reponses {
    private const val MAX_DITS = 5
    private const val MAX_TACHES_DITES = 3
    private const val MAX_COMPTES_DITS = 6
    private val TOUS_LES_EVENEMENTS = setOf("rendez vous", "rdv", "evenement", "seance")
    private val NOMS_COMPTES =
        mapOf(
            "reunion" to NomCompte("réunion", "réunions", "Aucune"),
            "rendez vous" to NomCompte("rendez-vous", "rendez-vous", "Aucun"),
            "rdv" to NomCompte("rendez-vous", "rendez-vous", "Aucun"),
            "evenement" to NomCompte("événement", "événements", "Aucun"),
            "seance" to NomCompte("séance", "séances", "Aucune"),
            "cours" to NomCompte("cours", "cours", "Aucun"),
        )

    /** Le nom compté, accordé : « 1 réunion », « 2 réunions », « Aucune réunion ». */
    private class NomCompte(
        val singulier: String,
        val pluriel: String,
        val aucun: String,
    )

    const val SANS_ACCES = "Je n'ai pas accès à l'agenda du téléphone. Autorisez-le dans l'écran Aujourd'hui."

    const val AIDE =
        "Vous pouvez dire : quoi maintenant. Ma journée. Qu'est-ce que j'ai demain, cette semaine, " +
            "ou le 22 décembre. " +
            "Mon prochain rendez-vous. Suis-je libre jeudi à 14 heures. Trouve-moi un créneau d'une heure cette " +
            "semaine. À quelle heure je commence demain. Quand est ma réunion RH. Ma semaine est-elle chargée. " +
            "Combien de réunions cette semaine. Combien d'heures de cours cette semaine. Qu'est-ce qui est urgent. " +
            "Mes tâches de demain. Quand est la Tabaski. Quel jour tombe le 1er janvier. Ajoute corriger les copies " +
            "demain à 14 heures, urgent. Déplace la réunion à 16 heures. Annule le rendez-vous de jeudi. " +
            "Note vocale. C'est fait. Reporte. Bilan. Répète. Silence."

    private fun nombre(
        n: Int,
        mot: String,
    ) = if (n > 1) "$n ${mot}s" else "$n $mot"

    private fun quand(jour: EcheanceDite) = if (jour == EcheanceDite.AUCUNE) "aujourd'hui" else jour.libelle

    fun agenda(
        jour: EcheanceDite,
        acces: Boolean,
        evenements: List<Evenement>,
        nbTaches: Int,
        zone: ZoneId,
    ): String {
        if (!acces) return SANS_ACCES
        val taches = if (nbTaches == 0) "" else " ${nombre(nbTaches, "tâche")} à échéance ce jour-là."
        val tries = evenements.sortedBy { it.debut }
        if (tries.isEmpty()) return "Rien dans l'agenda pour ${quand(jour)}.$taches"
        val dits =
            tries.take(MAX_DITS).joinToString(", ") {
                if (it.toutLaJournee) {
                    "${it.titre}, toute la journée"
                } else {
                    "${it.titre} à ${Phrases.heure(
                        it.debut,
                        zone,
                    )}"
                }
            }
        val reste = tries.size - MAX_DITS
        val suite = if (reste > 0) " Et ${nombre(reste, "autre")}." else ""
        return "Pour ${quand(jour)}, ${nombre(tries.size, "événement")} : $dits.$suite$taches"
    }

    /** « 3 réunions cette semaine : lundi 9 h Budget, … » : le compte vient de l'agenda, jamais d'un modèle. */
    fun compter(
        nom: String,
        periode: Periode,
        evenements: List<Evenement>,
        zone: ZoneId,
        maintenant: Instant? = null,
    ): String {
        val mot = if (nom.endsWith("vous") || nom == "cours") nom else nom.removeSuffix("s")
        val horaires = evenements.filter { !it.toutLaJournee }.sortedBy { it.debut }
        val voulus =
            if (mot in
                TOUS_LES_EVENEMENTS
            ) {
                horaires
            } else {
                horaires.filter { mot in AnalyseurCommande.normaliser(it.titre) }
            }
        val n = NOMS_COMPTES[mot] ?: NomCompte(mot, "${mot}s", "Aucun")
        return when {
            horaires.isEmpty() -> "Rien dans l'agenda ${periode.libelle}."
            voulus.isEmpty() ->
                "${n.aucun} ${n.singulier} ${periode.libelle} dans les titres de l'agenda. " +
                    "Il y a ${horaires.size} ${if (horaires.size > 1) "autres événements" else "autre événement"} : " +
                    liste(horaires, zone)
            else -> {
                val mots = if (voulus.size > 1) n.pluriel else n.singulier
                val aVenir = voulus.filter { maintenant == null || it.fin.isAfter(maintenant) }
                when {
                    aVenir.size == voulus.size -> "${voulus.size} $mots ${periode.libelle} : ${liste(voulus, zone)}"
                    aVenir.isEmpty() -> "${voulus.size} $mots ${periode.libelle}, tous déjà passés."
                    else -> "${voulus.size} $mots ${periode.libelle}, dont ${aVenir.size} à venir : ${liste(
                        aVenir,
                        zone,
                    )}"
                }
            }
        }
    }

    /** « lundi à 09:00, Budget, mardi à 14:00, RH. Et 2 autres. » */
    private fun liste(
        evenements: List<Evenement>,
        zone: ZoneId,
    ): String {
        val dits =
            evenements.take(MAX_COMPTES_DITS).joinToString(", ") {
                val date = it.debut.atZone(zone)
                val jour = date.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.FRENCH)
                "$jour ${date.dayOfMonth} à ${Phrases.heure(it.debut, zone)}, ${it.titre}"
            }
        val reste = evenements.size - MAX_COMPTES_DITS
        return if (reste > 0) "$dits. Et ${nombre(reste, "autre")}." else "$dits."
    }

    fun prochain(
        evenements: List<Evenement>,
        maintenant: Instant,
        zone: ZoneId,
    ): String {
        val suivant =
            evenements
                .filter { !it.toutLaJournee && it.fin.isAfter(maintenant) }
                .minByOrNull { it.debut }
                ?: return "Plus aucun rendez-vous aujourd'hui."
        if (!suivant.debut.isAfter(maintenant)) {
            return "En ce moment : ${suivant.titre}, jusqu'à ${Phrases.heure(suivant.fin, zone)}."
        }
        val attente = Duration.between(maintenant, suivant.debut).toMinutes()
        return "Prochain rendez-vous : ${suivant.titre} à ${Phrases.heure(suivant.debut, zone)}, " +
            "dans ${Brief.dureeParlee(attente)}."
    }

    fun tempsLibre(
        creneaux: List<Creneau>,
        maintenant: Instant,
        zone: ZoneId,
    ): String {
        val restants =
            creneaux.mapNotNull { c ->
                val debut = if (c.debut.isBefore(maintenant)) maintenant else c.debut
                if (c.fin.isAfter(debut)) Creneau(debut, c.fin) else null
            }
        val total = restants.sumOf { it.minutes }
        if (total <= 0) return "Il ne vous reste plus de temps libre aujourd'hui."
        val plus = restants.maxBy { it.minutes }
        return "Il vous reste ${Brief.dureeParlee(total)} de temps libre aujourd'hui. " +
            "Le plus long créneau : ${Brief.dureeParlee(plus.minutes)}, à ${Phrases.heure(plus.debut, zone)}."
    }

    fun mesTaches(taches: List<Tache>): String {
        if (taches.isEmpty()) return "Aucune tâche en attente."
        val premieres = ordonnees(taches).take(MAX_TACHES_DITES).joinToString(", ") { it.titre }
        return "Vous avez ${nombre(taches.size, "tâche")} en attente. Les premières : $premieres."
    }

    fun enRetard(
        taches: List<Tache>,
        maintenant: Instant,
    ): String {
        val retard = taches.filter { it.echeance?.isBefore(maintenant) == true }
        if (retard.isEmpty()) return "Aucune tâche en retard."
        val premieres = ordonnees(retard).take(MAX_TACHES_DITES).joinToString(", ") { it.titre }
        return "${nombre(retard.size, "tâche")} en retard. Les premières : $premieres."
    }

    fun notes(
        jour: EcheanceDite,
        textes: List<String>,
    ): String =
        if (textes.isEmpty()) {
            "Aucune note pour ${quand(jour)}."
        } else {
            "${nombre(textes.size, "note")} pour ${quand(jour)} : ${textes.joinToString(" ; ")}."
        }

    /** L'échéance la plus proche d'abord, puis l'importance la plus haute. */
    private fun ordonnees(taches: List<Tache>) =
        taches.sortedWith(compareBy<Tache> { it.echeance ?: Instant.MAX }.thenByDescending { it.importance })
}
