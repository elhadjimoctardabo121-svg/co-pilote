package app.brasdroit.feature.activite

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.domain.planning.Energie
import app.brasdroit.domain.voix.Brouillon
import app.brasdroit.domain.voix.Brouillons
import app.brasdroit.domain.voix.Confirmation
import app.brasdroit.domain.voix.Frequence
import app.brasdroit.domain.voix.ReponsesAgenda
import app.brasdroit.domain.voix.TypeActivite
import app.brasdroit.ui.theme.Espaces
import app.brasdroit.voix.EtatEcoute
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

private val DUREES = listOf(15, 30, 45, 60, 90, 120, 180, 240)
private val RAPPELS = listOf<Int?>(null, 0, 10, 15, 30, 60, 120, 1440)
private val URGENCES = listOf<Int?>(null, 1, 2, 3, 4, 5)
private val FREQUENCES = listOf<Frequence?>(null, Frequence.JOUR, Frequence.SEMAINE, Frequence.MOIS)

/**
 * Saisie d'une activité ponctuelle ou répétée : rendez-vous (agenda du téléphone) ou tâche. Le micro pré-remplit
 * les champs à partir d'une phrase ; l'utilisateur corrige puis enregistre. [typeFixe] cache le choix du type.
 * [dicterAuDebut] lance l'écoute dès l'ouverture.
 */
@Composable
fun FormulaireActivite(
    initial: Brouillon,
    onFermer: (String?) -> Unit,
    typeFixe: TypeActivite? = null,
    dicterAuDebut: Boolean = false,
    /** Agenda choisi par l'enregistreur ; `null` : l'agenda par défaut. */
    agendaId: Long? = null,
    vm: ActiviteViewModel = hiltViewModel(),
) {
    var b by remember { mutableStateOf(initial.copy(type = typeFixe ?: initial.type)) }
    var energie by remember { mutableStateOf(Energie.MOYENNE) }
    val ecoute by vm.etatEcoute.collectAsStateWithLifecycle()
    val partiel by vm.partiel.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val dicter = rememberDictee { vm.dicter(b.date) { nouveau -> b = nouveau.copy(type = typeFixe ?: nouveau.type) } }
    LaunchedEffect(Unit) { if (dicterAuDebut) dicter() }
    AlertDialog(
        onDismissRequest = { onFermer(null) },
        // Un toucher à côté ne doit pas effacer une saisie en cours : on ferme avec « Annuler » ou « Retour ».
        properties = DialogProperties(dismissOnClickOutside = false),
        title = { Text(if (b.type == TypeActivite.TACHE) "Nouvelle tâche" else "Nouvelle activité") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(Espaces.m),
            ) {
                val enCours = ecoute != EtatEcoute.INACTIVE && ecoute != EtatEcoute.ERREUR
                Button(onClick = dicter, modifier = Modifier.fillMaxWidth()) {
                    Text(if (enCours) "J'écoute… (toucher pour arrêter)" else "🎤 Dicter, puis compléter")
                }
                if (enCours && partiel.isNotBlank()) Text(partiel, style = MaterialTheme.typography.bodyMedium)
                message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold) }
                if (typeFixe == null) ChoixType(b.type) { b = b.copy(type = it) }
                ChampsCommuns(b) { b = it }
                if (b.type ==
                    TypeActivite.RENDEZ_VOUS
                ) {
                    ChampsRendezVous(b) { b = it }
                } else {
                    ChampsTache(b, vm, energie, {
                        energie =
                            it
                    }) { b = it }
                }
            }
        },
        confirmButton = {
            TextButton(enabled = b.complet, onClick = { vm.enregistrer(b, energie, agendaId) { onFermer(it) } }) {
                Text("Enregistrer")
            }
        },
        dismissButton = { TextButton(onClick = { onFermer(null) }) { Text("Annuler") } },
    )
}

/** Lance la dictée, en demandant d'abord le micro s'il n'est pas encore autorisé. */
@Composable
private fun rememberDictee(action: () -> Unit): () -> Unit {
    val contexte = LocalContext.current
    val lanceur = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) action() }
    return {
        val permis =
            ContextCompat.checkSelfPermission(contexte, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        if (permis) action() else lanceur.launch(Manifest.permission.RECORD_AUDIO)
    }
}

@Composable
private fun ChoixType(
    type: TypeActivite,
    onChoix: (TypeActivite) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
        FilterChip(type == TypeActivite.RENDEZ_VOUS, { onChoix(TypeActivite.RENDEZ_VOUS) }, { Text("Rendez-vous") })
        FilterChip(type == TypeActivite.TACHE, { onChoix(TypeActivite.TACHE) }, { Text("Tâche") })
    }
}

@Composable
private fun ChampsCommuns(
    b: Brouillon,
    onChange: (Brouillon) -> Unit,
) {
    OutlinedTextField(
        value = b.titre,
        onValueChange = { onChange(b.copy(titre = it)) },
        label = { Text("Titre") },
        modifier = Modifier.fillMaxWidth(),
    )
    ChoixDate("Date", b.date, { jourComplet(it) }) { it?.let { d -> onChange(b.copy(date = d)) } }
    ReponsesAgenda.alerteFerie(b.date).takeIf { it.isNotBlank() }?.let {
        Text(it.trim(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
    }
    val sansHeure = if (b.type == TypeActivite.TACHE) "Dans la journée" else null
    ChoixHeure(b.heure, b.heure?.let { Confirmation.heureDite(it) } ?: (sansHeure ?: "Choisir l'heure"), sansHeure) {
        onChange(b.copy(heure = it))
    }
    Deroulant("Durée", DUREES, b.dureeMinutes ?: if (b.type == TypeActivite.TACHE) 30 else 60, ::duree) {
        onChange(b.copy(dureeMinutes = it))
    }
    Deroulant("Urgence", URGENCES, b.importance, ::urgence) { onChange(b.copy(importance = it)) }
    Deroulant("Rappel", RAPPELS, b.rappelMinutes, ::rappel) { onChange(b.copy(rappelMinutes = it)) }
}

@Composable
private fun ChampsRendezVous(
    b: Brouillon,
    onChange: (Brouillon) -> Unit,
) {
    OutlinedTextField(
        value = b.lieu.orEmpty(),
        onValueChange = { onChange(b.copy(lieu = it)) },
        label = { Text("Lieu (facultatif)") },
        modifier = Modifier.fillMaxWidth(),
    )
    val frequence = b.repetition?.frequence
    Deroulant("Répétition", FREQUENCES, frequence, { frequenceDite(it, b.date.dayOfWeek) }) {
        onChange(b.copy(repetition = Brouillons.repetition(it, b.date, b.repetition?.jusqua?.resoudre(b.date))))
    }
    if (frequence != null) {
        val fin = b.repetition?.jusqua?.resoudre(b.date)
        ChoixDate("Jusqu'au", fin, { it?.let(::jourComplet) ?: "Sans fin" }, aucune = "Sans fin") {
            onChange(b.copy(repetition = Brouillons.repetition(frequence, b.date, it)))
        }
    }
}

@Composable
private fun ChampsTache(
    b: Brouillon,
    vm: ActiviteViewModel,
    energie: Energie,
    onEnergie: (Energie) -> Unit,
    onChange: (Brouillon) -> Unit,
) {
    val categories by vm.categories.collectAsStateWithLifecycle()
    val noms = listOf<String?>(null) + categories.map { it.nom }
    Deroulant("Catégorie", noms, b.categorie, { it ?: "Automatique (d'après le titre)" }) {
        onChange(b.copy(categorie = it))
    }
    Deroulant("Effort mental", Energie.entries, energie, ::effort, onEnergie)
}

private fun jourComplet(date: LocalDate?): String =
    date?.let { ReponsesAgenda.jourDit(it).replaceFirstChar { c -> c.uppercase() } } ?: "Choisir"

private fun duree(minutes: Int): String =
    when {
        minutes < 60 -> "$minutes minutes"
        minutes % 60 == 0 -> "${minutes / 60} h"
        else -> "${minutes / 60} h ${minutes % 60}"
    }

private fun urgence(n: Int?): String =
    when (n) {
        null -> "Normale"
        1 -> "1 – faible"
        2 -> "2 – basse"
        3 -> "3 – normale"
        4 -> "4 – haute"
        else -> "5 – critique"
    }

private fun rappel(minutes: Int?): String =
    when (minutes) {
        null -> "Rappels habituels"
        0 -> "À l'heure"
        1440 -> "La veille"
        else -> "${duree(minutes)} avant"
    }

private fun frequenceDite(
    f: Frequence?,
    jour: DayOfWeek,
): String =
    when (f) {
        null -> "Une seule fois"
        Frequence.JOUR -> "Chaque jour"
        Frequence.SEMAINE -> "Chaque semaine, le ${jour.getDisplayName(TextStyle.FULL, Locale.FRENCH)}"
        Frequence.MOIS -> "Chaque mois"
    }

private fun effort(e: Energie): String =
    when (e) {
        Energie.ELEVEE -> "Exigeant"
        Energie.MOYENNE -> "Moyen"
        Energie.FAIBLE -> "Léger"
    }
