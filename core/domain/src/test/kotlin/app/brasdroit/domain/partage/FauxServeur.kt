package app.brasdroit.domain.partage

/** Le serveur, avec les mêmes règles que serveur/partage.sql, et de quoi simuler les pannes. */
class FauxServeur : Facteur {
    val enveloppes = mutableListOf<Enveloppe>()
    val vues = mutableListOf<Enveloppe>()
    var enPanne = false

    /** Le dépôt réussit mais la réponse se perd : le téléphone croit à un échec et recommence. */
    var reponsePerdue = false
    var effacementEnPanne = false
    private var suivant = 1L

    override suspend fun deposer(
        boite: String,
        contenu: String,
    ): Depot {
        if (enPanne) return Depot.PLUS_TARD
        check(Regex("[0-9a-f]{64}").matches(boite) && contenu.length in 40..8000)
        val e = Enveloppe(suivant++, boite, contenu)
        enveloppes += e
        vues += e
        return if (reponsePerdue) Depot.PLUS_TARD else Depot.FAIT
    }

    override suspend fun relever(cles: List<String>): List<Enveloppe>? {
        if (enPanne) return null
        check(cles.size <= Facteur.CLES_MAX)
        val boites = cles.map(Chiffre::boite)
        return enveloppes.filter { it.boite in boites }.sortedBy { it.id }.take(Facteur.LOT)
    }

    override suspend fun effacer(
        cles: List<String>,
        ids: List<Long>,
    ): Boolean {
        if (enPanne || effacementEnPanne) return false
        val boites = cles.map(Chiffre::boite)
        enveloppes.removeAll { it.id in ids && it.boite in boites }
        return true
    }
}
