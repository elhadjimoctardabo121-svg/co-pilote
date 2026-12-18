package app.brasdroit.feature.aujourdhui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.data.agenda.AgendaRepository
import app.brasdroit.data.taches.TacheRepository
import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Parametres
import app.brasdroit.domain.planning.Plan
import app.brasdroit.domain.planning.Planificateur
import app.brasdroit.domain.planning.Tache
import app.brasdroit.voix.ContexteVocal
import app.brasdroit.voix.EtatVoix
import app.brasdroit.voix.ExecuteurCommande
import app.brasdroit.voix.Voix
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/** Une ligne de la journée : un événement d'agenda ou une tâche planifiée. */
data class LigneJournee(
    val debut: Instant,
    val fin: Instant,
    val titre: String,
    val detail: String,
    val estEvenement: Boolean,
    val toutLaJournee: Boolean = false,
)

data class EtatAujourdhui(
    val maintenant: Instant,
    val date: LocalDate,
    val agendaAutorise: Boolean,
    val plan: Plan,
    val taches: List<Tache>,
    /** Événement en cours ou prochain événement de la journée. */
    val prochain: Evenement?,
    val lignes: List<LigneJournee>,
)

private const val PERIODE_HORLOGE_MS = 60_000L

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AujourdhuiViewModel
    @Inject
    constructor(
        private val agenda: AgendaRepository,
        taches: TacheRepository,
        private val voix: Voix,
        private val executeur: ExecuteurCommande,
    ) : ViewModel() {
        val parametres = Parametres()
        private val autorise = MutableStateFlow(agenda.autorise())
        private val horloge =
            flow {
                while (true) {
                    emit(Instant.now())
                    delay(PERIODE_HORLOGE_MS)
                }
            }

        private class Entrees(
            val taches: List<Tache>,
            val autorise: Boolean,
            val maintenant: Instant,
        )

        val etat: StateFlow<EtatAujourdhui?> =
            combine(
                taches.actives(),
                agenda.changements().onStart { emit(Unit) },
                autorise,
                horloge,
            ) { liste, _, droit, maintenant -> Entrees(liste, droit, maintenant) }
                .mapLatest { construire(it) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PERIODE_HORLOGE_MS), null)

        val etatVoix: StateFlow<EtatVoix> = voix.etat

        private val _reponse = MutableStateFlow<String?>(null)

        /** Dernière phrase dite par l'assistant, gardée à l'écran pour ceux qui ne peuvent pas écouter. */
        val reponse: StateFlow<String?> = _reponse

        init {
            voix.preparer()
        }

        fun permissionChangee() {
            autorise.value = agenda.autorise()
        }

        /** Commande tapée ou, plus tard, reconnue par la voix : même chemin, mêmes règles. */
        fun commander(texte: String) {
            val e = etat.value ?: return
            viewModelScope.launch {
                val ctx = ContexteVocal(e.plan, e.taches, Instant.now(), parametres.zone)
                _reponse.value = executeur.executer(texte, ctx)
            }
        }

        fun silence() {
            voix.silence()
        }

        private suspend fun construire(e: Entrees): EtatAujourdhui {
            val zone = parametres.zone
            val date = e.maintenant.atZone(zone).toLocalDate()
            val evenements = withContext(Dispatchers.IO) { agenda.evenements(date, zone) }
            val plan = Planificateur.planifier(date, e.taches, evenements, parametres, e.maintenant)
            val prochain = plan.evenements.firstOrNull { it.fin.isAfter(e.maintenant) }

            val lignes =
                plan.evenementsToutLaJournee.map {
                    LigneJournee(
                        it.debut,
                        it.fin,
                        it.titre,
                        "Toute la journée",
                        estEvenement = true,
                        toutLaJournee = true,
                    )
                } +
                    plan.evenements.map {
                        LigneJournee(it.debut, it.fin, it.titre, "Agenda", estEvenement = true)
                    } +
                    plan.placements.map {
                        LigneJournee(
                            it.creneau.debut,
                            it.creneau.fin,
                            it.tache.titre,
                            "${it.tache.categorie} · ${it.raison}",
                            estEvenement = false,
                        )
                    }
            return EtatAujourdhui(
                maintenant = e.maintenant,
                date = date,
                agendaAutorise = e.autorise,
                plan = plan,
                taches = e.taches,
                prochain = prochain,
                lignes = lignes.sortedWith(compareBy({ !it.toutLaJournee }, { it.debut })),
            )
        }
    }
