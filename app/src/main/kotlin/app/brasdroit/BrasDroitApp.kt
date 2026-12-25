package app.brasdroit

import android.app.Application
import app.brasdroit.partage.PartageService
import app.brasdroit.rappels.SynchroAgenda
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject

@HiltAndroidApp
class BrasDroitApp : Application() {
    @Inject lateinit var partage: PartageService

    override fun onCreate() {
        super.onCreate()
        // Agendas synchronisés toutes les 15 minutes, dès l'installation.
        SynchroAgenda.programmer(this)
        partage.demarrer()
    }
}
