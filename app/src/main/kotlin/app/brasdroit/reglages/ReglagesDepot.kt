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

        init {
            // Décembre 2026 : le point de contrôle passe de 4 h à 2 h. Une seule fois, et seulement si l'ancien
            // intervalle par défaut était gardé ; un réglage choisi autrement (ou coupé) n'est pas touché.
            if (!memoire.getBoolean(CONTROLE_2H, false)) {
                if (_flux.value.verificationHeures == ANCIEN_INTERVALLE) modifier { it.copy(verificationHeures = 2) }
                memoire.edit().putBoolean(CONTROLE_2H, true).apply()
            }
            // Version 0.16 : le point de contrôle par défaut passe à 3 h. Les 2 h venaient de la conversion
            // automatique précédente, pas d'un choix : on les passe à 3 h une seule fois. Un autre choix est gardé.
            if (!memoire.getBoolean(CONTROLE_3H, false)) {
                if (_flux.value.verificationHeures == 2) modifier { it.copy(verificationHeures = 3) }
                memoire.edit().putBoolean(CONTROLE_3H, true).apply()
            }
            // Version 0.17 : les rendez-vous sont rappelés 1 h avant puis toutes les 30 min. Les 30 min d'avant étaient
            // la valeur par défaut, pas un choix : on passe à 1 h une seule fois. Un autre choix est gardé.
            if (!memoire.getBoolean(RAPPEL_1H, false)) {
                if (_flux.value.avanceMinutes == ANCIENNE_AVANCE) modifier { it.copy(avanceMinutes = NOUVELLE_AVANCE) }
                memoire.edit().putBoolean(RAPPEL_1H, true).apply()
            }
            // 22/12/2026 : mode secrétaire actif dès l'installation (une seule fois ; on peut le couper ensuite).
            if (!memoire.getBoolean(SECRETAIRE, false)) {
                modifier { it.copy(resume = true, finReunion = true) }
                memoire.edit().putBoolean(SECRETAIRE, true).apply()
            }
            // 21/12/2026 : e-mails analysés toutes les 15 min (30 min était l'ancien défaut, pas un choix).
            if (!memoire.getBoolean(COURRIEL_15, false)) {
                if (_flux.value.courrielMinutes ==
                    ANCIEN_COURRIEL
                ) {
                    modifier { it.copy(courrielMinutes = NOUVEAU_COURRIEL) }
                }
                memoire.edit().putBoolean(COURRIEL_15, true).apply()
            }
        }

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
            const val CONTROLE_2H = "controle_2h"
            const val CONTROLE_3H = "controle_3h"
            const val RAPPEL_1H = "rappel_1h"
            const val ANCIENNE_AVANCE = 30
            const val NOUVELLE_AVANCE = 60
            const val COURRIEL_15 = "courriel_15"
            const val SECRETAIRE = "secretaire_par_defaut"
            const val ANCIEN_COURRIEL = 30
            const val NOUVEAU_COURRIEL = 15
            const val ANCIEN_INTERVALLE = 4
        }
    }
