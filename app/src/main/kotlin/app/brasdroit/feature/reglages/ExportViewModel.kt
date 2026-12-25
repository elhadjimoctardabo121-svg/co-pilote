package app.brasdroit.feature.reglages

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.data.notes.NoteRepository
import app.brasdroit.data.partage.RegistreRoom
import app.brasdroit.data.taches.TacheRepository
import app.brasdroit.domain.export.ExportJson
import app.brasdroit.reglages.ReglagesDepot
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.time.Instant
import javax.inject.Inject

/** Export des données locales (tâches, notes, réglages, personnes liées) dans un fichier JSON choisi. */
@HiltViewModel
class ExportViewModel
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
        private val taches: TacheRepository,
        private val reglages: ReglagesDepot,
        private val notes: NoteRepository,
        private val registre: RegistreRoom,
    ) : ViewModel() {
        private val _message = MutableStateFlow<String?>(null)
        val message: StateFlow<String?> = _message

        val nomFichier: String get() = "bras-droit-export-${Instant.now().toString().take(DATE)}.json"

        fun exporter(destination: Uri) {
            viewModelScope.launch {
                _message.value =
                    withContext(Dispatchers.IO) {
                        try {
                            val liste = taches.toutesPourExport()
                            val json =
                                ExportJson.construire(
                                    Instant.now(),
                                    taches.nomsCategories(),
                                    liste,
                                    reglages.actuels.encoder(),
                                    notes.toutes(),
                                    ExportJson.personnes(registre.liens(), registre.partages()),
                                )
                            contexte.contentResolver.openOutputStream(destination)?.use {
                                it.write(json.toByteArray(Charsets.UTF_8))
                            } ?: throw IOException("écriture impossible")
                            "Export terminé : ${liste.size} tâche(s)."
                        } catch (e: IOException) {
                            Log.w("Export", "Échec : ${e.message}")
                            "Export impossible (écriture refusée ou espace insuffisant)."
                        }
                    }
            }
        }

        private companion object {
            const val DATE = 10
        }
    }
