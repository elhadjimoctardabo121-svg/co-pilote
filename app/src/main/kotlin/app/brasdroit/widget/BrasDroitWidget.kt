package app.brasdroit.widget

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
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
import androidx.glance.action.clickable
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.SizeMode
import androidx.glance.appwidget.action.ActionCallback
import androidx.glance.appwidget.action.actionRunCallback
import androidx.glance.appwidget.action.actionStartActivity
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.RowScope
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.width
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
import app.brasdroit.domain.reglages.Apparence
import app.brasdroit.modes.ModeDepot
import app.brasdroit.rappels.PlanDuJour
import app.brasdroit.reglages.ReglagesDepot
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntree {
    fun plans(): PlanDuJour

    fun modes(): ModeDepot

    fun reglages(): ReglagesDepot

    fun abonnement(): app.brasdroit.abonnement.AbonnementDepot
}

private val NUIT = Color(0xFF16263B)

/** Couleurs du widget, selon l'apparence choisie dans l'application (sombre par défaut). */
private class Couleurs(
    val fond: Color,
    val carte: Color,
    val texte: Color,
    val doux: Color,
    val etiquette: Color,
    val accent: Color,
    val surAccent: Color,
    val urgent: Color,
)

private val SOMBRE =
    Couleurs(
        fond = Color(0xFF0E1A2B),
        carte = Color(0xFF16263B),
        texte = Color(0xFFFFFFFF),
        doux = Color(0xFFC9D2DE),
        etiquette = Color(0xFFE6D8BF),
        accent = Color(0xFFF3EBDD),
        surAccent = Color(0xFF0E1A2B),
        urgent = Color(0xFFF2B66D),
    )

private val CLAIRE =
    Couleurs(
        fond = Color(0xFFF3EBDD),
        carte = Color(0xFFFFFFFF),
        texte = Color(0xFF0E1A2B),
        doux = Color(0xFF4A5566),
        etiquette = Color(0xFF5A4A2E),
        accent = Color(0xFF0E1A2B),
        surAccent = Color(0xFFFFFFFF),
        urgent = Color(0xFF9A4F00),
    )

/** Ce que le widget sait au moment de se dessiner. */
private class Donnees(
    val date: String,
    val vue: VueRapide?,
    val mode: Mode,
    val libelleMode: String,
    val lignes: List<LigneWidget>,
    val chiffres: List<Pair<String, String>>,
    val urgentes: Int,
    val couleurs: Couleurs,
    val ouvert: Boolean = true,
)

/**
 * Widget d'accueil (modèle A) : la date, ce qui est en cours ou vient ensuite, les chiffres du jour, ce qui reste,
 * et trois gestes : parler à CO-PILOTE, ajouter un événement, une heure de concentration.
 */
class BrasDroitWidget : GlanceAppWidget() {
    override val sizeMode = SizeMode.Responsive(setOf(PETIT, MOYEN, GRAND))

    override suspend fun provideGlance(
        context: Context,
        id: GlanceId,
    ) {
        val modes =
            EntryPointAccessors.fromApplication(context.applicationContext, WidgetEntree::class.java).modes()
        provideContent {
            val compteur by modes.rafraichissements.collectAsState()
            val donnees by produceState<Donnees?>(null, compteur) { value = charger(context) }
            donnees?.let { Contenu(it, context) }
        }
    }

    private suspend fun charger(contexte: Context): Donnees {
        val entree = EntryPointAccessors.fromApplication(contexte.applicationContext, WidgetEntree::class.java)
        val maintenant = Instant.now()
        val zone = entree.plans().parametres.zone
        val actif = entree.modes().actif
        val mode = Modes.effectif(actif, maintenant)
        val jour = runCatching { entree.plans().calculer(maintenant) }.getOrNull()
        val plan = jour?.plan
        val urgentes = jour?.taches?.count { it.importance >= IMPORTANCE_URGENTE } ?: 0
        val libre = plan?.creneauxLibres?.filter { it.fin.isAfter(maintenant) }?.sumOf { it.minutes } ?: 0L
        val chiffres =
            listOf(
                "${plan?.evenements?.count { !it.toutLaJournee } ?: 0}" to "rdv",
                "${jour?.taches?.size ?: 0}" to "tâches",
                "$urgentes" to "urgentes",
                (if (libre >= MINUTES_HEURE) "${libre / MINUTES_HEURE} h" else "$libre min") to "libre",
            )
        return Donnees(
            date =
                maintenant
                    .atZone(
                        zone,
                    ).format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH))
                    .uppercase(Locale.FRENCH),
            vue = plan?.let { Widget.vue(it, maintenant, zone) },
            mode = mode,
            libelleMode = Modes.libelle(mode, actif.jusqua.takeIf { mode != Mode.NORMAL }, zone),
            lignes = plan?.let { Widget.agenda(it, maintenant, zone, LIGNES_MAX) }.orEmpty(),
            chiffres = chiffres,
            urgentes = urgentes,
            couleurs = couleurs(contexte, entree.reglages().actuels.apparence),
            ouvert = entree.abonnement().actif(),
        )
    }

    @androidx.compose.runtime.Composable
    private fun Contenu(
        d: Donnees,
        contexte: Context,
    ) {
        val c = d.couleurs
        val taille = LocalSize.current
        Column(
            modifier =
                GlanceModifier
                    .fillMaxSize()
                    .background(
                        ColorProvider(c.fond),
                    ).cornerRadius(20.dp)
                    .padding(12.dp),
        ) {
            Text(
                d.date,
                style = TextStyle(color = ColorProvider(c.etiquette), fontSize = 11.sp, fontWeight = FontWeight.Bold),
            )
            Spacer(GlanceModifier.height(6.dp))
            if (!d.ouvert) {
                Ferme(d, contexte)
                return@Column
            }
            Prochain(d, contexte)
            if (taille.height >= MOYEN.height) {
                Column(modifier = GlanceModifier.fillMaxWidth().padding(top = 8.dp)) { Chiffres(d) }
            }
            if (taille.height >= GRAND.height) Liste(d)
            Spacer(GlanceModifier.defaultWeight())
            Gestes(d, contexte)
        }
    }

    /** Widget réservé aux abonnés : une seule carte, qui ouvre l'application (bandeau « Renouveler »). */
    @androidx.compose.runtime.Composable
    private fun Ferme(
        d: Donnees,
        contexte: Context,
    ) {
        val c = d.couleurs
        Column(
            modifier =
                GlanceModifier
                    .fillMaxWidth()
                    .background(ColorProvider(c.accent))
                    .cornerRadius(16.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clickable(actionStartActivity(ouvrir(contexte, null))),
        ) {
            Text(
                "ABONNEMENT",
                style = TextStyle(color = ColorProvider(c.surAccent), fontSize = 10.sp, fontWeight = FontWeight.Bold),
            )
            Text(
                "Le widget est réservé aux abonnés. Touchez pour renouveler.",
                style = TextStyle(color = ColorProvider(c.surAccent), fontSize = 14.sp, fontWeight = FontWeight.Bold),
                maxLines = 3,
            )
        }
    }

    @androidx.compose.runtime.Composable
    private fun Prochain(
        d: Donnees,
        contexte: Context,
    ) {
        val c = d.couleurs
        Column(
            modifier =
                GlanceModifier
                    .fillMaxWidth()
                    .background(ColorProvider(c.accent))
                    .cornerRadius(16.dp)
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .clickable(actionStartActivity(ouvrir(contexte, null))),
        ) {
            Text(
                (d.vue?.etiquette ?: "CO-PILOTE").uppercase(Locale.FRENCH),
                style = TextStyle(color = ColorProvider(c.surAccent), fontSize = 10.sp, fontWeight = FontWeight.Bold),
            )
            Text(
                d.vue?.titre ?: "Ouvrez l'application",
                style = TextStyle(color = ColorProvider(c.surAccent), fontSize = 16.sp, fontWeight = FontWeight.Bold),
                maxLines = 2,
            )
            d.vue?.heure?.takeIf { it.isNotBlank() }?.let {
                Text(it, style = TextStyle(color = ColorProvider(c.surAccent), fontSize = 12.sp), maxLines = 1)
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Chiffres(d: Donnees) {
        val c = d.couleurs
        Row(modifier = GlanceModifier.fillMaxWidth()) {
            d.chiffres.forEachIndexed { i, (valeur, libelle) ->
                val urgent = i == 2 && d.urgentes > 0
                Column(
                    modifier =
                        GlanceModifier
                            .defaultWeight()
                            .background(
                                ColorProvider(c.carte),
                            ).cornerRadius(12.dp)
                            .padding(6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        valeur,
                        style =
                            TextStyle(
                                color = ColorProvider(if (urgent) c.urgent else c.texte),
                                fontSize = 16.sp,
                                fontWeight = FontWeight.Bold,
                            ),
                    )
                    Text(libelle, style = TextStyle(color = ColorProvider(c.doux), fontSize = 10.sp))
                }
                if (i < d.chiffres.lastIndex) Spacer(GlanceModifier.width(4.dp))
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Liste(d: Donnees) {
        // Glance : 10 éléments au plus par colonne ; la liste a donc sa propre colonne (4 lignes au plus).
        val c = d.couleurs
        Column(modifier = GlanceModifier.fillMaxWidth().padding(top = 8.dp)) {
            Text(
                "RESTE AUJOURD'HUI",
                style = TextStyle(color = ColorProvider(c.etiquette), fontSize = 10.sp, fontWeight = FontWeight.Bold),
            )
            if (d.lignes.isEmpty()) {
                Text(
                    "Rien d'autre de prévu.",
                    style = TextStyle(color = ColorProvider(c.texte), fontSize = 13.sp),
                )
            }
            d.lignes.forEach {
                Text(
                    "${it.heure}  ${if (it.tache) "☐ " else ""}${it.titre}",
                    style = TextStyle(color = ColorProvider(c.texte), fontSize = 13.sp),
                    maxLines = 1,
                )
            }
        }
    }

    @androidx.compose.runtime.Composable
    private fun Gestes(
        d: Donnees,
        contexte: Context,
    ) {
        val c = d.couleurs
        Row(modifier = GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Bouton("🎙 Parler", c.accent, c.surAccent, actionStartActivity(ouvrir(contexte, DemandesWidget.MICRO)))
            Spacer(GlanceModifier.width(6.dp))
            Bouton("+ Événement", c.carte, c.texte, actionStartActivity(ouvrir(contexte, DemandesWidget.EVENEMENT)))
            Spacer(GlanceModifier.width(6.dp))
            Bouton(
                if (d.mode == Mode.NORMAL) "Concentration" else "Reprendre",
                c.carte,
                c.texte,
                actionRunCallback<BasculerMode>(),
            )
        }
    }

    @androidx.compose.runtime.Composable
    private fun RowScope.Bouton(
        texte: String,
        fond: Color,
        encre: Color,
        action: androidx.glance.action.Action,
    ) {
        Text(
            texte,
            style = TextStyle(color = ColorProvider(encre), fontSize = 12.sp, fontWeight = FontWeight.Bold),
            maxLines = 1,
            modifier =
                GlanceModifier
                    .defaultWeight()
                    .background(ColorProvider(fond))
                    .cornerRadius(14.dp)
                    .padding(horizontal = 8.dp, vertical = 8.dp)
                    .clickable(action),
        )
    }
}

private fun ouvrir(
    contexte: Context,
    demande: String?,
): Intent =
    Intent(contexte, MainActivity::class.java)
        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        .also { if (demande != null) it.putExtra(DemandesWidget.CLE, demande) }

private fun couleurs(
    contexte: Context,
    apparence: Apparence,
): Couleurs =
    when (apparence) {
        Apparence.SOMBRE -> SOMBRE
        Apparence.CLAIRE -> CLAIRE
        Apparence.SYSTEME -> {
            val nuit = contexte.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
            if (nuit == Configuration.UI_MODE_NIGHT_YES) SOMBRE else CLAIRE
        }
    }

private val PETIT = DpSize(250.dp, 110.dp)
private val MOYEN = DpSize(250.dp, 180.dp)
private val GRAND = DpSize(250.dp, 280.dp)
private const val LIGNES_MAX = 4
private const val IMPORTANCE_URGENTE = 4
private const val MINUTES_HEURE = 60L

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
