package app.brasdroit.partage

import app.brasdroit.BuildConfig
import app.brasdroit.data.partage.CarnetTaches
import app.brasdroit.data.partage.RegistreRoom
import app.brasdroit.domain.partage.Atelier
import app.brasdroit.domain.partage.Echanges
import app.brasdroit.domain.partage.Facteur
import app.brasdroit.domain.partage.Liaisons
import app.brasdroit.domain.partage.Tournee
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ModulePartage {
    /** Un seul atelier : c'est lui qui empêche deux changements de se croiser. */
    @Provides
    @Singleton
    fun atelier(registre: RegistreRoom): Atelier = Atelier(registre)

    @Provides
    @Singleton
    fun facteurSupabase(): FacteurSupabase = FacteurSupabase(BuildConfig.PARTAGE_URL, BuildConfig.PARTAGE_CLE)

    @Provides
    fun facteur(supabase: FacteurSupabase): Facteur = supabase

    @Provides
    fun liaisons(atelier: Atelier): Liaisons = Liaisons(atelier)

    @Provides
    fun echanges(
        atelier: Atelier,
        carnet: CarnetTaches,
    ): Echanges = Echanges(atelier, carnet)

    @Provides
    @Singleton
    fun tournee(
        atelier: Atelier,
        liaisons: Liaisons,
        echanges: Echanges,
        facteur: Facteur,
    ): Tournee = Tournee(atelier, liaisons, echanges, facteur)
}
