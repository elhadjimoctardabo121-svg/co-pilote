package app.brasdroit.partage

import android.content.Context
import android.util.Log
import app.brasdroit.BuildConfig
import app.brasdroit.data.db.PartageDao
import app.brasdroit.data.partage.RegistreRoom
import app.brasdroit.domain.partage.Liaisons
import app.brasdroit.domain.partage.Nouvelle
import app.brasdroit.domain.partage.Tournee
import app.brasdroit.rappels.Programmateur
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Le partage vu du téléphone : quand passer au serveur, et quoi annoncer. On passe chaque minute
 * (seulement s'il y a au moins une personne), à l'ouverture, et peu après chaque changement d'une tâche confiée.
 */
@Singleton
class PartageService
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
        private val registre: RegistreRoom,
        private val dao: PartageDao,
        private val liaisons: Liaisons,
        private val tournee: Tournee,
        private val programmateur: Programmateur,
    ) {
        /** Faux si l'application a été construite sans adresse de serveur : le partage n'apparaît nulle part. */
        val disponible: Boolean = BuildConfig.PARTAGE_URL.isNotBlank() && BuildConfig.PARTAGE_CLE.isNotBlank()

        // Une erreur ici (stockage plein, clé perdue) ne doit jamais fermer l'application, ni donc couper les rappels.
        private val portee =
            CoroutineScope(
                SupervisorJob() + Dispatchers.IO +
                    CoroutineExceptionHandler {
                        _,
                        e,
                        ->
                        Log.w("Partage", "Manqué : ${e.javaClass.simpleName}")
                    },
            )

        /** Au démarrage de l'application : suit les changements des tâches confiées, d'où qu'ils viennent. */
        @OptIn(FlowPreview::class)
        fun demarrer() {
            if (!disponible) return
            portee.launch { programmer() }
            portee.launch {
                // 12 secondes : le temps du bouton « Annuler ». Un « Fait » défait ne part donc jamais.
                dao
                    .changements()
                    .distinctUntilChanged()
                    .drop(1)
                    .debounce(REFLEXION_MS)
                    .collect { passer() }
            }
        }

        /** Passe au serveur sans attendre le résultat. */
        fun passer(): Job =
            portee.launch {
                if (disponible) passage()
            }

        private suspend fun passage() {
            try {
                if (registre.liens().isEmpty() && registre.courrier().isEmpty()) return
                val maintenant = Instant.now()
                val nouvelles = tournee.faire(maintenant).nouvelles
                dao.purger(maintenant.minus(HISTORIQUE).toEpochMilli())
                if (nouvelles.any { it is Nouvelle.Changee }) programmateur.reprogrammer()
                nouvelles.forEach { NotificationsPartage.annoncer(contexte, it) }
            } finally {
                programmer()
            }
        }

        /** Prochain passage dans 1 minute, s'il y a quelqu'un ou du courrier ; sinon aucun réveil. */
        suspend fun programmer() {
            val utile = disponible && (registre.liens().isNotEmpty() || registre.courrier().isNotEmpty())
            AlarmePartage.programmer(contexte, utile)
        }

        /** « Supprimer mes données » : prévient chaque personne, si le réseau le permet, avant l'effacement. */
        suspend fun quitter() {
            if (!disponible) return
            val maintenant = Instant.now()
            registre.liens().forEach { liaisons.retirer(it.id, maintenant) }
            withTimeoutOrNull(DEPART_MS) { passer().join() }
        }

        private companion object {
            const val REFLEXION_MS = 12_000L
            const val DEPART_MS = 10_000L

            /** Les tâches confiées terminées, refusées ou annulées sont oubliées après 30 jours. */
            val HISTORIQUE: Duration = Duration.ofDays(30)
        }
    }
