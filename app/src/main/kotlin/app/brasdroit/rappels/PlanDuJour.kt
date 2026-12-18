package app.brasdroit.rappels

import app.brasdroit.data.agenda.AgendaRepository
import app.brasdroit.data.taches.TacheRepository
import app.brasdroit.domain.planning.Evenement
import app.brasdroit.domain.planning.Parametres
import app.brasdroit.domain.planning.Plan
import app.brasdroit.domain.planning.Planificateur
import app.brasdroit.domain.planning.Tache
import app.brasdroit.reglages.ReglagesDepot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** La journée telle qu'elle est maintenant, calculée hors de l'écran (alarmes, démarrage du téléphone). */
class Jour(
    val plan: Plan,
    val taches: List<Tache>,
    val evenementsDemain: List<Evenement>,
    /** Tâches terminées aujourd'hui (celles terminées avant la version 3 de la base n'ont pas de date). */
    val faitesAujourdhui: Int,
)

@Singleton
class PlanDuJour
    @Inject
    constructor(
        private val agenda: AgendaRepository,
        private val depot: TacheRepository,
        private val reglages: ReglagesDepot,
    ) {
        val parametres: Parametres get() = reglages.actuels.parametres()

        suspend fun calculer(maintenant: Instant): Jour =
            withContext(Dispatchers.IO) {
                val zone = parametres.zone
                val date = maintenant.atZone(zone).toLocalDate()
                val taches = depot.actives().first()
                val aujourdhui = agenda.evenements(date, zone)
                val plan = Planificateur.planifier(date, taches, aujourdhui, parametres, maintenant)
                Jour(
                    plan,
                    taches,
                    agenda.evenements(date.plusDays(1), zone),
                    depot.termineesAujourdhui(maintenant, zone),
                )
            }
    }
