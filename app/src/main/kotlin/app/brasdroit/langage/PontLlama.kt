package app.brasdroit.langage

/** Pont JNI vers `moteur.cpp` (llama.cpp). Les fonctions natives sont sérialisées côté C++. */
object PontLlama {
    init {
        System.loadLibrary("brasdroit_llm")
    }

    /** 0 si le modèle est chargé, 1 sinon. */
    external fun charger(chemin: String): Int

    /** `null` si aucun modèle n'est chargé, si la génération échoue ou si le délai est dépassé (calcul interrompu). */
    external fun completer(
        invite: String,
        grammaire: String,
        maxJetons: Int,
        delaiMs: Int,
    ): String?

    external fun liberer()

    external fun infoSysteme(): String
}
