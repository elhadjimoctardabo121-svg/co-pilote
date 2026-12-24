package app.brasdroit.feature.aujourdhui

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.abonnement.AbonnementDepot
import app.brasdroit.abonnement.FonctionReservee
import app.brasdroit.data.agenda.AgendaEcriture
import app.brasdroit.data.agenda.AgendaRepository
import app.brasdroit.data.taches.TacheRepository
import app.brasdroit.domain.langage.Source
import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Parametres
import app.brasdroit.domain.planning.Plan
import app.brasdroit.domain.planning.Planificateur
import app.brasdroit.domain.planning.Tache
import app.brasdroit.domain.voix.Commande
import app.brasdroit.domain.voix.Confirmation
import app.brasdroit.domain.voix.Reponse
import app.brasdroit.rappels.Programmateur
import app.brasdroit.reglages.ReglagesDepot
import app.brasdroit.voix.ChangementsVocaux
import app.brasdroit.voix.ContexteVocal
import app.brasdroit.voix.Ecoute
import app.brasdroit.voix.EtatEcoute
import app.brasdroit.voix.EtatModele
import app.brasdroit.voix.EtatVoix
import app.brasdroit.voix.ExecuteurCommande
import app.brasdroit.voix.ModeleVocal
import app.brasdroit.voix.ModeleVosk
import app.brasdroit.voix.Voix
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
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
private const val JE_CHERCHE = "Je cherche…"

@OptIn(ExperimentalCoroutinesApi::class)
@HiltViewModel
class AujourdhuiViewModel
    @Inject
    constructor(
        private val agenda: AgendaRepository,
        private val ecritureAgenda: AgendaEcriture,
        taches: TacheRepository,
        private val voix: Voix,
        private val executeur: ExecuteurCommande,
        private val ecoute: Ecoute,
        private val modele: ModeleVosk,
        private val changements: ChangementsVocaux,
        private val programmateur: Programmateur,
        private val reglages: ReglagesDepot,
        private val abonnement: AbonnementDepot,
    ) : ViewModel() {
        val parametres: Parametres get() = reglages.actuels.parametres()

        /** Heures et avances de rappel en vigueur (pour la cloche : prochains rappels). */
        val horaires get() = reglages.actuels.horaires()
        private val autorise = MutableStateFlow(agenda.autorise())

        /** Vrai si CO-PILOTE peut ajouter des événements à l'agenda du téléphone (donc à Google Agenda). */
        val ecritureAutorisee = MutableStateFlow(ecritureAgenda.peutEcrire())

        // L'abonnement à l'agenda du téléphone attend la permission (sinon SecurityException) :
        // on se réabonne dès qu'elle change. Les rendez-vous créés dans l'application, eux, sont toujours suivis.
        private val changementsAgenda = autorise.flatMapLatest { agenda.changements() }.onStart { emit(Unit) }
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
                changementsAgenda,
                autorise,
                horloge,
                reglages.flux,
            ) { liste, _, droit, maintenant, _ -> Entrees(liste, droit, maintenant) }
                .mapLatest { construire(it) }
                .stateIn(viewModelScope, SharingStarted.WhileSubscribed(PERIODE_HORLOGE_MS), null)

        val etatVoix: StateFlow<EtatVoix> = voix.etat

        private val _reponse = MutableStateFlow<String?>(null)

        /** Dernière phrase dite par l'assistant, gardée à l'écran pour ceux qui ne peuvent pas écouter. */
        val reponse: StateFlow<String?> = _reponse

        val etatEcoute: StateFlow<EtatEcoute> = ecoute.etat
        val partiel: StateFlow<String> = ecoute.partiel
        val etatModele: StateFlow<EtatModele> = modele.etat

        private val _confirmation = MutableStateFlow<Commande?>(null)

        /** Commande comprise à la voix, en attente d'un oui ou d'un non avant de toucher aux données. */
        val confirmation: StateFlow<Commande?> = _confirmation

        init {
            voix.preparer()
            // Les rappels suivent l'agenda et les tâches : on les recalcule à chaque changement.
            viewModelScope.launch {
                combine(
                    taches.actives(),
                    changementsAgenda,
                    autorise,
                    reglages.flux,
                ) { _, _, _, _ -> }
                    .collect { programmateur.reprogrammer() }
            }
        }

        fun permissionChangee() {
            // À chaque ouverture : tout synchroniser à chaque fois épuisait le quota de Google Agenda.
            val nouvelle = !autorise.value && agenda.autorise()
            if (nouvelle) agenda.synchroniser() else viewModelScope.launch { agenda.synchroniserSiUtile() }
            autorise.value = agenda.autorise()
            val peutEcrire = ecritureAgenda.peutEcrire()
            ecritureAutorisee.value = peutEcrire
            if (peutEcrire) {
                viewModelScope.launch {
                    // Les rendez-vous gardés dans CO-PILOTE faute d'autorisation partent dans l'agenda.
                    val envoyes = ecritureAgenda.pousserLocaux(parametres.zone, Instant.now())
                    if (envoyes > 0) _reponse.value = "$envoyes événement(s) envoyé(s) dans l'agenda du téléphone."
                }
            }
        }

        /** Commande tapée ou, plus tard, reconnue par la voix : même chemin, mêmes règles. */
        fun commander(texte: String) {
            val e = etat.value ?: return
            if (!abonnement.autorise(FonctionReservee.ASSISTANT)) return
            viewModelScope.launch {
                // Remplacé aussitôt par la réponse ; reste affiché si le modèle de langage doit réfléchir.
                _reponse.value = JE_CHERCHE
                val comprise = executeur.comprendre(texte)
                val ctx = ContexteVocal(e.plan, e.taches, Instant.now(), parametres.zone)
                // Un changement d'agenda trouvé est toujours confirmé, même tapé au clavier.
                val commande = changements.resoudre(comprise.commande, ctx)
                val confirmer = comprise.source == Source.MODELE && Confirmation.necessaire(commande)
                if (confirmer || commande is Commande.ChangerEvenement) {
                    demander(commande, texte)
                } else {
                    _reponse.value = executeur.executer(commande, ctx)
                }
            }
        }

        /** Coupe la voix et referme la bulle de réponse. */
        fun silence() {
            voix.silence()
            _reponse.value = null
        }

        /** Avancement du téléchargement du modèle vocal, en pourcentage. */
        val progressionModele = modele.progression

        /** Prépare le modèle vocal : importe le fichier choisi, ou le télécharge si [source] est `null`. */
        fun preparerModele(
            source: Uri?,
            choix: ModeleVocal = ModeleVocal.PETIT,
        ) {
            viewModelScope.launch { if (source == null) modele.telecharger(choix) else modele.importer(source) }
        }

        /** Qui écoute : le micro de l'assistant ou la carte « Ajouter un événement ». */
        val occupePar = ecoute.occupePar

        /** Appui sur le micro : écoute une phrase, ou interrompt l'écoute en cours. */
        fun micro() {
            // Quel que soit celui qui écoute (micro ou carte « Ajouter un événement »), ce bouton termine la dictée :
            // le texte va à celui qui l'a demandée.
            if (etatEcoute.value != EtatEcoute.INACTIVE && etatEcoute.value != EtatEcoute.ERREUR) {
                ecoute.terminer()
                return
            }
            if (etatModele.value != EtatModele.PRET) {
                _reponse.value =
                    "La voix se prépare encore : réessayez dans un instant."
                return
            }
            voix.silence()
            ecoute.demarrer { texte -> viewModelScope.launch { entendu(texte) } }
        }

        /** Texte reconnu par la voix : les commandes qui modifient des données passent par une confirmation. */
        private suspend fun entendu(texte: String) {
            val attente = _confirmation.value
            if (attente != null) {
                when (Confirmation.lire(texte)) {
                    Reponse.OUI -> appliquer(attente)
                    Reponse.NON -> repondre(false)
                    Reponse.AUTRE -> demander(attente, texte, mainsLibres = true)
                }
                return
            }
            _reponse.value = JE_CHERCHE
            val comprise = executeur.comprendre(texte)
            val commande =
                etat.value?.let { e ->
                    changements.resoudre(
                        comprise.commande,
                        ContexteVocal(e.plan, e.taches, Instant.now(), parametres.zone),
                    )
                } ?: comprise.commande
            // Une commande venue du modèle de langage est toujours confirmée si elle change des données.
            if (Confirmation.necessaire(commande)) {
                demander(commande, texte, mainsLibres = true)
            } else {
                appliquer(commande)
            }
        }

        private fun demander(
            commande: Commande,
            texte: String,
            mainsLibres: Boolean = false,
        ) {
            _confirmation.value = commande
            val phrase = "J'ai entendu « $texte ». ${Confirmation.question(commande)}"
            _reponse.value = phrase
            // Commande dite à la voix : une fois la question posée, on réécoute tout de suite le oui ou le non.
            val reecouter = { if (_confirmation.value != null && etatModele.value == EtatModele.PRET) micro() }
            voix.parler(phrase, if (mainsLibres) reecouter else null)
        }

        fun repondre(oui: Boolean) {
            val attente = _confirmation.value ?: return
            if (oui) {
                viewModelScope.launch { appliquer(attente) }
            } else {
                _confirmation.value = null
                dire("D'accord, j'annule.")
            }
        }

        private suspend fun appliquer(commande: Commande) {
            _confirmation.value = null
            val e = etat.value
            if (e == null) {
                _reponse.value = null
                return
            }
            val ctx = ContexteVocal(e.plan, e.taches, Instant.now(), parametres.zone)
            _reponse.value = executeur.executer(commande, ctx)
        }

        private fun dire(phrase: String) {
            _reponse.value = phrase
            voix.parler(phrase)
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
                            it.raison,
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
