package app.brasdroit.navigation

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.brasdroit.R
import app.brasdroit.feature.aujourdhui.EcranAujourdhui
import app.brasdroit.feature.calendrier.EcranCalendrier
import app.brasdroit.feature.reglages.EcranReglages
import app.brasdroit.feature.taches.EcranTaches

private data class Onglet(
    val route: String,
    val libelle: String,
    val icone: Int,
)

private val ONGLETS =
    listOf(
        Onglet(Routes.AUJOURDHUI, "Aujourd'hui", R.drawable.ic_aujourdhui),
        Onglet(Routes.CALENDRIER, "Calendrier", R.drawable.ic_calendrier),
        Onglet(Routes.TACHES, "Tâches", R.drawable.ic_taches),
        Onglet(Routes.NOTES, "Notes", R.drawable.ic_notes),
        Onglet(Routes.REGLAGES, "Réglages", R.drawable.ic_reglages),
    )

/** Agenda complet et E-mails arriveront dans les phases suivantes. */
@Composable
fun NavigationPrincipale(
    widget: app.brasdroit.widget.WidgetViewModel =
        androidx.hilt.navigation.compose
            .hiltViewModel(),
) {
    val nav = rememberNavController()
    val routeCourante =
        nav
            .currentBackStackEntryAsState()
            .value
            ?.destination
            ?.route
    // Demande du widget (parler, ajouter un événement) : elle se traite sur l'écran Aujourd'hui.
    val demande by widget.demande.collectAsStateWithLifecycle()
    LaunchedEffect(demande) {
        if (demande != null && routeCourante != Routes.AUJOURDHUI) {
            nav.navigate(Routes.AUJOURDHUI) {
                popUpTo(Routes.AUJOURDHUI)
                launchSingleTop = true
            }
        }
    }
    Scaffold(
        bottomBar = {
            NavigationBar {
                ONGLETS.forEach { onglet ->
                    NavigationBarItem(
                        selected = routeCourante == onglet.route,
                        onClick = {
                            nav.navigate(onglet.route) {
                                popUpTo(Routes.AUJOURDHUI)
                                launchSingleTop = true
                            }
                        },
                        icon = { Icon(painterResource(onglet.icone), contentDescription = null) },
                        label = { Text(onglet.libelle) },
                    )
                }
            }
        },
    ) { interieur ->
        NavHost(navController = nav, startDestination = Routes.AUJOURDHUI) {
            composable(Routes.AUJOURDHUI) {
                EcranAujourdhui(Modifier.padding(interieur), onCalendrier = {
                    nav.navigate(Routes.CALENDRIER) {
                        popUpTo(Routes.AUJOURDHUI)
                        launchSingleTop = true
                    }
                })
            }
            composable(Routes.CALENDRIER) { EcranCalendrier(Modifier.padding(interieur)) }
            composable(Routes.TACHES) { EcranTaches(Modifier.padding(interieur)) }
            composable(Routes.NOTES) {
                app.brasdroit.feature.notes
                    .EcranNotes(Modifier.padding(interieur))
            }
            composable(Routes.REGLAGES) { EcranReglages(Modifier.padding(interieur)) }
        }
    }
    app.brasdroit.feature.abonnement
        .GardienAbonnement()
}
