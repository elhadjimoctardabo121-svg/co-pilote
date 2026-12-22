package app.brasdroit.generateur

import android.content.Context
import app.brasdroit.domain.abonnement.CleAbonnement
import app.brasdroit.domain.abonnement.CodeActivation
import app.brasdroit.domain.abonnement.Contenu
import app.brasdroit.domain.abonnement.Formule
import app.brasdroit.domain.abonnement.Lecture
import java.io.File
import java.security.SecureRandom
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** Une vente inscrite au registre. */
data class Vente(
    val quand: LocalDateTime,
    val identifiant: String,
    val formule: Formule,
    val client: String,
    val reference: String,
    val numero: Long,
)

/** Fabrique les codes avec la clé privée et vérifie chacun avec la clé publique de CO-PILOTE avant de le donner. */
object Fabrique {
    private const val MASQUE_32 = 0xFFFFFFFFL
    private val hasard = SecureRandom()

    val prete: Boolean get() = BuildConfig.CLE_PRIVEE.isNotBlank()

    private val clePrivee by lazy { CodeActivation.clePrivee(BuildConfig.CLE_PRIVEE) }
    private val clePublique by lazy { CodeActivation.clePublique(CleAbonnement.PUBLIQUE) }

    /** Le code, ou `null` si la clé privée ne correspond pas à celle de CO-PILOTE (le code serait refusé). */
    fun code(
        identifiant: String,
        formule: Formule,
        dejaPris: Set<Long>,
    ): Pair<Contenu, String>? {
        var numero: Long
        do {
            numero = hasard.nextInt().toLong() and MASQUE_32
        } while (numero in dejaPris)
        val contenu = Contenu(identifiant, formule, numero)
        val code = CodeActivation.signer(contenu, clePrivee)
        return if (CodeActivation.lire(code, clePublique) == Lecture.Valide(contenu)) contenu to code else null
    }
}

/** Registre des codes donnés, dans un fichier privé du générateur ; exportable en CSV pour les comptes. */
class Registre(
    contexte: Context,
) {
    private val fichier = File(contexte.filesDir, "registre.csv")

    fun lire(): List<Vente> =
        if (!fichier.exists()) {
            emptyList()
        } else {
            fichier.readLines().mapNotNull(::ligne).sortedByDescending { it.quand }
        }

    fun ajouter(v: Vente) {
        val champs =
            listOf(
                v.quand.format(FORMAT),
                v.identifiant,
                v.formule.name,
                v.formule.prixFcfa.toString(),
                v.client,
                v.reference,
                v.numero.toString(),
            )
        fichier.appendText(champs.joinToString(";") { propre(it) } + "\n")
    }

    /** Tout le registre au format CSV (séparateur « ; », lisible par un tableur français). */
    fun csv(): String =
        "date;identifiant;formule;prix_fcfa;client;reference;numero\n" +
            (if (fichier.exists()) fichier.readText() else "")

    private fun ligne(t: String): Vente? =
        runCatching {
            val c = t.split(';')
            Vente(
                LocalDateTime.parse(c[0], FORMAT),
                c[1],
                Formule.valueOf(c[2]),
                c[4],
                c[5],
                c[6].toLong(),
            )
        }.getOrNull()

    private fun propre(t: String) = t.replace(';', ',').replace('\n', ' ').trim()

    private companion object {
        val FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    }
}
