package app.brasdroit.domain.modes

import app.brasdroit.domain.planning.NiveauCharge
import app.brasdroit.domain.planning.Phrases
import app.brasdroit.domain.planning.Plan
import app.brasdroit.domain.rappels.TypeRappel
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/**
 * Façon dont l'assistant se comporte pendant un moment :
 * - NORMAL : tout est actif ;
 * - CONCENTRATION : plus de voix ni de relances, les notifications restent (durée limitée) ;
 * - REPOS : plus de voix, de relances ni de bilan, jusqu'au brief de demain.
 */
enum class Mode { NORMAL, CONCENTRATION, REPOS }

/** Un mode et l'instant où il s'arrête ; `jusqua` est `null` pour le mode normal. */
data class ModeActif(
    val mode: Mode = Mode.NORMAL,
    val jusqua: Instant? = null,
) {
    init {
        require(mode == Mode.NORMAL || jusqua != null) { "Un mode temporaire a une fin." }
    }
}

/** Ce que l'assistant a le droit de faire à la sonnerie d'un rappel. */
data class Politique(
    val notifier: Boolean,
    val parler: Boolean,
)

object Modes {
    private val TOUT = Politique(notifier = true, parler = true)
    private val SILENCE = Politique(notifier = true, parler = false)
    private val RIEN = Politique(notifier = false, parler = false)

    /** Un mode échu redevient NORMAL de lui-même : rien à nettoyer, rien qui reste bloqué par oubli. */
    fun effectif(
        actif: ModeActif,
        maintenant: Instant,
    ): Mode = if (actif.jusqua != null && !maintenant.isBefore(actif.jusqua)) Mode.NORMAL else actif.mode

    fun politique(
        mode: Mode,
        type: TypeRappel,
    ): Politique =
        when (mode) {
            Mode.NORMAL -> TOUT
            Mode.CONCENTRATION -> if (type == TypeRappel.RELANCE) RIEN else SILENCE
            Mode.REPOS ->
                if (type == TypeRappel.RELANCE ||
                    type == TypeRappel.BILAN ||
                    type == TypeRappel.VERIFICATION
                ) {
                    RIEN
                } else {
                    SILENCE
                }
        }

    fun concentration(
        maintenant: Instant,
        minutes: Long,
    ): ModeActif {
        require(minutes > 0) { "La durée doit être positive." }
        return ModeActif(Mode.CONCENTRATION, maintenant.plus(Duration.ofMinutes(minutes)))
    }

    /** Du moment présent jusqu'au prochain brief (donc jusqu'à demain si l'heure du brief est déjà passée). */
    fun repos(
        maintenant: Instant,
        zone: ZoneId,
        brief: LocalTime,
    ): ModeActif {
        val aujourdhui = maintenant.atZone(zone).toLocalDate()
        val fin = aujourdhui.atTime(brief).atZone(zone).toInstant()
        return ModeActif(
            Mode.REPOS,
            if (fin.isAfter(maintenant)) {
                fin
            } else {
                aujourdhui
                    .plusDays(1)
                    .atTime(brief)
                    .atZone(zone)
                    .toInstant()
            },
        )
    }

    fun encoder(actif: ModeActif): String = "${actif.mode.name}|${actif.jusqua?.toEpochMilli() ?: ""}"

    /** Relit un texte abîmé sans planter : au moindre doute, retour au mode normal. */
    fun decoder(texte: String?): ModeActif {
        val morceaux = texte?.split('|') ?: return ModeActif()
        val mode = Mode.entries.firstOrNull { it.name == morceaux.getOrNull(0) } ?: return ModeActif()
        val fin = morceaux.getOrNull(1)?.toLongOrNull()?.let { Instant.ofEpochMilli(it) }
        return if (mode == Mode.NORMAL || fin == null) ModeActif() else ModeActif(mode, fin)
    }

    fun libelle(
        mode: Mode,
        jusqua: Instant?,
        zone: ZoneId,
    ): String =
        when (mode) {
            Mode.NORMAL -> "Normal"
            Mode.CONCENTRATION -> "Concentration" + (jusqua?.let { " jusqu'à ${Phrases.heure(it, zone)}" } ?: "")
            Mode.REPOS -> "Repos" + (jusqua?.let { " jusqu'à ${Phrases.heure(it, zone)}" } ?: "")
        }
}

/** Ce que le widget affiche : calculé depuis le plan, jamais inventé. */
data class VueRapide(
    val etiquette: String,
    val titre: String,
    val heure: String,
    val charge: String,
)

/** Une ligne de la liste du grand widget. */
data class LigneWidget(
    val heure: String,
    val titre: String,
    val tache: Boolean,
)

object Widget {
    /** Ce qui reste à faire aujourd'hui (en cours ou à venir), dans l'ordre de l'heure, au plus [max] lignes. */
    fun agenda(
        plan: Plan,
        maintenant: Instant,
        zone: ZoneId,
        max: Int,
    ): List<LigneWidget> {
        val evenements = plan.evenements.map { Triple(it.titre, it.debut, it.fin) to false }
        val taches = plan.placements.map { Triple(it.tache.titre, it.creneau.debut, it.creneau.fin) to true }
        return (evenements + taches)
            .filter { (t, _) -> t.third.isAfter(maintenant) }
            .sortedBy { (t, _) -> t.second }
            .take(max)
            .map { (t, estTache) -> LigneWidget(Phrases.heure(t.second, zone), t.first, estTache) }
    }

    fun vue(
        plan: Plan,
        maintenant: Instant,
        zone: ZoneId,
    ): VueRapide {
        val lignes =
            (
                plan.evenements.map { Triple(it.titre, it.debut, it.fin) } +
                    plan.placements.map { Triple(it.tache.titre, it.creneau.debut, it.creneau.fin) }
            ).sortedBy { it.second }
        val charge = "Journée " + niveau(plan.charge.niveau)
        lignes.firstOrNull { !maintenant.isBefore(it.second) && maintenant.isBefore(it.third) }?.let {
            return VueRapide("En cours", it.first, "jusqu'à ${Phrases.heure(it.third, zone)}", charge)
        }
        val suivante = lignes.firstOrNull { it.second.isAfter(maintenant) }
        return if (suivante == null) {
            VueRapide("Ensuite", "Plus rien de prévu aujourd'hui", "", charge)
        } else {
            VueRapide("Ensuite", suivante.first, "à ${Phrases.heure(suivante.second, zone)}", charge)
        }
    }

    private fun niveau(n: NiveauCharge) =
        when (n) {
            NiveauCharge.LEGERE -> "légère"
            NiveauCharge.NORMALE -> "normale"
            NiveauCharge.CHARGEE -> "chargée"
            NiveauCharge.SURCHARGE -> "en surcharge"
        }
}
