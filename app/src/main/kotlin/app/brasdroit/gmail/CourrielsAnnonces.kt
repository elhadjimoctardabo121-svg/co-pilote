package app.brasdroit.gmail

import android.content.Context
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Mémoire des e-mails déjà annoncés : seulement leurs identifiants Gmail, jamais un mot de leur contenu.
 * La première vérification annonce tous les messages non lus ; ensuite, seulement les nouveaux.
 */
@Singleton
class CourrielsAnnonces
    @Inject
    constructor(
        @ApplicationContext contexte: Context,
    ) {
        private val memoire = contexte.getSharedPreferences("courriels-annonces", Context.MODE_PRIVATE)

        /** Renvoie le nombre de messages jamais annoncés, puis les mémorise. */
        fun nouveaux(ids: List<String>): Int {
            val connus = memoire.getStringSet(CLE, null)
            val inedits = if (connus == null) ids.size else ids.count { it !in connus }
            memoire.edit().putStringSet(CLE, ids.toSet()).apply()
            return inedits
        }

        fun oublier() = memoire.edit().clear().apply()

        private companion object {
            const val CLE = "ids"
        }
    }
