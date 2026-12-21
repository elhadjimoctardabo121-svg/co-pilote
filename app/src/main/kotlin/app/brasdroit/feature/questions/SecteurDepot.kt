package app.brasdroit.feature.questions

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Le secteur d'activité choisi pour la carte des questions ; `null` tant qu'il n'a pas été choisi. */
@Singleton
class SecteurDepot
    @Inject
    constructor(
        @ApplicationContext contexte: Context,
    ) {
        private val memoire = contexte.getSharedPreferences("banque", Context.MODE_PRIVATE)
        private val _secteur = MutableStateFlow(memoire.getString(CLE, null))
        val secteur: StateFlow<String?> = _secteur

        fun choisir(secteur: String) {
            memoire.edit().putString(CLE, secteur).apply()
            _secteur.value = secteur
        }

        private companion object {
            const val CLE = "secteur"
        }
    }
