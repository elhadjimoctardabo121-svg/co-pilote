package app.brasdroit.feature.reglages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.BuildConfig
import app.brasdroit.domain.modes.Mode
import app.brasdroit.domain.modes.Modes
import app.brasdroit.domain.planning.PlageProtegee
import app.brasdroit.domain.reglages.Reglages
import app.brasdroit.feature.demarrage.BandeauRappelsPrets
import app.brasdroit.feature.demarrage.CarteAutorisations
import app.brasdroit.feature.donnees.CarteMesDonnees
import app.brasdroit.ui.theme.Espaces
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId

private val AVANCES = listOf(15, 30, 45, 60)
private val INTERVALLES = listOf(60, 120, 180, 240)
private const val MINUTES_PAR_HEURE = 60

@Composable
fun EcranReglages(
    modifier: Modifier = Modifier,
    viewModel: ReglagesViewModel = hiltViewModel(),
) {
    val r by viewModel.reglages.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    // On retient le nom de la page, pas son contenu : elle est relue à chaque changement. Sinon le bouton surligné
    // restait l'ancien choix jusqu'à la fermeture de la page.
    var ouverte by remember { mutableStateOf<String?>(null) }
    val pages = groupes(r, viewModel, valeursReglages())
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = Espaces.l),
        verticalArrangement = Arrangement.spacedBy(Espaces.l),
    ) {
        item {
            Column(modifier = Modifier.padding(top = Espaces.l)) {
                app.brasdroit.feature.aujourdhui
                    .Etiquette("CO-PILOTE ${BuildConfig.VERSION_NAME}")
                Text("Réglages", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
            }
        }
        message?.let { item { Text(it, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold) } }
        item { BandeauRappelsPrets() }
        pages.forEach { (nom, lignes) ->
            item(key = nom) { GroupeReglages(nom, lignes) { ouverte = it.titre } }
        }
        item {
            Text(
                "Vos données restent sur ce téléphone. Seules les tâches que vous confiez en sortent, chiffrées.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
        item { Spacer(Modifier.height(Espaces.xl)) }
    }
    pages.flatMap { it.second }.firstOrNull { it.titre == ouverte }?.let { FenetreReglage(it) { ouverte = null } }
}

/** Valeurs affichées à droite des lignes, lues dans les autres écrans. */
private class ValeursReglages(
    val mode: String,
    val voixPrete: Boolean,
    val langageInstalle: Boolean,
    val abonnement: String,
)

@Composable
private fun valeursReglages(
    modes: ModeViewModel = hiltViewModel(),
    dictee: app.brasdroit.feature.commun.DicteeViewModel = hiltViewModel(),
    langage: LangageViewModel = hiltViewModel(),
    abonnement: app.brasdroit.feature.abonnement.AbonnementViewModel = hiltViewModel(),
): ValeursReglages {
    val licence by abonnement.etat.collectAsStateWithLifecycle()
    val mode by modes.mode.collectAsStateWithLifecycle()
    val llm by langage.etat.collectAsStateWithLifecycle()
    val nom =
        when (mode.mode) {
            Mode.NORMAL -> "Normal"
            Mode.CONCENTRATION -> "Concentration"
            Mode.REPOS -> "Repos"
        }
    return ValeursReglages(
        nom,
        dictee.modelePret,
        llm == app.brasdroit.langage.EtatLangage.PRET,
        app.brasdroit.feature.abonnement
            .resume(licence),
    )
}

/** Les réglages existants, rangés comme sur la maquette ; chaque ligne ouvre la carte d'origine. */
private fun groupes(
    r: Reglages,
    vm: ReglagesViewModel,
    v: ValeursReglages,
): List<Pair<String, List<LigneReglage>>> =
    listOf(
        "Abonnement" to
            listOf(
                LigneReglage("Abonnement", v.abonnement) {
                    app.brasdroit.feature.abonnement
                        .CarteAbonnement()
                },
            ),
        "Ma journée" to
            listOf(
                LigneReglage("Mode", v.mode) { CarteMode() },
                LigneReglage(
                    "Début et fin de journée",
                    "${heure(r.debutJournee)} – ${heure(r.finJournee)}",
                ) { CarteJournee(r, vm) },
                LigneReglage("Plages protégées", "${r.plages.size}") { CartePlages(r, vm) },
            ),
        "Rappels" to
            listOf(
                LigneReglage("Avant les rendez-vous", "${r.avanceMinutes} min, puis 30 min") { CarteRappels(r, vm) },
                LigneReglage(
                    "Point de contrôle",
                    if (r.verificationHeures ==
                        0
                    ) {
                        "coupé"
                    } else {
                        "toutes les ${r.verificationHeures} h"
                    },
                ) {
                    CarteVerification()
                },
                LigneReglage(
                    "Silence la nuit",
                    "${heure(r.silenceDebut)} – ${heure(r.silenceFin)}",
                ) { CarteVerification() },
                LigneReglage("Relances", if (r.relances) "toutes les ${duree(r.relanceMinutes)}" else "coupées") {
                    CarteRelances(r, vm)
                },
                LigneReglage("Mode secrétaire", "") { CarteModeSecretaire() },
            ),
    ) + autresGroupes(r, vm, v)

/** Affichage, comptes, voix et téléphone, données. */
private fun autresGroupes(
    r: Reglages,
    vm: ReglagesViewModel,
    v: ValeursReglages,
): List<Pair<String, List<LigneReglage>>> =
    listOf(
        "Affichage" to
            listOf(
                LigneReglage("Apparence", r.apparence.libelle) {
                    app.brasdroit.feature.commun.Pastilles(
                        app.brasdroit.domain.reglages.Apparence.entries,
                        r.apparence,
                        { it.libelle },
                        vm::apparence,
                    )
                },
            ),
        "Comptes et agendas" to
            listOfNotNull(
                LigneReglage("Comptes Google et agenda par défaut", "") { CarteAgendaGoogle() },
                LigneReglage("Lecture des e-mails (Gmail)", "") {
                    app.brasdroit.feature.courriels
                        .CarteCourriels()
                    CarteCourrielsVocal()
                },
            ),
        "Voix et téléphone" to
            listOf(
                LigneReglage(
                    "Dictée et modèle vocal",
                    if (v.voixPrete) "prêt" else "en préparation",
                ) { CarteVoixEmbarquee(v.voixPrete) },
                LigneReglage(
                    "Modèle de langage local",
                    if (v.langageInstalle) "installé" else "non installé",
                ) { CarteLangage() },
                LigneReglage("Autorisations du téléphone", "") { CarteAutorisations() },
            ),
        "Mes données" to
            listOf(
                LigneReglage("Exporter mes données", "") { CarteExport() },
                LigneReglage("Où vont mes données ?", "") { CarteMesDonnees() },
                LigneReglage("Supprimer mes données", "", alerte = true) { CarteMesDonnees() },
            ),
    )

@Composable
private fun CarteVoixEmbarquee(prete: Boolean) {
    app.brasdroit.feature.demarrage
        .LigneDicteePrecise()
    Text(
        if (prete) {
            "Le modèle vocal français est installé sur le téléphone (livré avec l'application). La voix fonctionne sans internet."
        } else {
            "Le modèle vocal français, livré avec l'application, est en cours d'installation. Cela prend moins d'une minute."
        },
        style = MaterialTheme.typography.bodyLarge,
    )
}

private fun heure(h: LocalTime): String = "%02d:%02d".format(h.hour, h.minute)

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CarteMode(vm: ModeViewModel = hiltViewModel()) {
    val actif by vm.mode.collectAsStateWithLifecycle()
    val maintenant = Instant.now()
    val mode = Modes.effectif(actif, maintenant)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Mode", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Actuel : " + Modes.libelle(mode, actif.jusqua, ZoneId.of("Africa/Dakar")),
                style = MaterialTheme.typography.bodyLarge,
            )
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
                FilterChip(selected = mode == Mode.NORMAL, onClick = vm::normal, label = { Text("Normal") })
                FilterChip(
                    selected = mode == Mode.CONCENTRATION,
                    onClick = { vm.concentration(MINUTES_PAR_HEURE.toLong()) },
                    label = { Text("Concentration 1 h") },
                )
                FilterChip(
                    selected = false,
                    onClick = { vm.concentration(2L * MINUTES_PAR_HEURE) },
                    label = { Text("2 h") },
                )
                FilterChip(selected = mode == Mode.REPOS, onClick = vm::repos, label = { Text("Repos jusqu'au brief") })
            }
            Text(
                "Concentration : plus de voix ni de relances, les notifications restent. Repos : en plus, " +
                    "pas de bilan. Un mode s'arrête seul à son heure.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CarteRappels(
    r: Reglages,
    vm: ReglagesViewModel,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Rappels", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            LigneHeure("Brief du matin", r.brief, vm::brief)
            LigneHeure("Bilan du soir", r.bilan, vm::bilan)
            Text("Rappel avant un rendez-vous ou une tâche", style = MaterialTheme.typography.bodyMedium)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
                AVANCES.forEach { minutes ->
                    FilterChip(
                        selected = r.avanceMinutes == minutes,
                        onClick = { vm.avance(minutes) },
                        label = { Text("$minutes min") },
                    )
                }
            }
            Text("Un second rappel sonne toujours à l'heure exacte.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CarteRelances(
    r: Reglages,
    vm: ReglagesViewModel,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("Relances", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                Switch(checked = r.relances, onCheckedChange = vm::relances)
            }
            Text(
                "Quand une tâche importante n'est pas faite, je vous relance entre le brief et le bilan, " +
                    "quatre fois au plus par jour. Jamais pendant une plage protégée ni un rendez-vous.",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (r.relances) {
                Text("Intervalle entre deux relances", style = MaterialTheme.typography.bodyMedium)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
                    INTERVALLES.forEach { minutes ->
                        FilterChip(
                            selected = r.relanceMinutes == minutes,
                            onClick = { vm.relanceMinutes(minutes) },
                            label = { Text("${minutes / MINUTES_PAR_HEURE} h") },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun CarteJournee(
    r: Reglages,
    vm: ReglagesViewModel,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Journée de travail", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            LigneHeure("Début", r.debutJournee, vm::debutJournee)
            LigneHeure("Fin", r.finJournee, vm::finJournee)
            Text(
                "Le planificateur ne place des tâches que dans cette plage.",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun CartePlages(
    r: Reglages,
    vm: ReglagesViewModel,
) {
    var ajout by remember { mutableStateOf(false) }
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Plages protégées", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Prière, repas, famille, sommeil : aucune tâche n'y sera placée. Rien n'est prérempli, " +
                    "c'est à vous de les donner.",
                style = MaterialTheme.typography.bodyMedium,
            )
            if (r.plages.isEmpty()) Text("Aucune plage pour l'instant.", style = MaterialTheme.typography.bodyLarge)
            r.plages.forEach { p ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text("${p.nom} · ${p.debut}–${p.fin}", style = MaterialTheme.typography.bodyLarge)
                    TextButton(onClick = { vm.supprimerPlage(p) }) { Text("Supprimer") }
                }
            }
            OutlinedButton(onClick = { ajout = true }) { Text("Ajouter une plage") }
        }
    }
    if (ajout) {
        DialogueNouvellePlage(
            onValider = {
                vm.ajouterPlage(it)
                ajout = false
            },
            onFermer = { ajout = false },
        )
    }
}

@Composable
private fun LigneHeure(
    libelle: String,
    valeur: LocalTime,
    onChange: (LocalTime) -> Unit,
) {
    var dialogue by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(libelle, style = MaterialTheme.typography.bodyLarge)
        OutlinedButton(onClick = { dialogue = true }) { Text(valeur.toString()) }
    }
    if (dialogue) {
        DialogueHeure(
            titre = libelle,
            initiale = valeur,
            onValider = {
                onChange(it)
                dialogue = false
            },
            onFermer = { dialogue = false },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DialogueHeure(
    titre: String,
    initiale: LocalTime,
    onValider: (LocalTime) -> Unit,
    onFermer: () -> Unit,
) {
    val etat = rememberTimePickerState(initiale.hour, initiale.minute, is24Hour = true)
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text(titre) },
        text = { TimePicker(state = etat) },
        confirmButton = { Button(onClick = { onValider(LocalTime.of(etat.hour, etat.minute)) }) { Text("Valider") } },
        dismissButton = { TextButton(onClick = onFermer) { Text("Annuler") } },
    )
}

@Composable
private fun DialogueNouvellePlage(
    onValider: (PlageProtegee) -> Unit,
    onFermer: () -> Unit,
) {
    var nom by remember { mutableStateOf("") }
    var debut by remember { mutableStateOf(LocalTime.of(12, 0)) }
    var fin by remember { mutableStateOf(LocalTime.of(13, 0)) }
    AlertDialog(
        onDismissRequest = onFermer,
        title = { Text("Nouvelle plage protégée") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
                OutlinedTextField(nom, { nom = it }, label = { Text("Nom (ex. déjeuner)") }, singleLine = true)
                LigneHeure("De", debut) { debut = it }
                LigneHeure("À", fin) { fin = it }
                Text("Si la fin est avant le début, la plage passe minuit.", style = MaterialTheme.typography.bodySmall)
            }
        },
        confirmButton = {
            Button(
                enabled = nom.isNotBlank() && debut != fin,
                onClick = { onValider(PlageProtegee(nom.trim(), debut, fin)) },
            ) { Text("Ajouter") }
        },
        dismissButton = { TextButton(onClick = onFermer) { Text("Annuler") } },
    )
}

/** « 30 min », « 2 h », « 1 h 30 ». */
private fun duree(minutes: Int): String =
    when {
        minutes < MINUTES_PAR_HEURE -> "$minutes min"
        minutes % MINUTES_PAR_HEURE == 0 -> "${minutes / MINUTES_PAR_HEURE} h"
        else -> "${minutes / MINUTES_PAR_HEURE} h ${minutes % MINUTES_PAR_HEURE}"
    }
