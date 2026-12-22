package app.brasdroit.feature.enregistreur

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import app.brasdroit.data.agenda.AgendaChoix
import app.brasdroit.data.agenda.AgendaEcriture
import app.brasdroit.data.agenda.AgendaRepository
import app.brasdroit.data.agenda.Destination
import app.brasdroit.domain.voix.AnalyseurCommande
import app.brasdroit.domain.voix.Brouillon
import app.brasdroit.domain.voix.Brouillons
import app.brasdroit.domain.voix.ChangementsAgenda
import app.brasdroit.domain.voix.Commande
import app.brasdroit.domain.voix.Manque
import app.brasdroit.rappels.PlanDuJour
import app.brasdroit.voix.Ecoute
import app.brasdroit.voix.EtatModele
import app.brasdroit.voix.ModeleVosk
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import javax.inject.Inject

/** Ce que l'enregistreur a compris, à confirmer avant d'écrire dans l'agenda. */
data class Proposition(
    val brouillon: Brouillon,
    val agenda: AgendaChoix?,
    /** Un rendez-vous semblable déjà prévu ce jour-là, dit en clair ; `null` : aucun. */
    val doublon: String?,
)

/**
 * L'enregistreur d'événements (bas de l'écran Aujourd'hui) : dicter ou écrire → analyse sur le téléphone →
 * fiche à confirmer → écriture dans l'agenda choisi (Google Agenda pour un compte Google). Sans réseau, Android
 * garde l'événement et l'envoie à Google au retour du réseau. Rien n'est envoyé à une IA.
 */
@HiltViewModel
class EnregistreurViewModel
    @Inject
    constructor(
        private val ecoute: Ecoute,
        private val modele: ModeleVosk,
        private val ecriture: AgendaEcriture,
        private val agenda: AgendaRepository,
        plans: PlanDuJour,
    ) : ViewModel() {
        private val zone = plans.parametres.zone
        val occupePar: StateFlow<String?> = ecoute.occupePar
        val partiel: StateFlow<String> = ecoute.partiel
        private val _proposition = MutableStateFlow<Proposition?>(null)
        val proposition: StateFlow<Proposition?> = _proposition
        private val _message = MutableStateFlow<String?>(null)
        val message: StateFlow<String?> = _message

        private val _question = MutableStateFlow<Manque?>(null)

        /** La question en cours quand il manque une information (titre, jour, heure) ; `null` : aucune. */
        val question: StateFlow<Manque?> = _question
        private var enCours: Brouillon? = null

        /** Dictée longue (jusqu'à « Terminer ») ; [auTexte] reçoit tout le texte dicté. */
        fun dicter(auTexte: (String) -> Unit) {
            when {
                modele.etat.value != EtatModele.PRET && ecoute.occupePar.value == null ->
                    _message.value =
                        "La voix n'est pas encore prête : écrivez l'événement, ou réessayez dans un instant."
                ecoute.occupePar.value == Ecoute.ENREGISTREUR -> ecoute.terminer()
                ecoute.occupePar.value != null -> Unit // le micro principal écoute : bouton grisé
                else -> {
                    _message.value = null
                    ecoute.demarrer(Ecoute.ENREGISTREUR) { texte -> if (texte.isNotBlank()) auTexte(texte) }
                }
            }
        }

        /** Vrai si la phrase demande de modifier, déplacer ou annuler un rendez-vous existant. */
        fun estModification(texte: String): Boolean =
            when (AnalyseurCommande.analyser(texte)) {
                is Commande.DeplacerEvenement, is Commande.AnnulerEvenement, is Commande.ChangerEvenement -> true
                else -> false
            }

        /** Réponse à la question en cours ; une fois tout connu, la fiche à confirmer s'affiche. */
        fun repondre(texte: String) {
            val b = enCours ?: return
            val manque = _question.value ?: return
            avancer(Brouillons.completer(b, manque, texte, LocalDate.now(zone)))
        }

        private fun avancer(b: Brouillon) {
            val reste = Brouillons.manques(b)
            if (reste.isEmpty()) {
                enCours = null
                _question.value = null
                viewModelScope.launch { _proposition.value = fiche(b) }
            } else {
                enCours = b
                _question.value = reste.first()
            }
        }

        fun proposer(texte: String) {
            val aujourdhui = LocalDate.now(zone)
            avancer(Brouillons.pourAgenda(texte, aujourdhui, aujourdhui))
        }

        private suspend fun fiche(b: Brouillon): Proposition {
            val (agendas, defaut) = withContext(Dispatchers.IO) { ecriture.agendas() to ecriture.cible() }
            val nomme =
                b.agenda?.let { n ->
                    val cherche = AnalyseurCommande.normaliser(n)
                    agendas.firstOrNull { AnalyseurCommande.normaliser(it.nom).contains(cherche) }
                }
            return Proposition(b, nomme ?: defaut, doublon(b))
        }

        /** Ajoute tel quel ; sans heure, ouvre la fiche complète pour la choisir. */
        fun ajouter(
            p: Proposition,
            ouvrirFiche: () -> Unit,
        ) {
            val b = p.brouillon
            val heure = b.heure
            if (!b.complet || heure == null) return ouvrirFiche()
            viewModelScope.launch {
                val debut =
                    b.date
                        .atTime(heure)
                        .atZone(zone)
                        .toInstant()
                val fin = debut.plus(Duration.ofMinutes((b.dureeMinutes ?: DUREE_PAR_DEFAUT).toLong()))
                val ou =
                    ecriture.creer(
                        b.titre.trim(),
                        debut,
                        fin,
                        b.lieu,
                        b.rappelMinutes,
                        zone,
                        Instant.now(),
                        b.repetition,
                        agendaId = p.agenda?.id,
                    )
                val ajoute = "Ajouté : « ${b.titre.trim()} », ${ChangementsAgenda.quandDit(debut, zone)}."
                // Google Agenda à jour tout de suite : on demande la synchronisation sans attendre les 15 minutes.
                agenda.synchroniser()
                termine(
                    ajoute +
                        when (ou) {
                            Destination.GOOGLE_AGENDA -> " Envoyé à Google Agenda dès que le téléphone est en ligne."
                            Destination.AGENDA_TELEPHONE -> " Il est dans l'agenda du téléphone."
                            Destination.CO_PILOTE -> " Gardé dans CO-PILOTE : autorisez l'écriture de l'agenda."
                        },
                )
            }
        }

        fun annuler() {
            _proposition.value = null
            _question.value = null
            enCours = null
        }

        /** Affiche le résultat de l'enregistrement (fait par le formulaire commun). */
        fun termine(message: String?) {
            _proposition.value = null
            if (message != null) agenda.synchroniser()
            if (message != null) _message.value = message
        }

        /** Même titre (ou presque) le même jour, à moins d'une heure d'écart : sans doute déjà noté. */
        private companion object {
            const val DUREE_PAR_DEFAUT = 60
        }

        private suspend fun doublon(b: Brouillon): String? {
            val heure = b.heure
            val titre = AnalyseurCommande.normaliser(b.titre)
            if (titre.isBlank()) return null
            val jour = withContext(Dispatchers.IO) { agenda.evenements(b.date, zone) }
            val proche =
                jour.firstOrNull { e ->
                    val t = AnalyseurCommande.normaliser(e.titre)
                    val memeTitre = t == titre || t.contains(titre) || titre.contains(t)
                    val ecart =
                        heure?.let {
                            Duration
                                .between(
                                    b.date
                                        .atTime(it)
                                        .atZone(zone)
                                        .toInstant(),
                                    e.debut,
                                ).abs()
                        }
                    memeTitre && (ecart == null || ecart <= Duration.ofHours(1))
                } ?: return null
            return "« ${proche.titre} » est déjà prévu ${ChangementsAgenda.quandDit(proche.debut, zone)}."
        }
    }
