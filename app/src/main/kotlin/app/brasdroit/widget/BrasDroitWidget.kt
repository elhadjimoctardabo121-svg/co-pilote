package app.brasdroit.widget

import android.content.Context
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalSize
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import androidx.glance.unit.ColorProvider
import app.brasdroit.MainActivity
import app.brasdroit.domain.modes.LigneWidget
import app.brasdroit.domain.modes.Mode
import app.brasdroit.domain.modes.Modes
import app.brasdroit.domain.modes.VueRapide
import app.brasdroit.domain.modes.Widget
import app.brasdroit.modes.ModeDepot
import app.brasdroit.rappels.PlanDuJour
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.Instant

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntree {
    fun plans(): PlanDuJour

    fun modes(): ModeDepot
}

private val NUIT = Color(0xFF16263B)
private val BLANC = Color(0xFFFFFFFF)
private val BEIGE = Color(0xFFF3EBDD)
private val BEIGE_FONCE = Color(0xFFE6D8BF)
private val ENCRE = Color(0xFF0E1A2B)

/** Ce que le widget sait au moment de se dessiner. */
private class Donnees(
    val vue: VueRapide?,
    val mode: Mode,
    val libelleMode: String,
    val lignes: List<LigneWidget>,
)

/** Widget d'accueil : ce qui est en cours ou à venir, la charge de la journée et le mode, en un coup d'œil. */
class BrasDroitWidget : GlanceAppWidget() {
    /** Deux présentations : le petit bandeau, et le grand widget qui ajoute la liste de ce qui reste aujourd'hui. */
    override val sizeMode = SizeMode.Responsive(setOf(PETIT, GRAND))

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val modes =
            EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntree::class.java).modes()
        provideContent {
            val compteur by modes.rafraichissements.collectAsState()
            val donnees by produceState<Donnees?>(null, compteur) { value = charger(context) }
            donnees?.let { Contenu(it) }
        }
    }

    private suspend fun charger(contexte: Context): Donnees {
        val entree = EntryPointAccessors.fromApplication(contexte.applicationContext, WidgetEntree::class.java)
        val maintenant = Instant.now()
        val zone = entree.plans().parametres.zone
        val actif = entree.modes().actif
        val mode = Modes.effectif(actif, maintenant)
        val plan = runCatching { entree.plans().calculer(maintenant).plan }.getOrNull()
        val vue = plan?.let { Widget.vue(it, maintenant, zone) }
        val lignes = plan?.let { Widget.agenda(it, maintenant, zone, LIGNES_MAX) }.orEmpty()
        return Donnees(vue, mode, Modes.libelle(mode, actif.jusqua.takeIf { mode != Mode.NORMAL }, zone), lignes)
    }

    @androidx.compose.runtime.Composable
    private fun Liste(lignes: List<LigneWidget>) {
        Spacer(GlanceModifier.height(8.dp))
        Text("Reste aujourd'hui", style = TextStyle(color = ColorProvider(BEIGE_FONCE), fontSize = 12.sp))
        if (lignes.isEmpty()) {
            Text("Rien d'autre de prévu.", style = TextStyle(color = ColorProvider(BLANC), fontSize = 13.sp))
        }
        lignes.forEach {
            Text(
                "${it.heure}  ${if (it.tache) "☐ " else ""}${it.titre}",
                style = TextStyle(color = ColorProvider(BLANC), fontSize = 13.sp),
                maxLines = 1,
            )
        }
    }

    @androidx.compose.runtime.Composable
    private fun Contenu(d: Donnees) {
        Column(
            modifier =
                GlanceModifier
                    .fillMaxSize()
                    .background(ColorProvider(NUIT))
                    .cornerRadius(16.dp)
                    .padding(12.dp),
        ) {
            Column(modifier = GlanceModifier.fillMaxWidth().clickable(actionStartActivity<MainActivity>())) {
                Text(
                    d.vue?.etiquette ?: "Bras droit",
                    style = TextStyle(color = ColorProvider(BEIGE_FONCE), fontSize = 12.sp),
                )
                Text(
                    d.vue?.titre ?: "Ouvrez l'application",
                    style = TextStyle(color = ColorProvider(BLANC), fontSize = 16.sp, fontWeight = FontWeight.Bold),
                    maxLines = 2,
                )
                d.vue?.let {
                    Text(
                        listOf(it.heure, it.charge).filter { s -> s.isNotBlank() }.joinToString(" · "),
                        style = TextStyle(color = ColorProvider(BEIGE), fontSize = 13.sp),
                        maxLines = 1,
                    )
                }
            }
            if (LocalSize.current.height >= GRAND.height) Liste(d.lignes)
            Spacer(GlanceModifier.height(8.dp))
            Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    d.libelleMode,
                    style = TextStyle(color = ColorProvider(BEIGE), fontSize = 12.sp),
                    modifier = GlanceModifier.defaultWeight(),
                    maxLines = 1,
                )
                Text(
                    if (d.mode == Mode.NORMAL) "Concentration 1 h" else "Reprendre",
                    style = TextStyle(color = ColorProvider(ENCRE), fontSize = 12.sp, fontWeight = FontWeight.Bold),
                    modifier =
                        GlanceModifier
                            .background(ColorProvider(BEIGE_FONCE))
                            .cornerRadius(12.dp)
                            .padding(horizontal = 10.dp, vertical = 6.dp)
                            .clickable(actionRunCallback<BasculerMode>()),
                )
            }
        }
    }
}

private val PETIT = DpSize(250.dp, 110.dp)
private val GRAND = DpSize(250.dp, 250.dp)
private const val LIGNES_MAX = 5

/** Bouton du widget : bascule entre le mode normal et une heure de concentration. */
class BasculerMode : ActionCallback {
    override suspend fun onAction(
        context: Context,
        glanceId: GlanceId,
        parameters: ActionParameters,
    ) {
        val modes =
            EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntree::class.java).modes()
        val maintenant = Instant.now()
        modes.definir(
            if (modes.effectif(maintenant) == Mode.NORMAL) {
                Modes.concentration(maintenant, MINUTES)
            } else {
                app.brasdroit.domain.modes
                    .ModeActif()
            },
        )
        modes.rafraichirWidget()
    }

    private companion object {
        const val MINUTES = 60L
    }
}

class BrasDroitWidgetReceiver : GlanceAppWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = BrasDroitWidget()
}
