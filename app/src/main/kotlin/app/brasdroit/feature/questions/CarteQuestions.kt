package app.brasdroit.feature.questions

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.domain.banque.QuestionBanque
import app.brasdroit.feature.activite.Deroulant
import app.brasdroit.ui.theme.Espaces
import kotlinx.coroutines.delay

private const val DEFILEMENT_MS = 6_000L

/**
 * Sous « Touchez le micro et parlez » : trois questions du secteur choisi, renouvelées chaque jour, qui défilent
 * d'elles-mêmes. Toucher une question la pose comme si elle avait été dite. Tout est lu sur le téléphone.
 */
@Composable
fun CarteQuestions(
    onQuestion: (String) -> Unit,
    vm: QuestionsViewModel = hiltViewModel(),
) {
    val secteur by vm.secteur.collectAsStateWithLifecycle()
    val secteurs by vm.secteurs.collectAsStateWithLifecycle()
    val questions by vm.duJour.collectAsStateWithLifecycle()
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(modifier = Modifier.padding(Espaces.m), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            if (secteur == null) {
                Text("Quel est votre métier ?", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Je vous proposerai chaque jour des questions utiles à votre activité.",
                    style = MaterialTheme.typography.bodySmall,
                )
                ChoixSecteur(secteurs, null, vm::choisir)
            } else if (questions.isNotEmpty()) {
                Text("Vous pouvez me demander :", style = MaterialTheme.typography.titleSmall)
                Defilement(questions, onQuestion)
            }
        }
    }
}

@Composable
private fun Defilement(
    questions: List<QuestionBanque>,
    onQuestion: (String) -> Unit,
) {
    val pages = rememberPagerState { questions.size }
    LaunchedEffect(questions) {
        while (true) {
            delay(DEFILEMENT_MS)
            pages.animateScrollToPage((pages.currentPage + 1) % questions.size)
        }
    }
    HorizontalPager(state = pages, pageSpacing = Espaces.s) { i ->
        OutlinedCard(onClick = { onQuestion(questions[i].question) }, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.padding(Espaces.m)) {
                Text("« ${questions[i].question} »", style = MaterialTheme.typography.bodyLarge)
                Text(
                    "${questions[i].categorie} · touchez pour la poser",
                    style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(Espaces.xs, Alignment.CenterHorizontally),
    ) {
        repeat(questions.size) { i ->
            val couleur =
                if (i == pages.currentPage) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline
            Box(Modifier.size(6.dp).background(couleur, CircleShape))
        }
    }
}

/** Liste des 14 secteurs de la banque. */
@Composable
fun ChoixSecteur(
    secteurs: List<String>,
    actuel: String?,
    onChoix: (String) -> Unit,
) {
    if (secteurs.isEmpty()) return
    Deroulant(
        titre = "Secteur d'activité",
        options = secteurs,
        choisie = actuel ?: "",
        libelle = { it.ifEmpty { "Choisir mon secteur" } },
        onChoix = onChoix,
    )
}

/** Dans Réglages : le secteur se change à tout moment. */
@Composable
fun CarteSecteur(vm: QuestionsViewModel = hiltViewModel()) {
    val secteur by vm.secteur.collectAsStateWithLifecycle()
    val secteurs by vm.secteurs.collectAsStateWithLifecycle()
    Card {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Questions du jour", style = MaterialTheme.typography.titleMedium)
            Text(
                "Chaque jour, trois questions de votre secteur sont proposées sous le micro.",
                style = MaterialTheme.typography.bodyMedium,
            )
            ChoixSecteur(secteurs, secteur, vm::choisir)
        }
    }
}
