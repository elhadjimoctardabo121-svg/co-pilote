package app.brasdroit.feature.taches

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.brasdroit.data.taches.ChangementTache
import app.brasdroit.domain.planning.Energie
import app.brasdroit.domain.planning.Tache
import app.brasdroit.domain.rappels.Rappels
import app.brasdroit.domain.voix.Confirmation
import app.brasdroit.domain.voix.ReponsesAgenda
import app.brasdroit.feature.activite.ChoixDate
import app.brasdroit.feature.activite.ChoixHeure
import app.brasdroit.feature.commun.BlocDictee
import app.brasdroit.feature.commun.Pastilles
import app.brasdroit.feature.commun.SectionFiche
import app.brasdroit.ui.theme.Espaces
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Quand la tâche est due. */
private enum class Echeance(
    val libelle: String,
) {
    AUJOURDHUI("Aujourd'hui"),
    DEMAIN("Demain"),
    AUTRE("Autre date"),
    SANS("Sans date"),
}

/** Quand le rappel commence, en minutes avant l'heure ; ensuite toutes les 30 min jusqu'à l'heure. */
private val RAPPELS = listOf(120, 90, 60, 30, 0, Rappels.AUCUN_RAPPEL)

private fun rappelDit(minutes: Int): String =
    when {
        minutes < 0 -> "Non"
        minutes == 0 -> "À l'heure"
        minutes % HEURE == 0 -> "${minutes / HEURE} h avant"
        minutes > HEURE -> "${minutes / HEURE} h ${minutes % HEURE} avant"
        else -> "$minutes min avant"
    }

private const val HEURE = 60

private val PRIORITES = listOf(2 to "Faible", 3 to "Normale", 4 to "Haute", 5 to "Urgente")
private val DUREES = listOf(15, 30, 45, 60, 90, 120)
private val EFFORTS = mapOf(Energie.FAIBLE to "Faible", Energie.MOYENNE to "Moyen", Energie.ELEVEE to "Élevé")
private const val HEURE_SANS_PRECISION = 18
private const val NORMALE = 3

/** Ce qui est en cours de saisie dans la fiche. */
private class SaisieTache(
    tache: Tache?,
    private val zone: ZoneId,
) {
    private val actuelle = tache?.echeance?.atZone(zone)
    val aujourdhui: LocalDate = LocalDate.now(zone)
    var titre by mutableStateOf(tache?.titre.orEmpty())
    var date by mutableStateOf(actuelle?.toLocalDate())
    var heure by mutableStateOf(actuelle?.toLocalTime()?.takeIf { tache?.rappelMinutes != null })
    var duree by mutableStateOf(tache?.dureeMinutes ?: DUREES[1])

    /** Choix explicite ; sinon l'avance proposée suit la priorité (2 h si haute ou urgente, 1 h sinon). */
    var rappelChoisi by mutableStateOf(tache?.rappelMinutes)
    val rappel: Int get() = rappelChoisi ?: Rappels.avanceParDefaut(priorite)

    /** Un réglage venu d'ailleurs (« 15 min avant », dicté) reste proposé : modifier la tâche ne le perd pas. */
    val rappels = (RAPPELS + listOfNotNull(tache?.rappelMinutes)).distinct().sortedDescending()
    var priorite by mutableStateOf(tache?.importance?.coerceAtLeast(2) ?: NORMALE)
    var energie by mutableStateOf(tache?.energie ?: Energie.MOYENNE)

    val echeance: Echeance
        get() =
            when (date) {
                null -> Echeance.SANS
                aujourdhui -> Echeance.AUJOURDHUI
                aujourdhui.plusDays(1) -> Echeance.DEMAIN
                else -> Echeance.AUTRE
            }

    fun choisir(e: Echeance) {
        date =
            when (e) {
                Echeance.AUJOURDHUI -> aujourdhui
                Echeance.DEMAIN -> aujourdhui.plusDays(1)
                Echeance.AUTRE -> date ?: aujourdhui.plusDays(2)
                Echeance.SANS -> null
            }
    }

    /** Sans heure : pas de réglage de rappel, la tâche est annoncée le jour même. */
    fun changement(): ChangementTache {
        val h = heure
        val quand = date?.atTime(h ?: LocalTime.of(HEURE_SANS_PRECISION, 0))?.atZone(zone)?.toInstant()
        return ChangementTache(titre.trim(), quand, priorite, energie, duree, if (h == null) null else rappel)
    }
}

/**
 * Fiche « Nouvelle tâche » ou « Modifier la tâche », en plein écran, dans le style de « Nouvelle note » :
 * dictée longue, texte, échéance, heure, durée, rappel, priorité et effort.
 */
@Composable
fun FicheTache(
    tache: Tache?,
    zone: ZoneId,
    onEnregistrer: (ChangementTache) -> Unit,
    onFermer: () -> Unit,
) {
    val s = remember { SaisieTache(tache, zone) }
    Dialog(onDismissRequest = onFermer, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(Espaces.l),
            ) {
                Text(
                    if (tache == null) "Nouvelle tâche" else "Modifier la tâche",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.ExtraBold,
                )
                BlocDictee(auTexte = { dit ->
                    s.titre =
                        listOf(s.titre, dit).filter { it.isNotBlank() }.joinToString(" ")
                })
                SectionFiche("Tâche") {
                    OutlinedTextField(
                        value = s.titre,
                        onValueChange = { s.titre = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                    )
                }
                ChampsQuand(s)
                ChampsReglages(s)
                Row(horizontalArrangement = Arrangement.spacedBy(Espaces.m)) {
                    OutlinedButton(onClick = onFermer, modifier = Modifier.weight(1f).height(52.dp)) { Text("Annuler") }
                    Button(
                        enabled = s.titre.isNotBlank(),
                        modifier = Modifier.weight(2f).height(52.dp),
                        onClick = {
                            onEnregistrer(s.changement())
                            onFermer()
                        },
                    ) { Text("Enregistrer la tâche") }
                }
            }
        }
    }
}

@Composable
private fun ChampsQuand(s: SaisieTache) {
    SectionFiche("Échéance") {
        Pastilles(Echeance.entries, s.echeance, { it.libelle }, s::choisir)
        if (s.echeance == Echeance.AUTRE) {
            ChoixDate("Date", s.date, { d -> d?.let { ReponsesAgenda.jourDit(it) } ?: "Choisir" }) { d ->
                d?.let {
                    s.date =
                        it
                }
            }
        }
    }
    if (s.date != null) {
        SectionFiche("Heure") {
            ChoixHeure(s.heure, s.heure?.let { Confirmation.heureDite(it) } ?: "Dans la journée", "Dans la journée") {
                s.heure =
                    it
            }
        }
    }
    if (s.heure !=
        null
    ) {
        SectionFiche(
            "Me la rappeler",
        ) { Pastilles(s.rappels, s.rappel, ::rappelDit) { s.rappelChoisi = it } }
    }
}

@Composable
private fun ChampsReglages(s: SaisieTache) {
    SectionFiche("Durée") { Pastilles(DUREES, s.duree, { "$it min" }) { s.duree = it } }
    SectionFiche("Priorité") {
        Pastilles(PRIORITES.map { it.first }, s.priorite, { p -> PRIORITES.first { it.first == p }.second }) {
            s.priorite =
                it
        }
    }
    SectionFiche("Effort") { Pastilles(EFFORTS.keys.toList(), s.energie, { EFFORTS.getValue(it) }) { s.energie = it } }
}
