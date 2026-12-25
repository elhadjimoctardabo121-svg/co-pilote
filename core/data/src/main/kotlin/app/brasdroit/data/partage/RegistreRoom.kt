package app.brasdroit.data.partage

import android.content.Context
import androidx.room.withTransaction
import app.brasdroit.data.db.BaseDeDonnees
import app.brasdroit.data.db.CourrierEntite
import app.brasdroit.data.db.LienDao
import app.brasdroit.data.db.LienEntite
import app.brasdroit.data.db.PartageDao
import app.brasdroit.data.db.PartageEntite
import app.brasdroit.domain.partage.Contenu
import app.brasdroit.domain.partage.Courrier
import app.brasdroit.domain.partage.EtatLien
import app.brasdroit.domain.partage.EtatPartage
import app.brasdroit.domain.partage.Lien
import app.brasdroit.domain.partage.Partage
import app.brasdroit.domain.partage.Registre
import app.brasdroit.domain.partage.Secrets
import app.brasdroit.domain.partage.Sens
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/** Personnes, tâches confiées et courrier, dans la base du téléphone ; les clés y sont chiffrées ([Coffre]). */
@Singleton
class RegistreRoom
    @Inject
    constructor(
        @ApplicationContext contexte: Context,
        private val base: BaseDeDonnees,
        private val personnes: LienDao,
        private val dao: PartageDao,
        private val coffre: CoffrePartage,
    ) : Registre {
        private val prefs = contexte.getSharedPreferences("partage", Context.MODE_PRIVATE)

        override var monNom: String
            get() = prefs.getString(NOM, "").orEmpty()
            set(valeur) = prefs.edit().putString(NOM, valeur).apply()

        override suspend fun <T> ensemble(bloc: suspend () -> T): T = base.withTransaction { bloc() }

        /** Une personne dont les clés sont illisibles est laissée de côté : on ne peut plus rien échanger avec elle. */
        override suspend fun liens(): List<Lien> =
            personnes.liens().mapNotNull { e ->
                val secrets = coffre.ouvrir(e.secrets)?.let(Secrets::decoder) ?: return@mapNotNull null
                val cree = Instant.ofEpochMilli(e.creeLeMs)
                Lien(e.id, e.nom, EtatLien.valueOf(e.etat), secrets, cree, e.numeroEnvoi, e.numeroRecu)
            }

        override suspend fun garder(lien: Lien): Long {
            val secrets = coffre.fermer(lien.secrets.encoder())
            val cree = lien.creeLe.toEpochMilli()
            return personnes
                .garderLien(
                    LienEntite(lien.id, lien.nom, lien.etat.name, secrets, cree, lien.numeroEnvoi, lien.numeroRecu),
                ).takeIf { lien.id == 0L } ?: lien.id
        }

        override suspend fun oublier(lienId: Long) = personnes.oublierLien(lienId)

        override suspend fun partages(): List<Partage> = dao.partages().map { it.versDomaine() }

        override suspend fun garder(partage: Partage): Long =
            dao.garderPartage(partage.versEntite()).takeIf { partage.id == 0L } ?: partage.id

        override suspend fun courrier(): List<Courrier> =
            dao.courrier().map { Courrier(it.id, it.boite, it.contenu, Instant.ofEpochMilli(it.creeLeMs)) }

        override suspend fun poster(courrier: Courrier) =
            dao.poster(CourrierEntite(0, courrier.boite, courrier.contenu, courrier.creeLe.toEpochMilli()))

        override suspend fun retirer(courrierId: Long) = dao.retirer(courrierId)

        private companion object {
            const val NOM = "mon_nom"
        }
    }

fun PartageEntite.versDomaine(): Partage =
    Partage(
        id = id,
        lienId = lienId,
        ref = ref,
        sens = Sens.valueOf(sens),
        etat = EtatPartage.valueOf(etat),
        contenu =
            Contenu(titre, echeanceMs?.let(Instant::ofEpochMilli), dureeMinutes, importance, energie, rappelMinutes),
        tacheId = tacheId,
        majLe = Instant.ofEpochMilli(majLeMs),
    )

private fun Partage.versEntite(): PartageEntite =
    PartageEntite(
        id = id,
        lienId = lienId,
        ref = ref,
        sens = sens.name,
        etat = etat.name,
        tacheId = tacheId,
        titre = contenu.titre,
        echeanceMs = contenu.echeance?.toEpochMilli(),
        dureeMinutes = contenu.dureeMinutes,
        importance = contenu.importance,
        energie = contenu.energie,
        rappelMinutes = contenu.rappelMinutes,
        majLeMs = majLe.toEpochMilli(),
    )
