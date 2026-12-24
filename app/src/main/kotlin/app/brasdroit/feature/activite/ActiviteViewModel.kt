package app.brasdroit.feature.activite

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.data.agenda.AgendaEcriture
import app.brasdroit.data.agenda.Destination
import app.brasdroit.data.db.CategorieEntite
import app.brasdroit.data.taches.NouvelleTache
import app.brasdroit.data.taches.TacheRepository
import app.brasdroit.domain.planning.Energie
import app.brasdroit.domain.voix.Brouillon
import app.brasdroit.domain.voix.Brouillons
import app.brasdroit.domain.voix.ChangementsAgenda
import app.brasdroit.domain.voix.ReponsesAgenda
import app.brasdroit.domain.voix.TypeActivite
import app.brasdroit.rappels.PlanDuJour
import app.brasdroit.voix.Ecoute
import app.brasdroit.voix.EtatEcoute
import app.brasdroit.voix.EtatModele
import app.brasdroit.voix.ModeleVosk
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import javax.inject.Inject

/** Le formulaire d'activité (calendrier et tâches) : dictée pour pré-remplir, puis enregistrement après validation. */
@HiltViewModel
class ActiviteViewModel
    @Inject
    constructor(
        private val ecriture: AgendaEcriture,
        private val depot: TacheRepository,
        private val ecoute: Ecoute,
        private val modele: ModeleVosk,
        plans: PlanDuJour,
    ) : ViewModel() {
        val zone: ZoneId = plans.parametres.zone
        val etatEcoute: StateFlow<EtatEcoute> = ecoute.etat
        val partiel: StateFlow<String> = ecoute.partiel
        val categories: StateFlow<List<CategorieEntite>> =
            depot.categories().stateIn(viewModelScope, SharingStarted.WhileSubscribed(ARRET_MS), emptyList())
        private val _message = MutableStateFlow<String?>(null)

        /** Ce qui manque pour dicter, ou le résultat de l'enregistrement. */
        val message: StateFlow<String?> = _message

        /** Écoute une phrase et la transforme en brouillon ; un second appui arrête l'écoute. */
        fun dicter(
            jour: LocalDate,
            auBrouillon: (Brouillon) -> Unit,
        ) {
            if (modele.etat.value != EtatModele.PRET) {
                _message.value = "La voix n'est pas activée : importez d'abord le modèle vocal (écran Aujourd'hui)."
                return
            }
            if (ecoute.etat.value != EtatEcoute.INACTIVE && ecoute.etat.value != EtatEcoute.ERREUR) {
                ecoute.terminer()
                return
            }
            _message.value = null
            ecoute.demarrer { texte ->
                if (texte.isNotBlank()) auBrouillon(Brouillons.dicte(texte, jour, LocalDate.now(zone)))
            }
        }

        fun enregistrer(
            b: Brouillon,
            energie: Energie,
            agendaId: Long? = null,
            apres: (String) -> Unit,
        ) {
            viewModelScope.launch {
                val phrase = if (b.type == TypeActivite.RENDEZ_VOUS) rendezVous(b, agendaId) else tache(b, energie)
                _message.value = phrase
                apres(phrase)
            }
        }

        private suspend fun rendezVous(
            b: Brouillon,
            agendaId: Long?,
        ): String {
            val heure = b.heure ?: return "Choisissez l'heure du rendez-vous."
            val debut =
                b.date
                    .atTime(heure)
                    .atZone(zone)
                    .toInstant()
            val fin = debut.plus(Duration.ofMinutes((b.dureeMinutes ?: DUREE_RDV).toLong()))
            val ou =
                ecriture.creer(
                    b.titre.trim(),
                    debut,
                    fin,
                    b.lieu?.takeIf { it.isNotBlank() },
                    b.rappelMinutes,
                    zone,
                    Instant.now(),
                    b.repetition,
                    b.importance?.let { "urgence $it/5" },
                    agendaId,
                )
            val dans =
                when (ou) {
                    Destination.GOOGLE_AGENDA -> " Il part dans Google Agenda (dès que le téléphone est en ligne)."
                    Destination.AGENDA_TELEPHONE -> " Il est dans l'agenda du téléphone."
                    Destination.CO_PILOTE -> " Il reste dans CO-PILOTE : autorisez l'écriture de l'agenda."
                }
            val serie = b.repetition?.let { ", ${it.dit()}" }.orEmpty()
            return "Rendez-vous enregistré : ${b.titre.trim()}, ${ChangementsAgenda.quandDit(
                debut,
                zone,
            )}$serie.$dans" +
                ReponsesAgenda.alerteFerie(b.date)
        }

        private suspend fun tache(
            b: Brouillon,
            energie: Energie,
        ): String {
            val echeance =
                b.date
                    .atTime(b.heure ?: FIN_DE_JOURNEE)
                    .atZone(zone)
                    .toInstant()
            depot.ajouter(
                NouvelleTache(
                    titre = b.titre.trim(),
                    categorieId = null,
                    echeance = echeance,
                    dureeMinutes = b.dureeMinutes ?: DUREE_TACHE,
                    importance = b.importance ?: IMPORTANCE_NORMALE,
                    energie = energie,
                    rappelMinutes =
                        b.rappelMinutes
                            ?: b.heure?.let {
                                app.brasdroit.domain.rappels.Rappels
                                    .avanceParDefaut(b.importance ?: IMPORTANCE_NORMALE)
                            },
                ),
                Instant.now(),
            )
            return "Tâche enregistrée : ${b.titre.trim()}, pour le ${ChangementsAgenda.quandDit(echeance, zone)}."
        }

        private companion object {
            const val ARRET_MS = 5_000L
            const val DUREE_RDV = 60
            const val DUREE_TACHE = 30
            const val IMPORTANCE_NORMALE = 3
            val FIN_DE_JOURNEE: LocalTime = LocalTime.of(18, 0)
        }
    }
