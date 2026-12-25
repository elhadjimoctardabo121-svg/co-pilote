package app.brasdroit.partage

import android.content.Context
import app.brasdroit.domain.partage.Echanges
import app.brasdroit.rappels.Programmateur
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Accepter ou refuser, depuis l'écran ou la notification : même chemin, même résultat. */
@Singleton
class ReponsesPartage
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
        private val echanges: Echanges,
        private val programmateur: Programmateur,
        private val partage: PartageService,
    ) {
        private val portee = CoroutineScope(SupervisorJob() + Dispatchers.IO)

        fun repondre(
            partageId: Long,
            accepte: Boolean,
        ): Job =
            portee.launch {
                echanges.repondre(partageId, accepte, Instant.now())
                NotificationsPartage.retirer(contexte, partageId)
                if (accepte) programmateur.reprogrammer()
                partage.passer().join()
            }
    }
