package app.brasdroit.partage

import app.brasdroit.BuildConfig
import app.brasdroit.domain.partage.Contenu
import app.brasdroit.domain.partage.Depot
import app.brasdroit.domain.partage.Entree
import app.brasdroit.domain.partage.EtatPartage
import app.brasdroit.domain.partage.Nouvelle
import app.brasdroit.domain.partage.TelephoneSimule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.time.Instant

/**
 * Un échange complet entre deux téléphones simulés, par le vrai serveur : le vrai code de l'application, de bout en
 * bout. Lancé à la demande seulement (variable PARTAGE_REEL=oui) : les essais habituels ne touchent pas au réseau.
 */
class ServeurReelTest {
    private val facteur = FacteurSupabase(BuildConfig.PARTAGE_URL, BuildConfig.PARTAGE_CLE)

    @Test
    fun `du code a la tache faite, par le vrai serveur`() =
        runBlocking {
            assumeTrue(System.getenv("PARTAGE_REEL") == "oui")
            val moussa = TelephoneSimule("Moussa (essai)", facteur)
            val awa = TelephoneSimule("Awa (essai)", facteur)
            val t0 = Instant.now()
            val code = checkNotNull(moussa.liaisons.inviter("Awa (essai)", t0))
            assertEquals(Entree.Faite, awa.liaisons.entrer("Code : $code", t0))
            listOf(awa, moussa, awa).forEach { assertTrue(it.passage(t0).serveurJoint) }
            val contenu = Contenu("Essai é « à » 😀", t0.plusSeconds(3600), 30, 3, "MOYENNE", 60)
            val tache = moussa.carnet.ajouter(contenu, t0)
            assertNull(moussa.echanges.confier(tache, moussa.personne().id, t0))
            moussa.passage(t0)
            val recue = awa.passage(t0).nouvelles.single() as Nouvelle.Proposee
            assertEquals(contenu.titre, recue.partage.contenu.titre)
            awa.echanges.repondre(recue.partage.id, true, t0)
            awa.passage(t0)
            moussa.passage(t0)
            assertEquals(EtatPartage.ACCEPTEE, moussa.partage().etat)
            awa.carnet.terminer(checkNotNull(awa.partage().tacheId), t0)
            awa.passage(t0.plusSeconds(60))
            moussa.passage(t0.plusSeconds(60))
            assertTrue(
                moussa.carnet.taches
                    .getValue(tache)
                    .faite,
            )
            // Rien ne doit rester au serveur.
            val cles = listOf(moussa, awa).map { it.personne().secrets.cleBoite }
            assertEquals(emptyList<Any>(), facteur.relever(cles))
        }

    @Test
    fun `le serveur refuse une enveloppe au mauvais format`() =
        runBlocking {
            assumeTrue(System.getenv("PARTAGE_REEL") == "oui")
            assertEquals(Depot.REFUSE, facteur.deposer("0".repeat(64), "texte en clair"))
        }
}
