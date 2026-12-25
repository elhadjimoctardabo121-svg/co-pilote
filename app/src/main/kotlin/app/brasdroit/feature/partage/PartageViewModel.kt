package app.brasdroit.feature.partage

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.abonnement.AbonnementDepot
import app.brasdroit.abonnement.FonctionReservee
import app.brasdroit.data.db.LienDao
import app.brasdroit.data.db.PartageDao
import app.brasdroit.data.partage.RegistreRoom
import app.brasdroit.data.partage.versDomaine
import app.brasdroit.data.taches.ChangementTache
import app.brasdroit.data.taches.NouvelleTache
import app.brasdroit.data.taches.TacheRepository
import app.brasdroit.domain.partage.Echanges
import app.brasdroit.domain.partage.Entree
import app.brasdroit.domain.partage.EtatLien
import app.brasdroit.domain.partage.Liaisons
import app.brasdroit.domain.partage.Partage
import app.brasdroit.domain.partage.PhrasesPartage
import app.brasdroit.partage.PartageService
import app.brasdroit.partage.ReponsesPartage
import app.brasdroit.rappels.Programmateur
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/** Une personne, avec tout ce qu'on s'est confié. */
data class Personne(
    val id: Long,
    val nom: String,
    val etat: EtatLien,
    val resume: String,
    val partages: List<Partage>,
)

/** Les outils du partage, réunis pour l'écran. */
class OutilsPartage
    @Inject
    constructor(
        val service: PartageService,
        val liaisons: Liaisons,
        val echanges: Echanges,
        val reponses: ReponsesPartage,
        val registre: RegistreRoom,
    )

/** « Mes personnes » : lier, confier, répondre, retirer. */
@HiltViewModel
class PartageViewModel
    @Inject
    constructor(
        personnes: LienDao,
        partages: PartageDao,
        private val outils: OutilsPartage,
        private val taches: TacheRepository,
        private val programmateur: Programmateur,
        private val abonnement: AbonnementDepot,
    ) : ViewModel() {
        val disponible: Boolean = outils.service.disponible
        val monNom: String get() = outils.registre.monNom

        val personnes: StateFlow<List<Personne>> =
            combine(personnes.personnes(), partages.partagesSuivis()) { liens, tous ->
                val parLien = tous.map { it.versDomaine() }.groupBy { it.lienId }
                liens.map { l ->
                    val etat = EtatLien.valueOf(l.etat)
                    val siens = parLien[l.id].orEmpty()
                    Personne(l.id, l.nom, etat, PhrasesPartage.etat(etat, siens), siens)
                }
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(DELAI_ARRET_MS), emptyList())

        /** Crée le code ; [suite] le reçoit pour l'envoyer, ou `null` s'il y a trop de personnes. */
        fun inviter(
            monNom: String,
            nom: String,
            suite: (String?) -> Unit,
        ) {
            outils.registre.monNom = monNom.trim()
            viewModelScope.launch {
                suite(outils.liaisons.inviter(nom, Instant.now()))
                outils.service.passer()
            }
        }

        fun code(
            id: Long,
            suite: (String?) -> Unit,
        ) {
            viewModelScope.launch { suite(outils.liaisons.code(id)) }
        }

        /** Entre le code reçu ; [suite] reçoit la raison d'un refus, ou `null` si c'est fait. */
        fun entrer(
            monNom: String,
            texte: String,
            suite: (String?) -> Unit,
        ) {
            outils.registre.monNom = monNom.trim()
            viewModelScope.launch {
                when (val e = outils.liaisons.entrer(texte, Instant.now())) {
                    is Entree.Refusee -> suite(e.raison)
                    Entree.Faite -> {
                        suite(null)
                        outils.service.passer()
                    }
                }
            }
        }

        fun renommer(
            id: Long,
            nom: String,
        ) {
            viewModelScope.launch { outils.liaisons.renommer(id, nom) }
        }

        fun retirer(id: Long) {
            viewModelScope.launch {
                outils.liaisons.retirer(id, Instant.now())
                outils.service.passer()
            }
        }

        /** Vrai si l'on peut confier ; sinon l'écran propose de s'abonner. Recevoir reste gratuit. */
        fun peutConfier(): Boolean = abonnement.autorise(FonctionReservee.PARTAGE)

        /** Confie une tâche existante ; [suite] reçoit la raison d'un refus, ou `null` si c'est fait. */
        fun confier(
            tacheId: Long,
            lienId: Long,
            suite: (String?) -> Unit,
        ) {
            viewModelScope.launch {
                suite(outils.echanges.confier(tacheId, lienId, Instant.now()))
                outils.service.passer()
            }
        }

        /** Crée la tâche ici, puis la confie. */
        fun creerEtConfier(
            c: ChangementTache,
            lienId: Long,
            suite: (String?) -> Unit,
        ) {
            viewModelScope.launch {
                val duree = c.dureeMinutes ?: DUREE_PAR_DEFAUT
                val nouvelle =
                    NouvelleTache(c.titre, null, c.echeance, duree, c.importance, c.energie, c.rappelMinutes)
                val id = taches.ajouter(nouvelle, Instant.now())
                programmateur.reprogrammer()
                confier(id, lienId, suite)
            }
        }

        fun reprendre(partageId: Long) {
            viewModelScope.launch {
                outils.echanges.reprendre(partageId, Instant.now())
                outils.service.passer()
            }
        }

        fun repondre(
            partageId: Long,
            accepte: Boolean,
        ) {
            outils.reponses.repondre(partageId, accepte)
        }

        private companion object {
            const val DELAI_ARRET_MS = 5_000L
            const val DUREE_PAR_DEFAUT = 30
        }
    }
