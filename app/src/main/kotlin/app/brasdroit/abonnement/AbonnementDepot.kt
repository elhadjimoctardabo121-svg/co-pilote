package app.brasdroit.abonnement

import android.content.Context
import app.brasdroit.domain.abonnement.Activation
import app.brasdroit.domain.abonnement.CleAbonnement
import app.brasdroit.domain.abonnement.CodeActivation
import app.brasdroit.domain.abonnement.DonneesLicence
import app.brasdroit.domain.abonnement.EtatLicence
import app.brasdroit.domain.abonnement.Identifiant
import app.brasdroit.domain.abonnement.Lecture
import app.brasdroit.domain.abonnement.Licence
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/** Fonctions réservées aux abonnés (choix du 22/12/2026). Données, agenda, tâches, notes et rappels restent libres. */
enum class FonctionReservee(
    val libelle: String,
) {
    ASSISTANT("L'assistant vocal et les questions"),
    LANGAGE("Le modèle de langage"),
    GMAIL("La lecture des e-mails"),
    WIDGET("Le widget"),
    SECRETAIRE("Le mode secrétaire"),
    PARTAGE("Confier une tâche à une personne"),
}

/**
 * Abonnement gardé sur le téléphone, sans réseau : identifiant d'installation, premier jour (début de l'essai), fin
 * payée, date la plus récente vue et codes déjà utilisés. Effacer les données de l'application change l'identifiant.
 */
@Singleton
class AbonnementDepot
    @Inject
    constructor(
        @ApplicationContext contexte: Context,
    ) {
        private val prefs = contexte.getSharedPreferences("abonnement", Context.MODE_PRIVATE)

        /** Identifiant d'installation, « K7F2-9QXM », à donner au vendeur. */
        val identifiant: String =
            prefs.getString(ID, null) ?: Identifiant.nouveau().also { prefs.edit().putString(ID, it).apply() }

        init {
            if (!prefs.contains(PREMIER)) prefs.edit().putLong(PREMIER, LocalDate.now().toEpochDay()).apply()
        }

        private val _etat = MutableStateFlow(Licence.etat(donnees(), LocalDate.now()))
        val etat: StateFlow<EtatLicence> = _etat

        private val _requis = MutableSharedFlow<FonctionReservee>(extraBufferCapacity = 1)

        /** Une fonction réservée vient d'être demandée hors abonnement : l'écran propose de s'abonner. */
        val requis: SharedFlow<FonctionReservee> = _requis

        @Synchronized
        private fun donnees(): DonneesLicence {
            val premier = LocalDate.ofEpochDay(prefs.getLong(PREMIER, LocalDate.now().toEpochDay()))
            return DonneesLicence(
                premierJour = premier,
                finAbonnement = prefs.getLong(FIN, -1L).takeIf { it >= 0 }?.let(LocalDate::ofEpochDay),
                derniereDateVue = LocalDate.ofEpochDay(prefs.getLong(VUE, premier.toEpochDay())),
                codesUtilises =
                    prefs
                        .getStringSet(
                            CODES,
                            emptySet(),
                        ).orEmpty()
                        .mapNotNull { it.toLongOrNull() }
                        .toSet(),
            )
        }

        @Synchronized
        private fun enregistrer(d: DonneesLicence) {
            prefs
                .edit()
                .putLong(VUE, d.derniereDateVue.toEpochDay())
                .putLong(FIN, d.finAbonnement?.toEpochDay() ?: -1L)
                .putStringSet(CODES, d.codesUtilises.map { it.toString() }.toSet())
                .apply()
        }

        /** Relit l'état pour aujourd'hui ; retient la date du jour pour qu'un recul de l'horloge ne prolonge rien. */
        @Synchronized
        fun rafraichir(): EtatLicence {
            val aujourdhui = LocalDate.now()
            val d = Licence.vu(donnees(), aujourdhui)
            enregistrer(d)
            return Licence.etat(d, aujourdhui).also { _etat.value = it }
        }

        /** Vrai si les fonctions réservées sont ouvertes (essai, abonnement ou délai de grâce). */
        fun actif(): Boolean = rafraichir().actif

        /** Comme [actif], et, si fermé, demande à l'écran de proposer l'abonnement pour [fonction]. */
        fun autorise(fonction: FonctionReservee): Boolean = actif().also { if (!it) _requis.tryEmit(fonction) }

        /** Lit le code collé et l'active ; renvoie la phrase à afficher et vrai si c'est fait. */
        @Synchronized
        fun activer(texte: String): Pair<Boolean, String> =
            when (val l = CodeActivation.lire(texte, CodeActivation.clePublique(CleAbonnement.PUBLIQUE))) {
                is Lecture.Invalide -> false to l.raison
                is Lecture.Valide ->
                    when (val a = Licence.activer(donnees(), identifiant, l.contenu, LocalDate.now())) {
                        is Activation.Refusee -> false to a.raison
                        is Activation.Faite -> {
                            enregistrer(a.donnees)
                            rafraichir()
                            true to
                                "Abonnement activé (${l.contenu.formule.libelle}) jusqu'au ${dateLisible(
                                    a.fin,
                                )} inclus."
                        }
                    }
            }

        companion object {
            private const val ID = "identifiant"
            private const val PREMIER = "premier_jour"
            private const val FIN = "fin"
            private const val VUE = "derniere_vue"
            private const val CODES = "codes"
            private val JOUR = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.FRENCH)

            /** Les fins désignent le premier jour non couvert : on affiche la veille, dernier jour inclus. */
            fun dateLisible(fin: LocalDate): String = fin.minusDays(1).format(JOUR)
        }
    }
