package app.brasdroit.navigation

import androidx.compose.runtime.Composable
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import app.brasdroit.feature.aujourdhui.EcranAujourdhui

object Routes {
    const val AUJOURDHUI = "aujourdhui"
}

/** Pour l'instant une seule destination ; Agenda, Tâches et E-mails arrivent dans les phases suivantes. */
@Composable
fun NavigationPrincipale() {
    val nav = rememberNavController()
    NavHost(navController = nav, startDestination = Routes.AUJOURDHUI) {
        composable(Routes.AUJOURDHUI) { EcranAujourdhui() }
    }
}
