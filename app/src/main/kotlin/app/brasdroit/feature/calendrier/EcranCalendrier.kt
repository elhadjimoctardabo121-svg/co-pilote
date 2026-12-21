package app.brasdroit.feature.calendrier

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.brasdroit.domain.notes.Note
import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Phrases
import app.brasdroit.domain.voix.Brouillon
import app.brasdroit.domain.voix.Commande
import app.brasdroit.domain.voix.Confirmation
import app.brasdroit.domain.voix.Evenements
import app.brasdroit.feature.activite.FormulaireActivite
import app.brasdroit.feature.commun.BandeauAnnuler
import app.brasdroit.ui.theme.Espaces
import app.brasdroit.voix.EtatEcoute
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

private const val JOURS_SEMAINE = 7

/** Onglet Calendrier : un mois, le détail du jour choisi (agenda, tâches, notes) et la dictée d'une note. */
@Composable
fun EcranCalendrier(
    modifier: Modifier = Modifier,
    vm: CalendrierViewModel = hiltViewModel(),
    edition: EditionEvenementViewModel = hiltViewModel(),
) {
    val annulable by edition.annulable.collectAsStateWithLifecycle()
    Box(modifier = modifier.fillMaxSize()) {
        ContenuCalendrier(Modifier, vm, edition::ouvrir)
        BandeauAnnuler(
            annulable,
            edition::annuler,
            edition::oublier,
            Modifier.align(Alignment.BottomCenter).padding(Espaces.l),
        )
    }
    DialogueEvenement(edition)
}

@Composable
private fun ContenuCalendrier(
    modifier: Modifier,
    vm: CalendrierViewModel,
    onEvenement: (Evenement) -> Unit,
) {
    val e by vm.etat.collectAsStateWithLifecycle()
    val ecoute by vm.etatEcoute.collectAsStateWithLifecycle()
    val partiel by vm.partiel.collectAsStateWithLifecycle()
    val message by vm.message.collectAsStateWithLifecycle()
    val etat = e ?: return
    // Formulaire ouvert : le brouillon de départ et s'il faut écouter tout de suite.
    var formulaire by remember { mutableStateOf<Pair<Brouillon, Boolean>?>(null) }
    var enregistre by remember { mutableStateOf<String?>(null) }
    var ficheNote by remember { mutableStateOf(false) }
    if (ficheNote) FicheNote(etat.jour, java.time.ZoneId.systemDefault(), vm::ajouterNote) { ficheNote = false }
    formulaire?.let { (brouillon, dicter) ->
        FormulaireActivite(brouillon, onFermer = {
            formulaire = null
            if (it != null) enregistre = it
        }, dicterAuDebut = dicter)
    }
    LazyColumn(
        modifier = modifier.fillMaxSize().padding(horizontal = Espaces.l),
        verticalArrangement = Arrangement.spacedBy(Espaces.m),
    ) {
        item { EnTeteCalendrier(vm) }
        item {
            Mois(etat, vm::changerMois) { date ->
                // Toucher de nouveau le jour choisi ouvre la saisie d'une activité ce jour-là.
                if (date == etat.jour) formulaire = Brouillon(date = date) to false else vm.choisir(date)
            }
        }
        item { Text(titreJour(etat.jour), style = MaterialTheme.typography.titleLarge) }
        item {
            AjoutActivite(
                onSaisir = { formulaire = Brouillon(date = etat.jour) to false },
                onDicter = { formulaire = Brouillon(date = etat.jour) to true },
                enregistre = enregistre,
            )
        }
        item { Dictee(vm, ecoute, partiel, message) }
        item { Section("Agenda") }
        if (!etat.agendaAutorise) {
            item {
                Text("Agenda non autorisé (écran Aujourd'hui).", style = MaterialTheme.typography.bodyMedium)
            }
        }
        if (etat.agendaAutorise && etat.evenements.isEmpty()) item { Vide("Aucun événement.") }
        items(etat.evenements.size) { i ->
            LigneEvenement(etat.evenements[i], onEvenement)
        }
        item { Section("Tâches à échéance ce jour") }
        if (etat.taches.isEmpty()) item { Vide("Aucune tâche à échéance ce jour.") }
        items(etat.taches.size) { Text("• ${etat.taches[it].titre}", style = MaterialTheme.typography.bodyLarge) }
        item { TitreNotes(etat.notes.size) { ficheNote = true } }
        if (etat.notes.isEmpty()) {
            item {
                Vide("Aucune note. Touchez « + Nouvelle note » ou dites : « note vocale pour demain … ».")
            }
        }
        items(etat.notes.size) { LigneNote(etat.notes[it], etat.jour, vm::supprimer, vm::creerEvenement) }
        item { Box(Modifier.padding(bottom = Espaces.xl)) }
    }
}

@Composable
private fun Dictee(
    vm: CalendrierViewModel,
    ecoute: EtatEcoute,
    partiel: String,
    message: String?,
) {
    val contexte = LocalContext.current
    val lanceurMicro =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { accorde ->
            if (accorde) vm.dicter()
        }
    val enCours = ecoute != EtatEcoute.INACTIVE && ecoute != EtatEcoute.ERREUR
    Button(
        onClick = {
            val permis =
                ContextCompat.checkSelfPermission(contexte, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
            if (permis) vm.dicter() else lanceurMicro.launch(Manifest.permission.RECORD_AUDIO)
        },
    ) {
        Text(if (enCours) "J'écoute… (toucher pour arrêter)" else "Dicter une note pour ce jour")
    }
    if (ecoute == EtatEcoute.ECOUTE && partiel.isNotBlank()) Text(partiel, style = MaterialTheme.typography.bodyMedium)
    message?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold) }
}

@Composable
private fun AjoutActivite(
    onSaisir: () -> Unit,
    onDicter: () -> Unit,
    enregistre: String?,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(Espaces.s)) {
        Button(onClick = onSaisir) { Text("＋ Ajouter une activité") }
        OutlinedButton(onClick = onDicter) { Text("🎤 Dicter") }
    }
    Text(
        "Rendez-vous ou tâche, ponctuel ou répété, avec heure, urgence et rappel. Astuce : touchez de nouveau la date.",
        style = MaterialTheme.typography.bodySmall,
    )
    enregistre?.let { Text(it, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold) }
}

@Composable
private fun TitreNotes(
    nombre: Int,
    onNouvelle: () -> Unit,
) {
    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        app.brasdroit.feature.aujourdhui
            .Etiquette("Notes · $nombre", Modifier.weight(1f))
        OutlinedButton(onClick = onNouvelle) { Text("+ Nouvelle note") }
    }
}

@Composable
private fun Section(titre: String) =
    Text(titre, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

@Composable
private fun Vide(texte: String) = Text(texte, style = MaterialTheme.typography.bodyMedium)

@Composable
private fun LigneNote(
    note: Note,
    jour: LocalDate,
    onSupprimer: (Long) -> Unit,
    onCreer: (Commande.AjouterEvenement) -> Unit,
) {
    val evenement = Evenements.depuisNote(note.texte, jour)
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(Espaces.m), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(Espaces.s),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        note.texte,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = if (note.importante) FontWeight.Bold else FontWeight.Normal,
                    )
                    note.rappel?.let {
                        Text(
                            "rappel ${Phrases.heure(it, java.time.ZoneId.systemDefault())}" +
                                if (note.importante) " · importante" else "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                TextButton(onClick = { onSupprimer(note.id) }) { Text("Supprimer") }
            }
            if (evenement != null) {
                Button(onClick = { onCreer(evenement) }) {
                    Text("Créer l'événement à ${Confirmation.heureDite(evenement.heure)}")
                }
            }
        }
    }
}

private fun titreJour(jour: LocalDate): String =
    jour.dayOfWeek.getDisplayName(TextStyle.FULL, Locale.FRENCH).replaceFirstChar { it.uppercase() } +
        " " + jour.format(DateTimeFormatter.ofPattern("d MMMM", Locale.FRENCH))

@Composable
private fun Mois(
    e: EtatCalendrier,
    onMois: (Long) -> Unit,
    onJour: (LocalDate) -> Unit,
) {
    val nom =
        e.mois.month
            .getDisplayName(TextStyle.FULL, Locale.FRENCH)
            .replaceFirstChar { it.uppercase() } + " " +
            e.mois.year
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
        OutlinedButton(onClick = { onMois(-1) }) { Text("‹") }
        Text(
            nom,
            style = MaterialTheme.typography.titleMedium,
            textAlign = TextAlign.Center,
            modifier = Modifier.weight(1f),
        )
        OutlinedButton(onClick = { onMois(1) }) { Text("›") }
    }
    Row(modifier = Modifier.fillMaxWidth()) {
        DayOfWeek.entries.forEach {
            Text(
                it.getDisplayName(TextStyle.NARROW, Locale.FRENCH).uppercase(),
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
    val decalage =
        e.mois
            .atDay(1)
            .dayOfWeek.value - 1
    val cases = decalage + e.mois.lengthOfMonth()
    val lignes = (cases + JOURS_SEMAINE - 1) / JOURS_SEMAINE
    repeat(lignes) { ligne ->
        Row(modifier = Modifier.fillMaxWidth()) {
            repeat(JOURS_SEMAINE) { col ->
                val numero = ligne * JOURS_SEMAINE + col - decalage + 1
                if (numero in 1..e.mois.lengthOfMonth()) {
                    Jour(e.mois.atDay(numero), e, onJour, Modifier.weight(1f))
                } else {
                    Box(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun Jour(
    date: LocalDate,
    e: EtatCalendrier,
    onJour: (LocalDate) -> Unit,
    modifier: Modifier,
) {
    val choisi = date == e.jour
    val marque = date in e.marques
    val fond = if (choisi) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface
    val encre = if (choisi) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
    Box(
        modifier =
            modifier
                .padding(2.dp)
                .aspectRatio(1f)
                .clip(CircleShape)
                .background(fond)
                .clickable { onJour(date) }
                .semantics {
                    contentDescription = titreJour(date) + (if (marque) ", contient des éléments" else "")
                },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                date.dayOfMonth.toString(),
                color = encre,
                fontWeight = if (date == e.aujourdhui) FontWeight.ExtraBold else FontWeight.Normal,
            )
            Text(if (marque) "•" else " ", color = encre, style = MaterialTheme.typography.labelSmall)
        }
    }
}

/** Titre, puis le résumé parlé de la journée (bouton « Ma journée », venu de l'écran Aujourd'hui). */
@Composable
private fun EnTeteCalendrier(vm: CalendrierViewModel) {
    val reponse by vm.journee.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
        Text(
            "Calendrier",
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(top = Espaces.l),
        )
        OutlinedButton(onClick = vm::maJournee) { Text("Ma journée") }
        reponse?.let { Text(it, style = MaterialTheme.typography.bodyMedium) }
    }
}

/** Un rendez-vous du jour ; le toucher ouvre sa modification. */
@Composable
private fun LigneEvenement(
    ev: Evenement,
    onEvenement: (Evenement) -> Unit,
) {
    val heure = if (ev.toutLaJournee) "Journée" else Phrases.heure(ev.debut, java.time.ZoneId.systemDefault())
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClickLabel = "Modifier") { onEvenement(ev) },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier.padding(Espaces.m).height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(Espaces.m),
        ) {
            Box(
                Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(
                        ev.couleur?.let { Color(it) } ?: MaterialTheme.colorScheme.secondary,
                        RoundedCornerShape(2.dp),
                    ),
            )
            Text(heure, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(ev.titre, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        }
    }
}
