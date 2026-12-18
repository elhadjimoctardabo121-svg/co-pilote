package app.brasdroit.feature.calendrier

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.data.agenda.AgendaRepository
import app.brasdroit.data.notes.NoteRepository
import app.brasdroit.data.taches.TacheRepository
import app.brasdroit.domain.notes.Note
import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Tache
import app.brasdroit.rappels.PlanDuJour
import app.brasdroit.voix.Ecoute
import app.brasdroit.voix.EtatEcoute
import app.brasdroit.voix.EtatModele
import app.brasdroit.voix.ModeleVosk
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import javax.inject.Inject

/** Ce que l'onglet Calendrier affiche : un mois, un jour choisi et tout ce qui s'y rattache. */
data class EtatCalendrier(
    val mois: YearMonth,
    val jour: LocalDate,
    val aujourdhui: LocalDate,
    /** Jours du mois ayant une tâche à échéance ou une note. */
    val marques: Set<LocalDate>,
    val evenements: List<Evenement>,
    val taches: List<Tache>,
    val notes: List<Note>,
    val agendaAutorise: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class CalendrierViewModel
    @Inject
    constructor(
        private val agenda: AgendaRepository,
        taches: TacheRepository,
        private val notes: NoteRepository,
        private val ecoute: Ecoute,
        private val modele: ModeleVosk,
        plans: PlanDuJour,
    ) : ViewModel() {
        private val zone: ZoneId = plans.parametres.zone
        private val aujourdhui: LocalDate = LocalDate.now(zone)
        private val mois = MutableStateFlow(YearMonth.from(aujourdhui))
        private val jour = MutableStateFlow(aujourdhui)
        private val _message = MutableStateFlow<String?>(null)

        /** Retour de la dictée (note ajoutée, ou ce qu'il faut faire d'abord). */
        val message: StateFlow<String?> = _message
        val etatEcoute: StateFlow<EtatEcoute> = ecoute.etat
        val partiel: StateFlow<String> = ecoute.partiel

        val etat: StateFlow<EtatCalendrier?> =
            combine(
                mois,
                jour,
                taches.actives(),
                mois.flatMapLatest { notes.entre(it.atDay(1), it.atEndOfMonth()) },
            ) { m, j, actives, notesDuMois ->
                val echeances =
                    actives.mapNotNull { t ->
                        t.echeance
                            ?.atZone(zone)
                            ?.toLocalDate()
                            ?.let { it to t }
                    }
                val evenements = withContext(Dispatchers.IO) { agenda.evenements(j, zone) }
                EtatCalendrier(
                    mois = m,
                    jour = j,
                    aujourdhui = aujourdhui,
                    marques =
                        (echeances.map { it.first } + notesDuMois.map { it.jour })
                            .filter {
                                YearMonth.from(it) ==
                                    m
                            }.toSet(),
                    evenements = evenements.sortedBy { it.debut },
                    taches = echeances.filter { it.first == j }.map { it.second },
                    notes = notesDuMois.filter { it.jour == j },
                    agendaAutorise = agenda.autorise(),
                )
            }.map<EtatCalendrier, EtatCalendrier?> { it }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(STOP_MS), null)

        fun choisir(date: LocalDate) {
            jour.value = date
            mois.value = YearMonth.from(date)
        }

        /** Change de mois en gardant le même quantième quand il existe. */
        fun changerMois(delta: Long) {
            val nouveau = mois.value.plusMonths(delta)
            mois.value = nouveau
            jour.value = nouveau.atDay(minOf(jour.value.dayOfMonth, nouveau.lengthOfMonth()))
        }

        fun supprimer(id: Long) {
            viewModelScope.launch { notes.supprimer(id) }
        }

        /** Une phrase dictée devient une note du jour choisi ; rien n'est enregistré si la voix n'est pas prête. */
        fun dicter() {
            if (modele.etat.value != EtatModele.PRET) {
                _message.value = "La voix n'est pas activée : importez d'abord le modèle vocal (écran Aujourd'hui)."
                return
            }
            if (ecoute.etat.value == EtatEcoute.ECOUTE || ecoute.etat.value == EtatEcoute.CHARGEMENT) {
                ecoute.arreter()
                return
            }
            val cible = jour.value
            _message.value = null
            ecoute.demarrer { texte ->
                viewModelScope.launch {
                    val propre = texte.trim().replaceFirstChar { it.uppercase() }
                    if (propre.isNotEmpty()) {
                        notes.ajouter(propre, cible, Instant.now())
                        _message.value = "Note ajoutée : $propre"
                    }
                }
            }
        }

        private companion object {
            const val STOP_MS = 5_000L
        }
    }
