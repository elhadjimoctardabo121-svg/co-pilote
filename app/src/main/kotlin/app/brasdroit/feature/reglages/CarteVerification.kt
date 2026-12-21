package app.brasdroit.feature.reglages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.domain.voix.Confirmation
import app.brasdroit.feature.activite.ChoixHeure
import app.brasdroit.feature.activite.Deroulant
import app.brasdroit.reglages.ReglagesDepot
import app.brasdroit.ui.theme.Espaces
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalTime
import javax.inject.Inject

private const val HEURES_PAR_DEFAUT = 3
private const val COURRIEL_PAR_DEFAUT = 30

@HiltViewModel
class VerificationViewModel
    @Inject
    constructor(
        private val depot: ReglagesDepot,
    ) : ViewModel() {
        val heures: Flow<Int> = depot.flux.map { it.verificationHeures }

        val courrielMinutes: Flow<Int> = depot.flux.map { it.courrielMinutes }

        fun activerCourriels(actif: Boolean) {
            depot.modifier { it.copy(courrielMinutes = if (actif) COURRIEL_PAR_DEFAUT else 0) }
        }

        /** Le mode secrétaire réunit le résumé permanent, la fin de réunion, les relances, le point de 3 h. */
        val secretaire: Flow<Boolean> = depot.flux.map { it.resume && it.finReunion }

        fun modeSecretaire(actif: Boolean) {
            depot.modifier {
                if (actif) {
                    it.copy(resume = true, finReunion = true, relances = true, verificationHeures = HEURES_PAR_DEFAUT)
                } else {
                    it.copy(resume = false, finReunion = false)
                }
            }
        }

        val silence: Flow<Pair<LocalTime, LocalTime>> = depot.flux.map { it.silenceDebut to it.silenceFin }

        fun intervalle(heures: Int) {
            depot.modifier { it.copy(verificationHeures = heures) }
        }

        fun silence(
            debut: LocalTime,
            fin: LocalTime,
        ) {
            depot.modifier { it.copy(silenceDebut = debut, silenceFin = fin) }
        }
    }

/** Le point de contrôle : une question dite et affichée, jamais une écoute en arrière-plan. */
@Composable
fun CarteVerification(vm: VerificationViewModel = hiltViewModel()) {
    val heures by vm.heures.collectAsStateWithLifecycle(initialValue = HEURES_PAR_DEFAUT)
    val silence by vm.silence.collectAsStateWithLifecycle(initialValue = null)
    val personnalise = heures !in CHOIX_COURANTS
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Point de contrôle", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Entre le brief et le bilan, l'application demande à voix haute si vous avez un événement ou une " +
                    "tâche à enregistrer. Rien n'écoute en continu : vous répondez en touchant le micro. Les " +
                    "rappels propres à chaque rendez-vous ne dépendent pas de ce réglage.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Deroulant(
                "Fréquence",
                CHOIX_COURANTS + PERSONNALISE,
                if (personnalise) PERSONNALISE else heures,
                ::frequence,
            ) {
                vm.intervalle(if (it == PERSONNALISE) HEURES_PERSONNALISEES.first() else it)
            }
            if (personnalise) {
                Deroulant(
                    "Intervalle personnalisé",
                    HEURES_PERSONNALISEES,
                    heures,
                    { "Toutes les $it h" },
                    vm::intervalle,
                )
            }
            silence?.let { (debut, fin) ->
                Text("Silence la nuit", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    "Ni point de contrôle, ni relance, ni annonce d'e-mails pendant ces heures. Les rappels de vos " +
                        "rendez-vous et de vos tâches sonnent quand même.",
                    style = MaterialTheme.typography.bodySmall,
                )
                ChoixHeure(debut, Confirmation.heureDite(debut), titre = "Début du silence") { h ->
                    h?.let { vm.silence(it, fin) }
                }
                ChoixHeure(
                    fin,
                    Confirmation.heureDite(fin),
                    titre = "Fin du silence",
                ) { h -> h?.let { vm.silence(debut, it) } }
            }
        }
    }
}

private const val PERSONNALISE = -1
private val CHOIX_COURANTS = listOf(0, 1, 2, 3, 4)
private val HEURES_PERSONNALISEES = (5..12).toList()

private fun frequence(heures: Int): String =
    when (heures) {
        0 -> "Coupé"
        PERSONNALISE -> "Personnalisé…"
        3 -> "Toutes les 3 h (conseillé)"
        else -> "Toutes les $heures h"
    }

/** Annonce vocale de « nouvel e-mail » : jamais l'expéditeur, l'objet ni le texte. */
@Composable
fun CarteCourrielsVocal(vm: VerificationViewModel = hiltViewModel()) {
    val minutes by vm.courrielMinutes.collectAsStateWithLifecycle(initialValue = 0)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Annoncer les nouveaux e-mails",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = minutes > 0, onCheckedChange = vm::activerCourriels)
            }
            Text(
                "Toutes les 30 minutes, de votre début à votre fin de journée, l'application demande à Gmail combien " +
                    "de messages non lus sont arrivés et dit seulement « vous avez N nouveaux e-mails ». Elle ne lit " +
                    "ni l'expéditeur, ni l'objet, ni le texte. Demande que Gmail soit connecté (carte E-mails). " +
                    "C'est la seule lecture de Gmail faite sans votre geste.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

/** Un seul interrupteur pour une présence permanente, sans micro allumé en continu. */
@Composable
fun CarteModeSecretaire(vm: VerificationViewModel = hiltViewModel()) {
    val actif by vm.secretaire.collectAsStateWithLifecycle(initialValue = false)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Mode secrétaire",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f),
                )
                Switch(checked = actif, onCheckedChange = vm::modeSecretaire)
            }
            Text(
                "Une notification fixe montre le prochain rendez-vous et les tâches du jour. " +
                    "Les rappels de tâche ont les boutons Fait et Demain. " +
                    "À la fin de chaque rendez-vous, une notification propose de dicter " +
                    "une note ou une suite à donner. Relances et point de contrôle toutes les 3 h sont activés. " +
                    "Le micro ne s'allume jamais tout seul.",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}
