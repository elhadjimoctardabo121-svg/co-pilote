package app.brasdroit.feature.calendrier

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material3.Surface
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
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
            Modifier.align(Alignment.BottomCenter).padding(start = Espaces.l, end = Espaces.l, bottom = 84.dp),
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
    val etat = e ?: return
    var formulaire by remember { mutableStateOf<Brouillon?>(null) }
    var ficheNote by remember { mutableStateOf(false) }
    var comptes by remember { mutableStateOf(false) }
    if (comptes) {
        FenetreComptes {
            comptes = false
            vm.autorisationChangee()
        }
    }
    if (ficheNote) FicheNote(etat.jour, java.time.ZoneId.systemDefault(), vm::ajouterNote) { ficheNote = false }
    formulaire?.let { brouillon -> FormulaireActivite(brouillon, onFermer = { formulaire = null }) }
    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(horizontal = Espaces.l),
            verticalArrangement = Arrangement.spacedBy(Espaces.m),
        ) {
            item { EnTeteCalendrier(etat, vm::changerMois) { comptes = true } }
            if (!etat.agendaAutorise) item { CarteAutoriserAgendas(vm::autorisationChangee) }
            item {
                Surface(shape = RoundedCornerShape(20.dp), color = MaterialTheme.colorScheme.surface) {
                    Column(Modifier.padding(Espaces.m)) {
                        Mois(etat) { date ->
                            // Toucher de nouveau le jour choisi ouvre la saisie d'une activité ce jour-là.
                            if (date == etat.jour) formulaire = Brouillon(date = date) else vm.choisir(date)
                        }
                    }
                }
            }
            item { JourChoisi(etat.jour, vm) }
            if (etat.agendaAutorise && etat.evenements.isEmpty()) item { Vide("Aucun rendez-vous ce jour.") }
            items(etat.evenements.size) { i -> LigneEvenement(etat.evenements[i], onEvenement) }
            item { Section("Tâches du jour") }
            if (etat.taches.isEmpty()) item { Vide("Aucune tâche à échéance ce jour.") }
            items(etat.taches.size) { Text("• ${etat.taches[it].titre}", style = MaterialTheme.typography.bodyLarge) }
            item { TitreNotes(etat.notes.size) { ficheNote = true } }
            if (etat.notes.isEmpty()) {
                item {
                    Vide("Aucune note. Touchez « + Nouvelle note » ou dites : « note vocale pour demain … ».")
                }
            }
            items(etat.notes.size) { LigneNote(etat.notes[it], etat.jour, vm::supprimer, vm::creerEvenement) }
            item { Spacer(Modifier.height(96.dp)) }
        }
        Button(
            onClick = { formulaire = Brouillon(date = etat.jour) },
            modifier =
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(Espaces.l)
                    .height(52.dp),
        ) { Text("+ Ajouter ce jour-là") }
    }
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
    onJour: (LocalDate) -> Unit,
) {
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

/** Mois et année, titre, flèches du mois (modèle A). */
@Composable
private fun EnTeteCalendrier(
    e: EtatCalendrier,
    onMois: (Long) -> Unit,
    onComptes: () -> Unit,
) {
    val nom = e.mois.month.getDisplayName(TextStyle.FULL, Locale.FRENCH) + " " + e.mois.year
    Row(modifier = Modifier.fillMaxWidth().padding(top = Espaces.l), verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            app.brasdroit.feature.aujourdhui
                .Etiquette(nom)
            Text("Calendrier", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
        }
        OutlinedButton(onClick = onComptes, modifier = Modifier.padding(end = Espaces.s)) { Text("Agendas") }
        OutlinedButton(onClick = { onMois(-1) }) { Text("‹") }
        OutlinedButton(onClick = { onMois(1) }, modifier = Modifier.padding(start = Espaces.s)) { Text("›") }
    }
}

/** Le jour choisi, le bouton « Ma journée » et sa réponse. */
@Composable
private fun JourChoisi(
    jour: LocalDate,
    vm: CalendrierViewModel,
) {
    val reponse by vm.journee.collectAsStateWithLifecycle()
    Column(verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(titreJour(jour), style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
            Button(onClick = vm::maJournee) { Text("Ma journée") }
        }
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

/** Sur une installation neuve : autoriser la lecture et l'ajout dans les agendas du téléphone (Google compris). */
@Composable
private fun CarteAutoriserAgendas(onChange: () -> Unit) {
    val lanceur =
        androidx.activity.compose.rememberLauncherForActivityResult(
            androidx.activity.result.contract.ActivityResultContracts
                .RequestMultiplePermissions(),
        ) { onChange() }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(modifier = Modifier.padding(Espaces.l), verticalArrangement = Arrangement.spacedBy(Espaces.s)) {
            Text("Connecter vos agendas", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(
                "Pour voir et synchroniser Google Agenda et les agendas du téléphone (toutes les 15 minutes), " +
                    "autorisez CO-PILOTE à lire l'agenda et à y ajouter vos rendez-vous.",
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = {
                lanceur.launch(
                    arrayOf(android.Manifest.permission.READ_CALENDAR, android.Manifest.permission.WRITE_CALENDAR),
                )
            }) { Text("Autoriser les agendas") }
        }
    }
}

/** « Agendas » : les comptes Google du téléphone, les agendas à afficher, l'agenda par défaut. */
@Composable
private fun FenetreComptes(onFermer: () -> Unit) {
    app.brasdroit.feature.reglages.FenetreReglage(
        app.brasdroit.feature.reglages.LigneReglage("Agendas et comptes Google", "") {
            app.brasdroit.feature.reglages
                .CarteAgendaGoogle()
        },
        onFermer,
    )
}
