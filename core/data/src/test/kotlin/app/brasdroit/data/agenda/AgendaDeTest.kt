package app.brasdroit.data.agenda

import android.content.ContentResolver
import android.content.Context
import android.content.SharedPreferences
import android.database.Cursor
import android.net.Uri
import app.brasdroit.data.db.EvenementLocalDao
import app.brasdroit.data.db.EvenementLocalEntite
import app.brasdroit.data.db.RappelEvenementDao
import app.brasdroit.data.db.RappelEvenementEntite
import kotlinx.coroutines.flow.flowOf
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.anyInt
import org.mockito.ArgumentMatchers.anyString
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mockito.mock
import org.mockito.Mockito.`when`

/**
 * Un agenda Android simulé : il accepte ou refuse les écritures, et compte les demandes de synchronisation envoyées
 * vers Google. Rien ne sort de l'ordinateur.
 */
class AgendaDeTest {
    var demandes = 0
    var heure = 0L
    val agenda: ContentResolver = mock(ContentResolver::class.java)
    val contexte: Context = mock(Context::class.java)
    val rappels = RappelsDeTest()
    val locaux = LocauxDeTest()
    val depotLocal = EvenementLocalRepository(locaux)

    init {
        `when`(contexte.contentResolver).thenReturn(agenda)
        `when`(contexte.getSharedPreferences(anyString(), anyInt())).thenReturn(mock(SharedPreferences::class.java))
        SynchronisationAgendas.horloge = { heure }
        SynchronisationAgendas.envoi = { demandes++ }
        SynchronisationAgendas.oublier()
    }

    fun edition() = AgendaEdition(contexte, rappels)

    fun ecriture() = AgendaEcriture(contexte, depotLocal, rappels)

    fun modification() = AgendaModification(contexte, ecriture())

    /** Android répond [lignes] ligne(s) changée(s) ; 0 : l'événement n'existe plus. */
    fun accepte(lignes: Int = 1) {
        `when`(agenda.delete(any(), any(), any())).thenReturn(lignes)
        `when`(agenda.update(any(), any(), any(), any())).thenReturn(lignes)
        `when`(agenda.insert(any(), any())).thenReturn(if (lignes > 0) mock(Uri::class.java) else null)
    }

    /** L'autorisation d'agenda a été retirée. */
    fun refuse() {
        val non = SecurityException("autorisation retirée")
        `when`(agenda.delete(any(), any(), any())).thenThrow(non)
        `when`(agenda.update(any(), any(), any(), any())).thenThrow(non)
        `when`(agenda.insert(any(), any())).thenThrow(non)
    }

    /** Un seul agenda dans le téléphone, celui d'un compte Google, modifiable. */
    fun compteGoogle() {
        val c = mock(Cursor::class.java)
        `when`(c.moveToNext()).thenReturn(true, false)
        `when`(c.getLong(0)).thenReturn(5L)
        `when`(c.getString(anyInt())).thenReturn("moi@exemple.sn")
        `when`(c.getString(eq(TYPE))).thenReturn("com.google")
        `when`(agenda.query(any(), any(), any(), any(), any())).thenReturn(c)
    }

    /** [n] changement(s) pas encore partis chez Google. */
    fun enAttente(n: Int) {
        val c = mock(Cursor::class.java)
        `when`(c.count).thenReturn(n)
        `when`(agenda.query(any(), any(), any(), any(), any())).thenReturn(c)
    }

    private companion object {
        const val TYPE = 3
    }
}

class RappelsDeTest : RappelEvenementDao {
    val gardes = mutableMapOf<Long, Int>()

    override suspend fun enregistrer(rappel: RappelEvenementEntite) {
        gardes[rappel.eventId] = rappel.minutes
    }

    override fun tous() = gardes.map { RappelEvenementEntite(it.key, it.value) }

    override suspend fun de(eventId: Long) = gardes[eventId]
}

class LocauxDeTest : EvenementLocalDao {
    val gardes = sortedMapOf<Long, EvenementLocalEntite>()

    override suspend fun inserer(evenement: EvenementLocalEntite): Long {
        val id = (gardes.keys.maxOrNull() ?: 0L) + 1
        gardes[id] = evenement.copy(id = id)
        return id
    }

    override suspend fun supprimer(id: Long) {
        gardes.remove(id)
    }

    override suspend fun parId(id: Long) = gardes[id]

    override suspend fun remplacer(evenement: EvenementLocalEntite) {
        gardes[evenement.id] = evenement
    }

    override fun entre(
        debutMs: Long,
        finMs: Long,
    ) = gardes.values.filter { it.finMs > debutMs && it.debutMs < finMs }

    override fun identifiants() = flowOf(gardes.keys.toList())

    override fun avenir(maintenantMs: Long) = gardes.values.filter { it.finMs > maintenantMs }
}
