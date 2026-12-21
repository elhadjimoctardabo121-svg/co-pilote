package app.brasdroit.feature.taches

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.toMutableStateList
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.zIndex
import app.brasdroit.data.taches.ChangementTache
import app.brasdroit.domain.planning.Energie
import app.brasdroit.domain.planning.Tache
import app.brasdroit.domain.voix.Confirmation
import app.brasdroit.domain.voix.ReponsesAgenda
import app.brasdroit.feature.activite.ChoixDate
import app.brasdroit.feature.activite.ChoixHeure
import app.brasdroit.feature.activite.Deroulant
import app.brasdroit.ui.theme.Espaces
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

/** Trois façons de ranger la liste. */
enum class Tri(
    val libelle: String,
) {
    ECHEANCE("Échéance"),
    PRIORITE("Priorité"),
    ORDRE("Mon ordre"),
}

private val PRIORITES = listOf("1 · faible", "2 · basse", "3 · normale", "4 · haute", "5 · urgente")
private val NIVEAUX =
    mapOf(
        Energie.ELEVEE to "Effort élevé",
        Energie.MOYENNE to "Effort moyen",
        Energie.FAIBLE to "Effort faible",
    )

@Composable
fun ChoixTri(
    tri: Tri,
    onTri: (Tri) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
        Tri.entries.forEach { t ->
            FilterChip(selected = t == tri, onClick = { onTri(t) }, label = { Text(t.libelle) })
        }
    }
}

/** Plus urgente d'abord, puis échéance la plus proche. */
fun parPriorite(liste: List<Tache>): List<Tache> =
    liste.sortedWith(compareByDescending<Tache> { it.importance }.thenBy { it.echeance ?: Instant.MAX })

/** L'ordre choisi à la main ; les tâches pas encore rangées viennent après, par échéance. */
fun parOrdre(liste: List<Tache>): List<Tache> =
    liste.sortedWith(compareBy<Tache> { it.ordre ?: Long.MAX_VALUE }.thenBy { it.echeance ?: Instant.MAX })

/**
 * Glisser-déposer : appui long sur une carte, puis glisser. L'ordre est enregistré au lâcher. Les cartes gardent
 * leurs boutons, donc rien n'oblige à glisser (accessibilité).
 */
fun LazyListScope.listeOrdonnee(
    taches: List<Tache>,
    onOrdre: (List<Long>) -> Unit,
    carte: @Composable (Tache) -> Unit,
) {
    item(key = "consigne") {
        Text("Appui long sur une tâche, puis glissez-la à sa place.", style = MaterialTheme.typography.bodySmall)
    }
    item(key = "liste-ordonnee") {
        ListeGlissable(taches, onOrdre, carte)
    }
}

@Composable
private fun ListeGlissable(
    taches: List<Tache>,
    onOrdre: (List<Long>) -> Unit,
    carte: @Composable (Tache) -> Unit,
) {
    val ordre = remember(taches) { taches.toMutableStateList() }
    var tenue by remember { mutableStateOf<Long?>(null) }
    var decalage by remember { mutableFloatStateOf(0f) }
    val hauteurs = remember { mutableMapOf<Long, Int>() }
    Column(verticalArrangement = Arrangement.spacedBy(Espaces.m)) {
        ordre.forEach { t ->
            val enMain = tenue == t.id
            Column(
                modifier =
                    Modifier
                        .zIndex(if (enMain) 1f else 0f)
                        .graphicsLayer { translationY = if (enMain) decalage else 0f }
                        .pointerInput(t.id) {
                            detectDragGesturesAfterLongPress(
                                onDragStart = {
                                    tenue = t.id
                                    decalage = 0f
                                },
                                onDragEnd = {
                                    tenue = null
                                    decalage = 0f
                                    onOrdre(ordre.map { it.id })
                                },
                                onDragCancel = {
                                    tenue = null
                                    decalage = 0f
                                },
                            ) { change, glisse ->
                                change.consume()
                                decalage += glisse.y
                                decalage = deplacer(ordre, t.id, decalage, hauteurs)
                            }
                        }.onGloballyPositioned { hauteurs[t.id] = it.size.height },
            ) { carte(t) }
        }
    }
}

/** Échange la carte tenue avec sa voisine dès qu'elle la dépasse de moitié ; renvoie le décalage restant. */
private fun deplacer(
    ordre: MutableList<Tache>,
    id: Long,
    decalage: Float,
    hauteurs: Map<Long, Int>,
): Float {
    val i = ordre.indexOfFirst { it.id == id }
    val voisin = if (decalage > 0) i + 1 else i - 1
    if (voisin !in ordre.indices) return decalage
    val pas = (hauteurs[ordre[voisin].id] ?: return decalage).toFloat()
    if (kotlin.math.abs(decalage) < pas / 2) return decalage
    ordre.add(voisin, ordre.removeAt(i))
    return if (decalage > 0) decalage - pas else decalage + pas
}

/** Modifier une tâche : titre, date et heure, priorité (urgence) et niveau d'effort. */
@Composable
fun DialogueModifier(
    t: Tache,
    zone: ZoneId,
    onEnregistrer: (ChangementTache) -> Unit,
    onFermer: () -> Unit,
) {
    val actuelle = t.echeance?.atZone(zone)
    var titre by remember { mutableStateOf(t.titre) }
    var date by remember { mutableStateOf(actuelle?.toLocalDate()) }
    var heure by remember { mutableStateOf<LocalTime?>(actuelle?.toLocalTime()) }
    var importance by remember { mutableStateOf(t.importance) }
    var energie by remember { mutableStateOf(t.energie) }
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text("Modifier la tâche") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Espaces.m),
            ) {
                OutlinedTextField(value = titre, onValueChange = { titre = it }, label = { Text("Titre") })
                ChoixDate(
                    "Échéance",
                    date,
                    { d -> d?.let { ReponsesAgenda.jourDit(it) } ?: "Sans date" },
                    aucune = "Sans date",
                ) {
                    date = it
                }
                if (date != null) {
                    ChoixHeure(
                        heure,
                        heure?.let { Confirmation.heureDite(it) } ?: "Dans la journée",
                        "Dans la journée",
                    ) {
                        heure = it
                    }
                }
                Deroulant("Priorité (urgence)", (1..PRIORITES.size).toList(), importance, { PRIORITES[it - 1] }) {
                    importance =
                        it
                }
                Deroulant("Niveau", Energie.entries, energie, { NIVEAUX.getValue(it) }) { energie = it }
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val echeance = date?.atTime(heure ?: LocalTime.of(HEURE_SANS_PRECISION, 0))?.atZone(zone)?.toInstant()
                onEnregistrer(ChangementTache(titre, echeance, importance, energie))
                onFermer()
            }) { Text("Enregistrer") }
        },
        dismissButton = { TextButton(onClick = onFermer) { Text("Fermer") } },
    )
}

private const val HEURE_SANS_PRECISION = 18
