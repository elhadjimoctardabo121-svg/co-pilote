package app.brasdroit.feature.courriels

import android.content.Context
import android.content.Intent
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.abonnement.AbonnementDepot
import app.brasdroit.abonnement.FonctionReservee
import app.brasdroit.data.taches.NouvelleTache
import app.brasdroit.data.taches.TacheRepository
import app.brasdroit.domain.courriel.AnalyseCourriel
import app.brasdroit.domain.courriel.Proposition
import app.brasdroit.domain.planning.Energie
import app.brasdroit.gmail.EtatGmail
import app.brasdroit.gmail.GmailAcces
import app.brasdroit.gmail.GmailClient
import app.brasdroit.gmail.GmailRefuse
import app.brasdroit.gmail.ResultatConnexion
import app.brasdroit.reglages.ReglagesDepot
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.IOException
import java.time.Instant
import javax.inject.Inject

data class EtatCourriels(
    val propositions: List<Proposition> = emptyList(),
    val enCours: Boolean = false,
    val message: String? = null,
    val analyseFaite: Boolean = false,
)

/**
 * Analyse de la boîte de réception à la demande (pas en arrière-plan). Les propositions ne vivent qu'en mémoire :
 * aucun e-mail n'est enregistré. On ne retient que les identifiants des messages déjà traités, pour ne pas les
 * reproposer. Une tâche n'est créée que sur un clic explicite de l'utilisateur.
 */
@HiltViewModel
class CourrielsViewModel
    @Inject
    constructor(
        @ApplicationContext contexte: Context,
        private val acces: GmailAcces,
        private val client: GmailClient,
        private val taches: TacheRepository,
        private val reglages: ReglagesDepot,
        private val abonnement: AbonnementDepot,
    ) : ViewModel() {
        private val traites = contexte.getSharedPreferences("courriels", Context.MODE_PRIVATE)
        private val _etat = MutableStateFlow(EtatCourriels())
        val etat: StateFlow<EtatCourriels> = _etat
        val statut: StateFlow<EtatGmail> = acces.statut
        val comptes: StateFlow<List<String>> = acces.comptes

        fun intentionConnexion(): Intent = acces.intentionConnexion()

        /** Retour du navigateur ; [retour] vide quand l'onglet Google a été fermé avant la fin. */
        fun apresConnexion(retour: Intent?) {
            viewModelScope.launch {
                val resultat = retour?.let { acces.terminerConnexion(it) } ?: ResultatConnexion.ANNULEE
                _etat.update { it.copy(message = MessagesConnexion.apres(resultat)) }
            }
        }

        fun retirer(compte: String) {
            viewModelScope.launch {
                acces.deconnecter(compte)
                _etat.value = EtatCourriels()
            }
        }

        fun analyser() {
            if (_etat.value.enCours) return
            if (!abonnement.autorise(FonctionReservee.GMAIL)) return
            _etat.update { it.copy(enCours = true, message = null) }
            viewModelScope.launch {
                val resultat =
                    try {
                        val maintenant = Instant.now()
                        val deja = traites.getStringSet(CLE, emptySet()).orEmpty()
                        val courriels = client.recents().filter { it.id !in deja }
                        val zone = reglages.actuels.parametres().zone
                        EtatCourriels(AnalyseCourriel.analyser(courriels, maintenant, zone), analyseFaite = true)
                    } catch (_: GmailRefuse) {
                        EtatCourriels(message = "Gmail a refusé l'accès : reconnectez-vous.")
                    } catch (_: IOException) {
                        EtatCourriels(message = "Gmail est injoignable (réseau ?). Rien n'a été modifié.")
                    }
                _etat.value = resultat
            }
        }

        /** Confirmation explicite : seule cette action crée une tâche à partir d'un e-mail. */
        fun ajouter(p: Proposition) {
            viewModelScope.launch {
                taches.ajouter(
                    NouvelleTache(p.titre, null, p.echeance, DUREE_MIN, p.importance, Energie.MOYENNE),
                    Instant.now(),
                )
                ecarter(p)
            }
        }

        fun ignorer(p: Proposition) = ecarter(p)

        private fun ecarter(p: Proposition) {
            val ids = (traites.getStringSet(CLE, emptySet()).orEmpty() + p.courrielId).toList().takeLast(MAX_MEMOIRE)
            traites.edit().putStringSet(CLE, ids.toSet()).apply()
            _etat.update { e -> e.copy(propositions = e.propositions - p) }
        }

        private companion object {
            const val CLE = "ids"
            const val DUREE_MIN = 30
            const val MAX_MEMOIRE = 500
        }
    }
