package app.brasdroit.voix

import app.brasdroit.data.agenda.AgendaRepository
import app.brasdroit.data.notes.NoteRepository
import app.brasdroit.domain.voix.QuestionOuverte
import app.brasdroit.domain.voix.QuestionsOuvertes
import app.brasdroit.domain.voix.Trouvaille
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Répond à n'importe quelle question de la banque : ses mots sont cherchés dans l'agenda (titres), les tâches et
 * les notes, sur la période dite ou, à défaut, du mois passé aux deux mois à venir. Tout reste sur le téléphone.
 */
@Singleton
class ReponsesOuvertes
    @Inject
    constructor(
        private val agenda: AgendaRepository,
        private val notes: NoteRepository,
    ) {
        suspend fun repondre(
            q: QuestionOuverte,
            ctx: ContexteVocal,
        ): String {
            val aujourdhui = ctx.maintenant.atZone(ctx.zone).toLocalDate()
            val (debut, fin) =
                q.periode?.bornes(aujourdhui)
                    ?: (aujourdhui.minusDays(PASSE) to aujourdhui.plusDays(AVENIR))
            val candidats = evenements(debut, fin, ctx) + taches(debut, fin, ctx, q) + notes(debut, fin, q)
            return QuestionsOuvertes.repondre(q, QuestionsOuvertes.meilleures(q.mots, candidats), ctx.zone)
        }

        private suspend fun evenements(
            debut: LocalDate,
            fin: LocalDate,
            ctx: ContexteVocal,
        ): List<Trouvaille> {
            if (!agenda.autorise()) return emptyList()
            return withContext(Dispatchers.IO) {
                generateSequence(debut) { it.plusDays(1) }
                    .takeWhile { it.isBefore(fin) }
                    .flatMap { j ->
                        agenda.evenements(j, ctx.zone).filter { it.debut.atZone(ctx.zone).toLocalDate() == j }
                    }.distinctBy { it.id to it.debut }
                    .map { Trouvaille("rendez-vous", it.titre, it.debut.atZone(ctx.zone).toLocalDate(), it.debut) }
                    .toList()
            }
        }

        /** Une tâche sans échéance compte quelle que soit la période : elle reste à faire. */
        private fun taches(
            debut: LocalDate,
            fin: LocalDate,
            ctx: ContexteVocal,
            q: QuestionOuverte,
        ): List<Trouvaille> =
            ctx.taches
                .filter { !it.faite }
                .mapNotNull { t ->
                    val jour = t.echeance?.atZone(ctx.zone)?.toLocalDate()
                    val dedans = jour == null || q.periode == null || (!jour.isBefore(debut) && jour.isBefore(fin))
                    if (dedans) Trouvaille("tâche", t.titre, jour, t.echeance) else null
                }

        private suspend fun notes(
            debut: LocalDate,
            fin: LocalDate,
            q: QuestionOuverte,
        ): List<Trouvaille> {
            val vues = if (q.periode == null) notes.toutes() else notes.toutesEntre(debut, fin.minusDays(1))
            return vues.map { Trouvaille("note", it.texte, it.jour) }
        }

        private suspend fun NoteRepository.toutesEntre(
            debut: LocalDate,
            fin: LocalDate,
        ) = toutes().filter { !it.jour.isBefore(debut) && !it.jour.isAfter(fin) }

        private companion object {
            const val PASSE = 30L
            const val AVENIR = 60L
        }
    }
