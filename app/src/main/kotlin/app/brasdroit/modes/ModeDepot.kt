package app.brasdroit.modes

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import app.brasdroit.domain.modes.Mode
import app.brasdroit.domain.modes.ModeActif
import app.brasdroit.domain.modes.Modes
import app.brasdroit.widget.BrasDroitWidgetReceiver
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Mode actuel de l'assistant, gardé localement. Un mode échu est ignoré, jamais « resté bloqué ». */
@Singleton
class ModeDepot
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
    ) {
        private val prefs = contexte.getSharedPreferences("modes", Context.MODE_PRIVATE)
        private val _flux = MutableStateFlow(Modes.decoder(prefs.getString("mode", null)))
        val flux: StateFlow<ModeActif> = _flux
        val actif: ModeActif get() = _flux.value

        fun effectif(maintenant: Instant = Instant.now()): Mode = Modes.effectif(actif, maintenant)

        fun definir(nouveau: ModeActif) {
            prefs.edit().putString("mode", Modes.encoder(nouveau)).apply()
            _flux.value = nouveau
        }

        /**
         * Compteur observé par le widget : une session Glance déjà ouverte ne relit pas ses données toute seule,
         * elle se redessine quand ce compteur change.
         */
        val rafraichissements: StateFlow<Int> get() = _rafraichissements
        private val _rafraichissements = MutableStateFlow(0)

        /** Redessine le widget : session ouverte via le compteur, sinon via la diffusion de mise à jour du système. */
        fun rafraichirWidget() {
            _rafraichissements.value += 1
            val gestionnaire = AppWidgetManager.getInstance(contexte)
            val ids = gestionnaire.getAppWidgetIds(ComponentName(contexte, BrasDroitWidgetReceiver::class.java))
            if (ids.isEmpty()) return
            contexte.sendBroadcast(
                Intent(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                    .setClass(contexte, BrasDroitWidgetReceiver::class.java)
                    .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
            )
        }
    }
