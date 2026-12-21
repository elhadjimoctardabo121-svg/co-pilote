package app.brasdroit

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import app.brasdroit.langage.MoteurLocal
import app.brasdroit.navigation.NavigationPrincipale
import app.brasdroit.ui.theme.BrasDroitTheme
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

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            BrasDroitTheme {
                NavigationPrincipale()
            }
        }
    }

    override fun onStart() {
        super.onStart()
        repos?.cancel()
        lifecycleScope.launch { moteur.prechauffer() }
    }

    /**
     * Application quittée : après quelques minutes, on rend les 2 Go du modèle. Gardé en mémoire, il pousse le
     * téléphone à fermer CO-PILOTE, et les rappels en pâtissent. Un retour rapide ne coûte pas de rechargement.
     */
    override fun onStop() {
        super.onStop()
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
