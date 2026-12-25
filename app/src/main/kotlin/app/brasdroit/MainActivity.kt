package app.brasdroit

import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import app.brasdroit.domain.reglages.Apparence
import app.brasdroit.langage.MoteurLocal
import app.brasdroit.navigation.NavigationPrincipale
import app.brasdroit.partage.PartageService
import app.brasdroit.reglages.ReglagesDepot
import app.brasdroit.ui.theme.BrasDroitTheme
import app.brasdroit.widget.DemandesWidget
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var moteur: MoteurLocal

    @Inject lateinit var ecoute: app.brasdroit.voix.Ecoute

    @Inject lateinit var reglages: ReglagesDepot

    @Inject lateinit var demandes: DemandesWidget

    @Inject lateinit var partage: PartageService

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        demandes.recevoir(intent?.getStringExtra(DemandesWidget.CLE))
        setContent {
            val r by reglages.flux.collectAsStateWithLifecycle()
            val sombre =
                when (r.apparence) {
                    Apparence.SOMBRE -> true
                    Apparence.CLAIRE -> false
                    Apparence.SYSTEME -> isSystemInDarkTheme()
                }
            // L'heure et les icônes du haut suivent l'apparence choisie dans CO-PILOTE, pas celle du téléphone : sinon
            // elles sont blanches sur fond beige, donc illisibles.
            DisposableEffect(sombre) {
                val barres = SystemBarStyle.auto(Color.TRANSPARENT, Color.TRANSPARENT) { sombre }
                enableEdgeToEdge(statusBarStyle = barres, navigationBarStyle = barres)
                onDispose {}
            }
            BrasDroitTheme(sombre = sombre) {
                NavigationPrincipale()
            }
        }
    }

    /** Le widget rouvre l'application déjà ouverte : sa demande (parler, ajouter un événement) est transmise. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        demandes.recevoir(intent.getStringExtra(DemandesWidget.CLE))
    }

    override fun onStart() {
        super.onStart()
        app.brasdroit.rappels.ServicePresence
            .demarrer(this)
        repos?.cancel()
        ecoute.preparer()
        partage.passer()
        lifecycleScope.launch { moteur.prechauffer() }
    }

    /**
     * Application quittée : après quelques minutes, on rend les 2 Go du modèle. Gardé en mémoire, il pousse le
     * téléphone à fermer CO-PILOTE, et les rappels en pâtissent. Un retour rapide ne coûte pas de rechargement.
     */
    override fun onStop() {
        super.onStop()
        ecoute.liberer()
        repos =
            portee.launch {
                delay(REPOS_MS)
                moteur.reposer()
            }
    }

    private companion object {
        const val REPOS_MS = 3 * 60_000L
        val portee = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        var repos: Job? = null
    }
}
