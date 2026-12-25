package app.brasdroit.feature.taches

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.domain.planning.Phrases
import app.brasdroit.domain.planning.Tache
import app.brasdroit.feature.aujourdhui.Chiffre
import app.brasdroit.feature.aujourdhui.Chiffres
import app.brasdroit.feature.aujourdhui.Etiquette
import app.brasdroit.feature.commun.BandeauAnnuler
import app.brasdroit.feature.commun.Pastilles
import app.brasdroit.feature.commun.SectionFiche
import app.brasdroit.feature.partage.CartePersonnes
import app.brasdroit.feature.partage.LignePartage
import app.brasdroit.ui.theme.Espaces
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

/** Filtre par période (aucune catégorie : l'application reste neutre). */
private enum class Periode(
    val libelle: String,
) {
    TOUTES("Toutes"),
    AUJOURDHUI("Aujourd'hui"),
    SEMAINE("Cette semaine"),
    SANS_DATE("Sans date"),
}

private const val IMPORTANCE_URGENTE = 4

/** Tâches, modèle A : « Nouvelle tâche », chiffres, période, tri, puis les tâches rangées par moment. */
@Composable
fun EcranTaches(
    modifier: Modifier = Modifier,
    viewModel: TachesViewModel = hiltViewModel(),
) {
    val taches by viewModel.taches.collectAsStateWithLifecycle()
    val faites by viewModel.faitesAujourdhui.collectAsStateWithLifecycle()
    val annulable by viewModel.annulable.collectAsStateWithLifecycle()
    var periode by rememberSaveable { mutableStateOf(Periode.TOUTES) }
    var tri by rememberSaveable { mutableStateOf(Tri.ECHEANCE) }
    var fiche by remember { mutableStateOf<Tache?>(null) }
    var nouvelle by remember { mutableStateOf(false) }
    val zone = viewModel.zone
    val maintenant = Instant.now()
    Box(modifier = modifier.fillMaxSize().padding(horizontal = Espaces.l)) {
        val liste = taches
        LazyColumn(verticalArrangement = Arrangement.spacedBy(Espaces.l), modifier = Modifier.fillMaxSize()) {
            item { EnTete(zone) { nouvelle = true } }
            item { CartePersonnes() }
            if (liste == null) {
                item { Text("Chargement…") }
            } else {
                item { Chiffres(chiffres(liste, faites, maintenant)) }
                item {
                    SectionFiche(
                        "Période",
                    ) { Pastilles(Periode.entries, periode, { it.libelle }) { periode = it } }
                }
                item { SectionFiche("Trier par") { Pastilles(Tri.entries, tri, { it.libelle }) { tri = it } } }
                val choisies = filtrer(liste, periode, maintenant, zone)
                if (choisies.isEmpty()) item { Text("Aucune tâche ici. Touchez « + Nouvelle tâche ».") }
                val carte: @Composable (Tache) -> Unit = { t ->
                    CarteTache(t, zone, viewModel, onModifier = { fiche = t })
                }
                if (tri == Tri.ORDRE) {
                    listeOrdonnee(parOrdre(choisies), viewModel::ordonner, carte)
                } else {
                    sections(choisies, tri, maintenant, zone, carte)
                }
            }
            item { Spacer(Modifier.size(96.dp)) }
        }
        BandeauAnnuler(
            annulable,
            viewModel::annuler,
            viewModel::oublier,
            Modifier.align(Alignment.BottomCenter).padding(bottom = Espaces.l),
        )
    }
    if (nouvelle) FicheTache(null, zone, viewModel::creer) { nouvelle = false }
    fiche?.let { t -> FicheTache(t, zone, { viewModel.modifier(t.id, it) }) { fiche = null } }
}

@Composable
private fun EnTete(
    zone: ZoneId,
    onNouvelle: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth().padding(top = Espaces.l), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Etiquette(LocalDate.now(zone).format(DateTimeFormatter.ofPattern("EEEE d MMMM", Locale.FRENCH)))
            Text("Tâches", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
        }
        Button(onClick = onNouvelle) { Text("+ Nouvelle tâche") }
    }
}

private fun chiffres(
    liste: List<Tache>,
    faites: Int,
    maintenant: Instant,
): List<Chiffre> {
    val urgentes = liste.filter { it.importance >= IMPORTANCE_URGENTE }
    val retard = liste.filter { it.echeance?.isBefore(maintenant) == true }
    return listOf(
        Chiffre("${liste.size}", "à faire", false, "Tâches à faire", liste.map { it.titre }),
        Chiffre("${urgentes.size}", "urgentes", urgentes.isNotEmpty(), "Tâches urgentes", urgentes.map { it.titre }),
        Chiffre("${retard.size}", "en retard", false, "Tâches en retard", retard.map { it.titre }),
        Chiffre("$faites", "faites", false, "Faites aujourd'hui", listOf("$faites tâche(s) terminée(s) aujourd'hui.")),
    )
}

private fun filtrer(
    liste: List<Tache>,
    periode: Periode,
    maintenant: Instant,
    zone: ZoneId,
): List<Tache> {
    val aujourdhui = maintenant.atZone(zone).toLocalDate()
    val dimanche = aujourdhui.with(TemporalAdjusters.nextOrSame(java.time.DayOfWeek.SUNDAY))
    return liste.filter { t ->
        val jour = t.echeance?.atZone(zone)?.toLocalDate()
        when (periode) {
            Periode.TOUTES -> true
            Periode.AUJOURDHUI -> jour != null && !jour.isAfter(aujourdhui)
            Periode.SEMAINE -> jour != null && !jour.isAfter(dimanche)
            Periode.SANS_DATE -> jour == null
        }
    }
}

/** Les tâches rangées par moment : en retard ou aujourd'hui, cette semaine, plus tard, sans date. */
private fun LazyListScope.sections(
    liste: List<Tache>,
    tri: Tri,
    maintenant: Instant,
    zone: ZoneId,
    carte: @Composable (Tache) -> Unit,
) {
    val aujourdhui = maintenant.atZone(zone).toLocalDate()
    val dimanche = aujourdhui.with(TemporalAdjusters.nextOrSame(java.time.DayOfWeek.SUNDAY))
    val groupes =
        liste.groupBy { t ->
            val jour = t.echeance?.atZone(zone)?.toLocalDate()
            when {
                jour == null -> "Sans date"
                !jour.isAfter(aujourdhui) -> "Aujourd'hui"
                !jour.isAfter(dimanche) -> "Cette semaine"
                else -> "Plus tard"
            }
        }
    listOf("Aujourd'hui", "Cette semaine", "Plus tard", "Sans date").forEach { nom ->
        val dans = groupes[nom].orEmpty()
        if (dans.isNotEmpty()) {
            item(key = "titre-$nom") { Etiquette("$nom · ${dans.size}") }
            val triees = if (tri == Tri.PRIORITE) parPriorite(dans) else dans.sortedBy { it.echeance ?: Instant.MAX }
            items(triees, key = { it.id }) { carte(it) }
        }
    }
}

/** Une tâche : titre, quand et quels rappels, priorité ; Fait, Demain, Modifier. */
@Composable
private fun CarteTache(
    t: Tache,
    zone: ZoneId,
    vm: TachesViewModel,
    onModifier: () -> Unit,
) {
    val urgente = t.importance >= IMPORTANCE_URGENTE
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border =
            BorderStroke(
                1.dp,
                if (urgente) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outlineVariant,
            ),
        shape = RoundedCornerShape(18.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(t.titre, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text(
                        quand(t, zone),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (urgente) MaterialTheme.colorScheme.tertiary else Color.Unspecified,
                    )
                }
                Text(
                    PRIORITE[t.importance] ?: "",
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (urgente) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary,
                )
            }
            LignePartage(t.id)
            Row(horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
                Button(onClick = { vm.terminer(t.id) }, modifier = Modifier.weight(1f)) { Text("Fait") }
                OutlinedButton(
                    onClick = { vm.reporterADemain(t.id) },
                    modifier = Modifier.weight(1f),
                ) { Text("Demain") }
                OutlinedButton(onClick = onModifier, modifier = Modifier.weight(1f)) { Text("Modifier") }
            }
        }
    }
}

private val PRIORITE =
    mapOf(
        1 to "1 · faible",
        2 to "2 · faible",
        3 to "3 · normale",
        4 to "4 · haute",
        5 to "5 · urgente",
    )

/** « 20:00 · rappels 19:00, 19:30, 20:00 », « jeudi · sans rappel », « relance toutes les 30 min ». */
private fun quand(
    t: Tache,
    zone: ZoneId,
): String {
    val e = t.echeance ?: return "sans date · relance toutes les 30 min jusqu'à « fait »"
    val jour = Phrases.echeance(e, Instant.now(), zone)
    val r =
        t.rappelMinutes?.let {
            app.brasdroit.domain.rappels.Rappels
                .avanceDeTache(t.importance, it)
        }
            ?: return "$jour · sans heure : annoncée le jour même seulement"
    if (r < 0) return "$jour · sans rappel"
    val heures =
        generateSequence(r.toLong()) { it - PAS }
            .takeWhile { it > 0 }
            .map { Phrases.heure(e.minusSeconds(it * SECONDES), zone) }
            .toList() + Phrases.heure(e, zone)
    return "$jour · rappels ${heures.joinToString(", ")}"
}

private const val PAS = 30L
private const val SECONDES = 60L
