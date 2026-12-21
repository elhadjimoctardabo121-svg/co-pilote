package app.brasdroit.data.notes

import app.brasdroit.data.db.NoteDao
import app.brasdroit.data.db.NoteEntite
import app.brasdroit.domain.notes.Note
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/** Notes datées : rien ne quitte le téléphone, elles font partie de l'export et se suppriment une à une. */
@Singleton
class NoteRepository
    @Inject
    constructor(
        private val notes: NoteDao,
    ) {
        suspend fun ajouter(
            texte: String,
            jour: LocalDate,
            maintenant: Instant,
            rappel: Instant? = null,
            importante: Boolean = false,
        ): Long =
            notes.inserer(
                NoteEntite(
                    texte = texte.trim(),
                    jourEpoch = jour.toEpochDay(),
                    creeLeMs = maintenant.toEpochMilli(),
                    rappelMs = rappel?.toEpochMilli(),
                    importante = importante,
                ),
            )

        /** Notes dont le rappel est encore à venir (pour les alarmes). */
        suspend fun aRappeler(maintenant: Instant): List<Note> =
            notes.aRappeler(maintenant.toEpochMilli()).map { it.versDomaine() }

        suspend fun supprimer(id: Long) = notes.supprimer(id)

        /** Notes de la période [debut] à [fin] incluses, dans l'ordre. */
        fun entre(
            debut: LocalDate,
            fin: LocalDate,
        ): Flow<List<Note>> =
            notes.entre(debut.toEpochDay(), fin.toEpochDay()).map { liste ->
                liste.map { it.versDomaine() }
            }

        suspend fun toutes(): List<Note> = notes.toutes().map { it.versDomaine() }

        private fun NoteEntite.versDomaine() =
            Note(id, texte, LocalDate.ofEpochDay(jourEpoch), rappelMs?.let(Instant::ofEpochMilli), importante)
    }
