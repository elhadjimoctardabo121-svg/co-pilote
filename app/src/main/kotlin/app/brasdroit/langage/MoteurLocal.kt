package app.brasdroit.langage

import app.brasdroit.domain.langage.ModeleLangage
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Point de branchement du modèle de langage local (llama.cpp par JNI, phase P4).
 *
 * État honnête : **aucun moteur n'est encore embarqué**. Cette classe répond « indisponible », donc l'application
 * garde le comportement par règles. Quand le moteur natif sera compilé et testé, seule cette classe changera.
 */
@Singleton
class MoteurLocal
    @Inject
    constructor() : ModeleLangage {
        override val disponible: Boolean = false

        override suspend fun completer(
            invite: String,
            grammaire: String,
        ): String? = null
    }
