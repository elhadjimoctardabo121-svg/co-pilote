package app.brasdroit.feature.donnees

import android.app.ActivityManager
import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.gmail.GmailAcces
import app.brasdroit.partage.PartageService
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * « Supprimer mes données » : révoque d'abord l'accès Gmail auprès de Google (chaque compte), puis efface
 * tout ce que CO-PILOTE garde sur le téléphone (tâches, notes, réglages, rappels, modèles téléchargés).
 * Android ferme alors l'application. Les rendez-vous de vos agendas Google restent chez Google.
 */
@HiltViewModel
class SuppressionViewModel
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
        private val gmail: GmailAcces,
        private val partage: PartageService,
    ) : ViewModel() {
        fun toutSupprimer() {
            viewModelScope.launch {
                partage.quitter()
                gmail.comptes.value.forEach { gmail.deconnecter(it) }
                contexte.getSystemService(ActivityManager::class.java).clearApplicationUserData()
            }
        }
    }
