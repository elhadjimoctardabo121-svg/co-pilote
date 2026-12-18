package app.brasdroit.feature.aujourdhui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.data.db.CategorieDao
import app.brasdroit.data.db.TacheDao
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class EtatAujourdhui(
    val date: LocalDate,
    val nombreTachesDuJour: Int = 0,
    val nombreCategories: Int = 0,
)

@HiltViewModel
class AujourdhuiViewModel
    @Inject
    constructor(
        tacheDao: TacheDao,
        categorieDao: CategorieDao,
    ) : ViewModel() {
        private val zone = ZoneId.of("Africa/Dakar")
        private val aujourdhui: LocalDate = LocalDate.now(zone)

        val etat: StateFlow<EtatAujourdhui> =
            combine(
                tacheDao.duJour(
                    debutMs = aujourdhui.atStartOfDay(zone).toInstant().toEpochMilli(),
                    finMs =
                        aujourdhui
                            .plusDays(1)
                            .atStartOfDay(zone)
                            .toInstant()
                            .toEpochMilli(),
                ),
                categorieDao.toutes(),
            ) { taches, categories ->
                EtatAujourdhui(aujourdhui, taches.size, categories.size)
            }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), EtatAujourdhui(aujourdhui))
    }
