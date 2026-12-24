package app.brasdroit.domain.planning

import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** Niveau d'effort mental demandé par une tâche : décide du moment de la journée où la placer. */
enum class Energie { ELEVEE, MOYENNE, FAIBLE }

data class Tache(
    val id: Long,
    val titre: String,
    val categorie: String,
    val dureeMinutes: Int,
    /** De 1 (faible) à 5 (critique). */
    val importance: Int,
    val creeLe: Instant,
    val energie: Energie = Energie.MOYENNE,
    val echeance: Instant? = null,
    /** Identifiants des tâches à terminer avant celle-ci. Un identifiant inconnu est ignoré. */
    val dependDe: Set<Long> = emptySet(),
    val faite: Boolean = false,
    /** Rappel choisi, en minutes avant l'échéance ; 0 : à l'heure ; -1 : aucun ; `null` : tâche sans heure. */
    val rappelMinutes: Int? = null,
    /** Place choisie à la main dans la liste ; `null` : pas encore rangée. */
    val ordre: Long? = null,
) {
    init {
        require(dureeMinutes > 0) { "La durée doit être positive." }
        require(importance in 1..5) { "L'importance va de 1 à 5." }
    }
}

/**
 * Événement d'agenda. Les occurrences d'une série récurrente arrivent déjà dépliées
 * (la table `Instances` d'Android le fait) : chacune est un événement distinct,
 * relié aux autres par [serieId].
 */
data class Evenement(
    val id: Long,
    val titre: String,
    val debut: Instant,
    val fin: Instant,
    val toutLaJournee: Boolean = false,
    val serieId: Long? = null,
    /** Rappel choisi pour cet événement, en minutes avant le début ; `null` : rappels habituels des réglages. */
    val rappelMinutes: Int? = null,
    /** Couleur de l'agenda (donc du compte) d'origine, en ARGB ; `null` : rendez-vous de CO-PILOTE ou férié. */
    val couleur: Int? = null,
) {
    init {
        require(!fin.isBefore(debut)) { "La fin ne peut pas précéder le début." }
    }
}

/** Plage où l'on ne planifie rien (prière, repas, famille, sommeil). Si [fin] <= [debut], elle passe minuit. */
data class PlageProtegee(
    val nom: String,
    val debut: LocalTime,
    val fin: LocalTime,
) {
    init {
        require(debut != fin) { "Une plage protégée ne peut pas être vide." }
    }
}

data class Parametres(
    val zone: ZoneId = ZoneId.of("Africa/Dakar"),
    val debutJournee: LocalTime = LocalTime.of(7, 0),
    val finJournee: LocalTime = LocalTime.of(21, 0),
    /** Part du temps libre laissée vide pour l'imprévu. */
    val tamponPourcent: Int = 15,
    val dureeMinimaleCreneauMin: Int = 15,
    val plagesProtegees: List<PlageProtegee> = emptyList(),
    /** Avant cette heure : le matin, réservé en priorité aux tâches exigeantes. */
    val finDeMatinee: LocalTime = LocalTime.NOON,
) {
    init {
        require(debutJournee.isBefore(finJournee)) { "La journée doit finir après son début." }
        require(tamponPourcent in 0..50) { "Le tampon va de 0 à 50 %." }
    }
}

data class Creneau(
    val debut: Instant,
    val fin: Instant,
) {
    init {
        require(!fin.isBefore(debut)) { "Un créneau ne peut pas finir avant son début." }
    }

    val minutes: Long get() = Duration.between(debut, fin).toMinutes()
}
