package app.brasdroit.reglages

import android.content.Context
import app.brasdroit.domain.reglages.Reglages
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Réglages gardés sur le téléphone (préférences privées de l'application), rien ailleurs. */
@Singleton
class ReglagesDepot
    @Inject
    constructor(
        @ApplicationContext contexte: Context,
    ) {
        private val memoire = contexte.getSharedPreferences("reglages", Context.MODE_PRIVATE)
        private val _flux = MutableStateFlow(Reglages.decoder(memoire.getString(CLE, null)))

        val flux: StateFlow<Reglages> = _flux
        val actuels: Reglages get() = _flux.value

        /** Applique [changement] ; renvoie faux, sans rien changer, si le résultat est invalide. */
        fun modifier(changement: (Reglages) -> Reglages): Boolean {
            val nouveau =
                try {
                    changement(_flux.value)
                } catch (_: IllegalArgumentException) {
                    return false
                }
            memoire.edit().putString(CLE, nouveau.encoder()).apply()
            _flux.value = nouveau
            return true
        }

        private companion object {
            const val CLE = "texte"
        }
    }
