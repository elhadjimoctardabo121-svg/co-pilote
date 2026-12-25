package app.brasdroit.domain.partage

import java.time.Instant

/** Où en est le lien avec une personne. */
enum class EtatLien {
    /** Code créé ici et envoyé, pas encore utilisé. */
    INVITATION,

    /** Code reçu et entré ici ; l'autre téléphone n'a pas encore répondu. */
    ATTENTE,

    /** Les deux téléphones se connaissent : on peut se confier des tâches. */
    ACTIF,
}

/** Les clés d'un lien. Elles ne quittent jamais le téléphone ; [cleBoite] ne va qu'au serveur, pour relever. */
data class Secrets(
    /** Clé de retrait de ma boîte (64 caractères hexadécimaux) ; la boîte en est l'empreinte. */
    val cleBoite: String,
    val clePrivee: String,
    val clePublique: String,
    /** Le code d'invitation ; après la liaison, seulement son empreinte. */
    val code: String = "",
    /** Clé qui chiffre les tâches, connue des deux téléphones seulement. */
    val cleLien: String = "",
    /** Boîte de l'autre personne : on ne peut qu'y déposer. */
    val saBoite: String = "",
) {
    fun encoder(): String = listOf(cleBoite, clePrivee, clePublique, code, cleLien, saBoite).joinToString("|")

    companion object {
        private const val CHAMPS = 6

        fun decoder(texte: String): Secrets? {
            val c = texte.split('|').takeIf { it.size == CHAMPS } ?: return null
            return Secrets(c[0], c[1], c[2], c[3], c[4], c[5])
        }
    }
}

/** Une personne liée (ou en cours de liaison). Les numéros empêchent qu'une vieille enveloppe soit rejouée. */
data class Lien(
    val id: Long,
    val nom: String,
    val etat: EtatLien,
    val secrets: Secrets,
    val creeLe: Instant,
    val numeroEnvoi: Long = 0,
    val numeroRecu: Long = 0,
)

/** Ce qui est transmis d'une tâche : juste de quoi la faire et la rappeler. */
data class Contenu(
    val titre: String,
    val echeance: Instant?,
    val dureeMinutes: Int,
    val importance: Int,
    val energie: String,
    val rappelMinutes: Int?,
)

enum class Sens { ENVOYEE, RECUE }

enum class EtatPartage {
    PROPOSEE,
    ACCEPTEE,
    REFUSEE,
    FAITE,
    ANNULEE,
    ;

    val ouvert: Boolean get() = this == PROPOSEE || this == ACCEPTEE
}

/** Une tâche confiée, vue d'un des deux téléphones. [ref] est le même des deux côtés. */
data class Partage(
    val id: Long,
    val lienId: Long,
    val ref: String,
    val sens: Sens,
    val etat: EtatPartage,
    val contenu: Contenu,
    /** La tâche de ce téléphone ; vide tant qu'une tâche reçue n'est pas acceptée. */
    val tacheId: Long?,
    val majLe: Instant,
)

/** Une enveloppe prête à partir, déjà chiffrée. */
data class Courrier(
    val id: Long,
    val boite: String,
    val contenu: String,
    val creeLe: Instant,
)

/** Une tâche telle qu'elle est maintenant sur ce téléphone. */
data class TacheLocale(
    val contenu: Contenu,
    val faite: Boolean,
    val termineeLe: Instant?,
)

/** Ce que l'utilisateur doit apprendre après un passage du facteur. */
sealed interface Nouvelle {
    val nom: String

    data class Liee(
        override val nom: String,
    ) : Nouvelle

    data class Partie(
        override val nom: String,
    ) : Nouvelle

    data class Proposee(
        override val nom: String,
        val partage: Partage,
    ) : Nouvelle

    data class Changee(
        override val nom: String,
        val partage: Partage,
    ) : Nouvelle
}

/** Les liens, les tâches confiées et le courrier en attente, gardés sur le téléphone. */
interface Registre {
    /** Le nom que l'utilisateur montre aux personnes liées. */
    var monNom: String

    /** Tout ce qui est fait dans [bloc] est enregistré ensemble, ou pas du tout. */
    suspend fun <T> ensemble(bloc: suspend () -> T): T

    suspend fun liens(): List<Lien>

    /** Ajoute si [Lien.id] vaut 0, remplace sinon ; renvoie l'identifiant. */
    suspend fun garder(lien: Lien): Long

    /** Oublie la personne et l'historique de ses tâches confiées ; les tâches elles-mêmes restent. */
    suspend fun oublier(lienId: Long)

    suspend fun partages(): List<Partage>

    suspend fun garder(partage: Partage): Long

    suspend fun courrier(): List<Courrier>

    suspend fun poster(courrier: Courrier)

    suspend fun retirer(courrierId: Long)
}

/** Les tâches de ce téléphone, vues par le partage. */
interface Carnet {
    suspend fun lire(id: Long): TacheLocale?

    suspend fun ajouter(
        contenu: Contenu,
        maintenant: Instant,
    ): Long

    suspend fun changer(
        id: Long,
        contenu: Contenu,
    )

    suspend fun terminer(
        id: Long,
        maintenant: Instant,
    )

    suspend fun supprimer(id: Long)
}
