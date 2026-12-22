package app.brasdroit

import android.app.Application
import app.brasdroit.rappels.SynchroAgenda
import dagger.hilt.android.HiltAndroidApp

@HiltAndroidApp
class BrasDroitApp : Application() {
    override fun onCreate() {
        super.onCreate()
        // Agendas synchronisés toutes les 15 minutes, dès l'installation.
        SynchroAgenda.programmer(this)
    }
}
