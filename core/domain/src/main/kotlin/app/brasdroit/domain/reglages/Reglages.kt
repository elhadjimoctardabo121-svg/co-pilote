package app.brasdroit.domain.reglages

import app.brasdroit.domain.planning.Parametres
import app.brasdroit.domain.planning.PlageProtegee
import app.brasdroit.domain.rappels.Horaires
import app.brasdroit.domain.rappels.Insistance
import app.brasdroit.domain.rappels.RegleRelances
import java.time.LocalTime
import java.time.format.DateTimeParseException

/**
 * Ce que l'utilisateur règle lui-même. Aucune plage protégée n'est préremplie : prière, repas, famille et sommeil
 * sont à saisir, jamais devinés.
 */
data class Reglages(
    val brief: LocalTime = LocalTime.of(10, 0),
    val bilan: LocalTime = LocalTime.of(20, 0),
    val avanceMinutes: Int = 60,
    val debutJournee: LocalTime = LocalTime.of(7, 0),
    val finJournee: LocalTime = LocalTime.of(21, 0),
    val plages: List<PlageProtegee> = emptyList(),
    val relances: Boolean = true,
    val relanceMinutes: Int = 120,
    val verificationHeures: Int = 3,
    val courrielMinutes: Int = COURRIEL_DEFAUT,
    /** Notification fixe avec le prochain rendez-vous et les tâches du jour. */
    val resume: Boolean = true,
    /** « Réunion terminée : une note ou une suite à donner ? » à la fin de chaque rendez-vous. */
    val finReunion: Boolean = true,
    /** Heures de silence la nuit : ni point de contrôle, ni relance, ni annonce d'e-mails. */
    val silenceDebut: LocalTime = LocalTime.of(22, 0),
    val silenceFin: LocalTime = LocalTime.of(6, 0),
    /** Apparence de l'application : sombre (par défaut), claire, ou comme le téléphone. */
    val apparence: Apparence = Apparence.SOMBRE,
) {
    init {
        require(avanceMinutes in AVANCE_MIN..AVANCE_MAX) { "L'avance va de $AVANCE_MIN à $AVANCE_MAX minutes." }
        require(verificationHeures in 0..VERIFICATION_MAX) {
            "Le point de contrôle va de 0 (coupé) à $VERIFICATION_MAX heures."
        }
        require(courrielMinutes == 0 || courrielMinutes in COURRIEL_MIN..COURRIEL_MAX) {
            "Les e-mails se vérifient toutes les $COURRIEL_MIN à $COURRIEL_MAX minutes, ou jamais."
        }
        require(debutJournee.isBefore(finJournee)) { "La journée doit finir après son début." }
        require(relanceMinutes in Insistance.INTERVALLE_MIN..Insistance.INTERVALLE_MAX) {
            "L'intervalle des relances va de ${Insistance.INTERVALLE_MIN} à ${Insistance.INTERVALLE_MAX} minutes."
        }
    }

    fun parametres(): Parametres =
        Parametres(debutJournee = debutJournee, finJournee = finJournee, plagesProtegees = plages)

    fun horaires(): Horaires =
        Horaires(
            brief = brief,
            bilan = bilan,
            avanceMinutes = avanceMinutes.toLong(),
            verificationHeures = verificationHeures,
            courrielMinutes = courrielMinutes,
            debutJournee = debutJournee,
            finJournee = finJournee,
            finReunion = finReunion,
            silenceDebut = silenceDebut,
            silenceFin = silenceFin,
        )

    fun regleRelances(): RegleRelances = RegleRelances(relanceMinutes, brief, bilan, debutJournee, finJournee, plages)

    /** Texte simple, une ligne par réglage, relu par [decoder]. */
    fun encoder(): String =
        buildList {
            add("brief=$brief")
            add("bilan=$bilan")
            add("avance=$avanceMinutes")
            add("debut=$debutJournee")
            add("fin=$finJournee")
            add("relances=$relances")
            add("relance=$relanceMinutes")
            add("verification=$verificationHeures")
            add("courriel=$courrielMinutes")
            add("resume=$resume")
            add("finreunion=$finReunion")
            add("silence_debut=$silenceDebut")
            add("silence_fin=$silenceFin")
            add("apparence=${apparence.name}")
            plages.forEach { add("plage=${nettoye(it.nom)}|${it.debut}|${it.fin}") }
        }.joinToString("\n")

    companion object {
        const val AVANCE_MIN = 5
        const val AVANCE_MAX = 120
        const val VERIFICATION_MAX = 12
        const val COURRIEL_DEFAUT = 15
        const val COURRIEL_MIN = 15
        const val COURRIEL_MAX = 240

        private fun nettoye(nom: String) = nom.replace('|', ' ').replace('\n', ' ').trim()

        /** Relit un texte abîmé sans planter : chaque valeur illisible retombe sur sa valeur par défaut. */
        fun decoder(texte: String?): Reglages {
            val defauts = Reglages()
            if (texte.isNullOrBlank()) return defauts
            val lignes = texte.lines().mapNotNull { l -> l.split('=', limit = 2).takeIf { it.size == 2 } }

            fun valeur(cle: String) = lignes.firstOrNull { it[0] == cle }?.get(1)
            val debut = heure(valeur("debut")) ?: defauts.debutJournee
            val fin = heure(valeur("fin")) ?: defauts.finJournee
            val journeeValide = debut.isBefore(fin)
            return Reglages(
                brief = heureOu(valeur("brief"), defauts.brief),
                bilan = heureOu(valeur("bilan"), defauts.bilan),
                avanceMinutes =
                    valeur("avance")?.toIntOrNull()?.takeIf { it in AVANCE_MIN..AVANCE_MAX } ?: defauts.avanceMinutes,
                debutJournee = if (journeeValide) debut else defauts.debutJournee,
                finJournee = if (journeeValide) fin else defauts.finJournee,
                plages = lignes.filter { it[0] == "plage" }.mapNotNull { plage(it[1]) },
                relances = oui(valeur("relances"), defauts.relances),
                resume = oui(valeur("resume"), defauts.resume),
                finReunion = oui(valeur("finreunion"), defauts.finReunion),
                silenceDebut = heureOu(valeur("silence_debut"), defauts.silenceDebut),
                silenceFin = heureOu(valeur("silence_fin"), defauts.silenceFin),
                apparence = Apparence.lire(valeur("apparence")),
                courrielMinutes = entier(valeur("courriel"), COURRIEL_MIN..COURRIEL_MAX, 0) ?: defauts.courrielMinutes,
                verificationHeures = entier(valeur("verification"), 0..VERIFICATION_MAX) ?: defauts.verificationHeures,
                relanceMinutes =
                    valeur("relance")?.toIntOrNull()?.takeIf {
                        it in
                            Insistance.INTERVALLE_MIN..Insistance.INTERVALLE_MAX
                    }
                        ?: defauts.relanceMinutes,
            )
        }

        private fun heureOu(
            texte: String?,
            defaut: LocalTime,
        ): LocalTime = heure(texte) ?: defaut

        private fun oui(
            texte: String?,
            defaut: Boolean,
        ): Boolean = texte?.toBooleanStrictOrNull() ?: defaut

        /** Un entier dans [plage] (ou égal à [aussi]), sinon null. */
        private fun entier(
            texte: String?,
            plage: IntRange,
            aussi: Int? = null,
        ): Int? = texte?.toIntOrNull()?.takeIf { it in plage || it == aussi }

        private fun heure(texte: String?): LocalTime? =
            try {
                texte?.let { LocalTime.parse(it) }
            } catch (_: DateTimeParseException) {
                null
            }

        private fun plage(texte: String): PlageProtegee? {
            val morceaux = texte.split('|')
            if (morceaux.size != 3 || morceaux[0].isBlank()) return null
            val debut = heure(morceaux[1]) ?: return null
            val fin = heure(morceaux[2]) ?: return null
            return if (debut == fin) null else PlageProtegee(morceaux[0], debut, fin)
        }
    }
}

/** Sombre (bleu nuit, par défaut), claire (beige), ou comme le réglage du téléphone. */
enum class Apparence(
    val libelle: String,
) {
    SOMBRE("Sombre"),
    CLAIRE("Claire"),
    SYSTEME("Comme le téléphone"),
    ;

    companion object {
        fun lire(texte: String?): Apparence = entries.firstOrNull { it.name == texte } ?: SOMBRE
    }
}
