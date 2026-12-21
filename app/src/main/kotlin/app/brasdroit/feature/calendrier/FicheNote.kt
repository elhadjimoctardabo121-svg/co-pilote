package app.brasdroit.feature.calendrier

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

/** Quand rappeler la note : une seule fois, jamais avant (règle du 21/12/2026). */
private enum class RappelNote(
    val libelle: String,
) {
    NON("Non"),
    HEURE("À une heure"),
    VEILLE("La veille à 18 h"),
    MATIN("Le jour même à 8 h"),
}

private const val HEURE_VEILLE = 18
private const val HEURE_MATIN = 8
private const val HEURE_PROPOSEE = 17

/** Ce qui est en cours de saisie. */
private class SaisieNote(
    jour: LocalDate,
) {
    var texte by mutableStateOf("")
    var date by mutableStateOf(jour)
    var rappel by mutableStateOf(RappelNote.NON)
    var heure by mutableStateOf(LocalTime.of(HEURE_PROPOSEE, 0))
    var importante by mutableStateOf(false)

    fun valeur(zone: ZoneId): NouvelleNote {
        val quand =
            when (rappel) {
                RappelNote.NON -> null
                RappelNote.HEURE -> date.atTime(heure)
                RappelNote.VEILLE -> date.minusDays(1).atTime(HEURE_VEILLE, 0)
                RappelNote.MATIN -> date.atTime(HEURE_MATIN, 0)
            }
        return NouvelleNote(texte, date, quand?.atZone(zone)?.toInstant(), importante)
    }
}

/** Fiche « Nouvelle note », en plein écran : dictée longue, texte, jour, rappel et importance. */
@Composable
fun FicheNote(
    jour: LocalDate,
    zone: ZoneId,
    onEnregistrer: (NouvelleNote) -> Unit,
    onFermer: () -> Unit,
) {
    val s = remember { SaisieNote(jour) }
    Dialog(onDismissRequest = onFermer, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(Espaces.l),
            ) {
                Text("Nouvelle note", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold)
                BlocDictee(auTexte = { dit ->
                    s.texte =
                        listOf(s.texte, dit).filter { it.isNotBlank() }.joinToString(" ")
                })
                SectionFiche("Texte") {
                    OutlinedTextField(
                        value = s.texte,
                        onValueChange = { s.texte = it },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 4,
                    )
                }
                SectionFiche("Jour") {
                    ChoixDate(
                        "Jour de la note",
                        s.date,
                        { d -> d?.let { ReponsesAgenda.jourDit(it) } ?: "Choisir" },
                    ) { d ->
                        d?.let { s.date = it }
                    }
                }
                ChampsRappel(s)
                Row(horizontalArrangement = Arrangement.spacedBy(Espaces.m)) {
                    OutlinedButton(onClick = onFermer, modifier = Modifier.weight(1f).height(52.dp)) { Text("Annuler") }
                    Button(
                        enabled = s.texte.isNotBlank(),
                        modifier = Modifier.weight(2f).height(52.dp),
                        onClick = {
                            onEnregistrer(s.valeur(zone))
                            onFermer()
                        },
                    ) { Text("Enregistrer la note") }
                }
            }
        }
    }
}

@Composable
private fun ChampsRappel(s: SaisieNote) {
    SectionFiche("Me la rappeler") {
        Pastilles(RappelNote.entries, s.rappel, { it.libelle }) { s.rappel = it }
        if (s.rappel == RappelNote.HEURE) {
            ChoixHeure(
                s.heure,
                Confirmation.heureDite(s.heure),
                titre = "Heure du rappel",
            ) { h -> h?.let { s.heure = it } }
        }
    }
    SectionFiche("Importance") {
        Pastilles(listOf(false, true), s.importante, { if (it) "Importante" else "Normale" }) { s.importante = it }
    }
}
