package app.brasdroit.data.agenda

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.provider.CalendarContract.Calendars
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject
import javax.inject.Singleton

/** Un agenda du téléphone, rattaché à son compte (Google ou autre). */
data class AgendaDuCompte(
    val id: Long,
    val nom: String,
    val compte: String,
    val couleur: Int,
    val google: Boolean,
    val inscriptible: Boolean,
)

/**
 * « Mes comptes » : tous les comptes Google ajoutés au téléphone, synchronisés par Android lui-même (incrémental,
 * seulement en ligne, Google reste la référence). CO-PILOTE ne demande aucune autorisation Google de plus : il lit et
 * écrit l'agenda du téléphone. Ici, on choisit seulement quels agendas afficher.
 */
@Singleton
class ComptesAgenda
    @Inject
    constructor(
        @ApplicationContext private val contexte: Context,
    ) {
        private val memoire = contexte.getSharedPreferences("agenda-affichage", Context.MODE_PRIVATE)
        private val _masques = MutableStateFlow(lireMasques())

        /** Agendas que l'utilisateur a choisi de ne pas afficher (ni compter dans le plan et les rappels). */
        val masques: StateFlow<Set<Long>> = _masques

        /** Appel bloquant : tous les agendas visibles du téléphone, groupés ensuite par compte à l'écran. */
        fun tous(): List<AgendaDuCompte> {
            if (contexte.checkSelfPermission(Manifest.permission.READ_CALENDAR) != PackageManager.PERMISSION_GRANTED) {
                return emptyList()
            }
            val resultat = mutableListOf<AgendaDuCompte>()
            contexte.contentResolver
                .query(
                    Calendars.CONTENT_URI,
                    COLONNES,
                    "${Calendars.VISIBLE} = 1",
                    null,
                    "${Calendars.ACCOUNT_NAME}, ${Calendars._ID}",
                )?.use { c ->
                    while (c.moveToNext()) {
                        val compte = c.getString(INDEX_COMPTE).orEmpty()
                        resultat +=
                            AgendaDuCompte(
                                id = c.getLong(INDEX_ID),
                                nom = c.getString(INDEX_NOM)?.takeIf { it.isNotBlank() } ?: compte,
                                compte = compte,
                                couleur = c.getInt(INDEX_COULEUR),
                                google = c.getString(INDEX_TYPE) == "com.google",
                                inscriptible = c.getInt(INDEX_NIVEAU) >= Calendars.CAL_ACCESS_CONTRIBUTOR,
                            )
                    }
                }
            return resultat
        }

        fun afficher(
            id: Long,
            oui: Boolean,
        ) {
            val nouveaux = if (oui) _masques.value - id else _masques.value + id
            memoire.edit().putStringSet(CLE, nouveaux.map(Long::toString).toSet()).apply()
            _masques.value = nouveaux
        }

        private fun lireMasques(): Set<Long> =
            memoire
                .getStringSet(CLE, emptySet())
                .orEmpty()
                .mapNotNull { it.toLongOrNull() }
                .toSet()

        private companion object {
            const val CLE = "masques"
            val COLONNES =
                arrayOf(
                    Calendars._ID,
                    Calendars.CALENDAR_DISPLAY_NAME,
                    Calendars.ACCOUNT_NAME,
                    Calendars.CALENDAR_COLOR,
                    Calendars.ACCOUNT_TYPE,
                    Calendars.CALENDAR_ACCESS_LEVEL,
                )
            const val INDEX_ID = 0
            const val INDEX_NOM = 1
            const val INDEX_COMPTE = 2
            const val INDEX_COULEUR = 3
            const val INDEX_TYPE = 4
            const val INDEX_NIVEAU = 5
        }
    }
