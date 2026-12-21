package app.brasdroit.feature.questions

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.ui.theme.Espaces
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val DEFILEMENT_MS = 6_000L

/**
 * La carte défilante d'Aujourd'hui : « Quoi maintenant ? » puis douze questions de toute la banque, renouvelées
 * chaque jour. Elles défilent seules ; les flèches permettent d'aller plus vite. Toucher une question la pose comme
 * si elle avait été dite. Tout est lu sur le téléphone.
 */
@Composable
fun CarteQuestions(
    onQuestion: (String) -> Unit,
    vm: QuestionsViewModel = hiltViewModel(),
) {
    val banque by vm.duJour.collectAsStateWithLifecycle()
    val questions = listOf(QUOI_MAINTENANT) + banque.map { it.question to it.categorie }
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
    ) {
        Column(modifier = Modifier.padding(Espaces.m), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Defilement(questions, onQuestion)
        }
    }
}

private val QUOI_MAINTENANT = "Quoi maintenant ?" to "Votre journée"

@Composable
private fun Defilement(
    questions: List<Pair<String, String>>,
    onQuestion: (String) -> Unit,
) {
    val pages = rememberPagerState { questions.size }
    val portee = rememberCoroutineScope()
    LaunchedEffect(questions.size) {
        while (true) {
            delay(DEFILEMENT_MS)
            pages.animateScrollToPage((pages.currentPage + 1) % questions.size)
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "VOUS POUVEZ ME DEMANDER",
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.secondary,
            modifier = Modifier.weight(1f),
        )
        Text("${pages.currentPage + 1} / ${questions.size}", style = MaterialTheme.typography.labelSmall)
    }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
        Fleche("‹", "Question précédente") {
            portee.launch { pages.animateScrollToPage((pages.currentPage - 1 + questions.size) % questions.size) }
        }
        HorizontalPager(state = pages, pageSpacing = Espaces.s, modifier = Modifier.weight(1f)) { i ->
            Surface(
                onClick = { onQuestion(questions[i].first) },
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.background,
                modifier = Modifier.fillMaxWidth().heightIn(min = 76.dp),
            ) {
                Column(modifier = Modifier.padding(Espaces.m), verticalArrangement = Arrangement.spacedBy(Espaces.xs)) {
                    Text(
                        "« ${questions[i].first} »",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                    )
                    Text("${questions[i].second} · touchez pour la poser", style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        Fleche("›", "Question suivante") {
            portee.launch { pages.animateScrollToPage((pages.currentPage + 1) % questions.size) }
        }
    }
}

@Composable
private fun Fleche(
    signe: String,
    description: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = Modifier.size(44.dp).semantics { contentDescription = description },
    ) {
        Box(contentAlignment = Alignment.Center) { Text(signe, style = MaterialTheme.typography.titleLarge) }
    }
}
