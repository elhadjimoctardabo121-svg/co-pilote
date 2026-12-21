package app.brasdroit.data.agenda

import app.brasdroit.data.db.EvenementLocalDao
import app.brasdroit.data.db.EvenementLocalEntite
import app.brasdroit.domain.planning.Evenement
import kotlinx.coroutines.flow.Flow
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Les rendez-vous créés dans CO-PILOTE. Leurs identifiants sont négatifs : ils ne se mêlent pas à ceux d'Android. */
@Singleton
class EvenementLocalRepository
    @Inject
    constructor(
        private val dao: EvenementLocalDao,
    ) {
        suspend fun ajouter(
            titre: String,
            debut: Instant,
            fin: Instant,
            lieu: String?,
            rappelMinutes: Int?,
            maintenant: Instant,
        ): Long {
            require(titre.isNotBlank()) { "Le titre ne peut pas être vide." }
            require(fin.isAfter(debut)) { "La fin doit suivre le début." }
            return dao.inserer(
                EvenementLocalEntite(
                    titre = titre.trim(),
                    debutMs = debut.toEpochMilli(),
                    finMs = fin.toEpochMilli(),
                    lieu = lieu?.trim()?.takeIf { it.isNotEmpty() },
                    rappelMinutes = rappelMinutes,
                    creeLeMs = maintenant.toEpochMilli(),
                ),
            )
        }

        suspend fun supprimer(id: Long) = dao.supprimer(-id)

        /** Le rendez-vous tel qu'il est enregistré (identifiant négatif du domaine), pour pouvoir annuler. */
        suspend fun lire(id: Long): EvenementLocalEntite? = dao.parId(-id)

        /** Modifie ou remet en place un rendez-vous de l'application. */
        suspend fun remplacer(e: EvenementLocalEntite) = dao.remplacer(e)

        /** Appel bloquant : à lancer hors du fil principal. */
        fun entre(
            debut: Instant,
            fin: Instant,
        ): List<Evenement> =
            dao.entre(debut.toEpochMilli(), fin.toEpochMilli()).map {
                Evenement(
                    id = -it.id,
                    titre = if (it.lieu == null) it.titre else "${it.titre} (${it.lieu})",
                    debut = Instant.ofEpochMilli(it.debutMs),
                    fin = Instant.ofEpochMilli(it.finMs),
                    rappelMinutes = it.rappelMinutes,
                )
            }

        fun changements(): Flow<List<Long>> = dao.identifiants()

        /** Appel bloquant : les rendez-vous locaux à venir. */
        fun avenir(maintenant: Instant): List<EvenementLocalEntite> = dao.avenir(maintenant.toEpochMilli())
    }
