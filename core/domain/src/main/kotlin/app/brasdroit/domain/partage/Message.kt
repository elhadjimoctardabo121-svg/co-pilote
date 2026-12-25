package app.brasdroit.domain.partage

import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.time.Instant

/** Ce que les deux téléphones se disent, une fois l'enveloppe ouverte. */
sealed interface Message {
    /** Les deux premiers messages, chiffrés avec le code : qui je suis, où m'écrire, ma clé publique. */
    data class Presentation(
        val nom: String,
        val boite: String,
        val clePublique: String,
    ) : Message

    data class Confier(
        val ref: String,
        val contenu: Contenu,
    ) : Message

    data class Modifier(
        val ref: String,
        val contenu: Contenu,
    ) : Message

    /** Changement d'état d'une tâche confiée : acceptée, refusée, faite ou annulée. */
    data class Etat(
        val ref: String,
        val etat: EtatPartage,
    ) : Message

    /** « Je ne partage plus avec vous. » */
    data object Retirer : Message
}

/** Un message et son numéro d'ordre dans le lien. */
data class MessageNumerote(
    val numero: Long,
    val message: Message,
)

/**
 * Écriture des messages en octets. La taille est arrondie à 256 octets : la longueur de l'enveloppe ne renseigne pas
 * sur la longueur du texte. Tout ce qui est reçu est nettoyé et borné avant d'être utilisé.
 */
object Messages {
    private const val VERSION = 1
    private const val PALIER = 256
    const val TITRE_MAX = 2_500
    const val NOM_MAX = 40
    private const val AUCUN = Long.MIN_VALUE
    private const val UN_JOUR_MIN = 1_440
    private const val IMPORTANCE_MAX = 5
    private const val SANS_RAPPEL = -2

    /** Bornes d'une échéance raisonnable : de 2020 à 2100. */
    private val DATES = 1_577_836_800_000L..4_102_444_800_000L

    private enum class Type { PRESENTATION, CONFIER, MODIFIER, ETAT, RETIRER }

    fun ecrire(m: MessageNumerote): ByteArray {
        val octets = ByteArrayOutputStream()
        DataOutputStream(octets).use { s ->
            s.writeByte(VERSION)
            s.writeLong(m.numero)
            when (val v = m.message) {
                is Message.Presentation -> {
                    s.writeByte(Type.PRESENTATION.ordinal)
                    listOf(v.nom, v.boite, v.clePublique).forEach(s::writeUTF)
                }
                is Message.Confier -> s.tache(Type.CONFIER, v.ref, v.contenu)
                is Message.Modifier -> s.tache(Type.MODIFIER, v.ref, v.contenu)
                is Message.Etat -> {
                    s.writeByte(Type.ETAT.ordinal)
                    s.writeUTF(v.ref)
                    s.writeUTF(v.etat.name)
                }
                Message.Retirer -> s.writeByte(Type.RETIRER.ordinal)
            }
        }
        val brut = octets.toByteArray()
        return brut.copyOf((brut.size + PALIER - 1) / PALIER * PALIER)
    }

    /** `null` si le message est abîmé ou vient d'une version inconnue. */
    fun lire(octets: ByteArray): MessageNumerote? =
        try {
            DataInputStream(ByteArrayInputStream(octets)).use { e ->
                if (e.readByte().toInt() != VERSION) return null
                val numero = e.readLong()
                val message =
                    when (Type.entries.getOrNull(e.readByte().toInt())) {
                        Type.PRESENTATION -> Message.Presentation(nom(e.readUTF()), e.readUTF(), e.readUTF())
                        Type.CONFIER -> Message.Confier(e.readUTF(), e.contenu())
                        Type.MODIFIER -> Message.Modifier(e.readUTF(), e.contenu())
                        Type.ETAT -> Message.Etat(e.readUTF(), EtatPartage.valueOf(e.readUTF()))
                        Type.RETIRER -> Message.Retirer
                        null -> return null
                    }
                MessageNumerote(numero, message)
            }
        } catch (_: IOException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }

    /** Un nom affichable : une ligne, 40 caractères au plus. */
    fun nom(texte: String): String = propre(texte).replace(Regex("\\s+"), " ").trim().take(NOM_MAX)

    private fun propre(texte: String): String =
        texte.filterNot { (it.isISOControl() && it != '\n') || it.category == CharCategory.FORMAT }

    private fun DataOutputStream.tache(
        type: Type,
        ref: String,
        c: Contenu,
    ) {
        writeByte(type.ordinal)
        writeUTF(ref)
        writeUTF(c.titre)
        writeLong(c.echeance?.toEpochMilli() ?: AUCUN)
        writeInt(c.dureeMinutes)
        writeInt(c.importance)
        writeUTF(c.energie)
        writeInt(c.rappelMinutes ?: SANS_RAPPEL)
    }

    private fun DataInputStream.contenu(): Contenu {
        val titre = propre(readUTF()).trim().take(TITRE_MAX)
        require(titre.isNotEmpty())
        return Contenu(
            titre = titre,
            echeance = readLong().takeIf { it in DATES }?.let(Instant::ofEpochMilli),
            dureeMinutes = readInt().coerceIn(1, UN_JOUR_MIN),
            importance = readInt().coerceIn(1, IMPORTANCE_MAX),
            energie = readUTF(),
            rappelMinutes = readInt().takeIf { it in -1..UN_JOUR_MIN },
        )
    }
}
