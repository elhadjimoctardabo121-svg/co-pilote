package app.brasdroit.feature.abonnement

import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.BuildConfig
import app.brasdroit.abonnement.AbonnementDepot
import app.brasdroit.abonnement.FonctionReservee
import app.brasdroit.domain.abonnement.EtatLicence
import app.brasdroit.domain.abonnement.Formule
import app.brasdroit.domain.abonnement.MessagesAbonnement
import app.brasdroit.modes.ModeDepot
import app.brasdroit.rappels.Programmateur
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject

/** Écran Abonnement : état, demande du code par WhatsApp (envoyée par l'utilisateur lui-même), activation. */
@HiltViewModel
class AbonnementViewModel
    @Inject
    constructor(
        private val depot: AbonnementDepot,
        private val modes: ModeDepot,
        private val programmateur: Programmateur,
    ) : ViewModel() {
        val etat: StateFlow<EtatLicence> = depot.etat
        val identifiant: String = depot.identifiant
        val requis: SharedFlow<FonctionReservee> = depot.requis

        private val _message = MutableStateFlow<Pair<Boolean, String>?>(null)

        /** Résultat de la dernière activation : (réussie, phrase). */
        val message: StateFlow<Pair<Boolean, String>?> = _message

        val paiement: String = BuildConfig.ABONNEMENT_PAIEMENT
        val ouvert: Boolean =
            BuildConfig.ABONNEMENT_PAIEMENT.isNotBlank() && BuildConfig.ABONNEMENT_WHATSAPP.isNotBlank()

        fun rafraichir() {
            depot.rafraichir()
        }

        /** Ouvre WhatsApp vers le vendeur avec la demande déjà écrite ; l'utilisateur l'envoie lui-même. */
        fun demande(
            f: Formule,
            reference: String,
        ): Intent {
            val texte = MessagesAbonnement.demande(f, identifiant, reference)
            val adresse = "https://wa.me/${BuildConfig.ABONNEMENT_WHATSAPP}?text=${Uri.encode(texte)}"
            return Intent(Intent.ACTION_VIEW, Uri.parse(adresse))
        }

        fun activer(texte: String) {
            val resultat = depot.activer(texte)
            _message.value = resultat
            if (resultat.first) {
                modes.rafraichirWidget()
                viewModelScope.launch(Dispatchers.IO) { programmateur.reprogrammer(Instant.now()) }
            }
        }
    }
