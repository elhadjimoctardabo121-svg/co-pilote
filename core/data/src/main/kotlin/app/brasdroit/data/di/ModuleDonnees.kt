package app.brasdroit.data.di

import android.content.Context
import app.brasdroit.data.db.BaseDeDonnees
import app.brasdroit.data.db.CategorieDao
import app.brasdroit.data.db.EvenementLocalDao
import app.brasdroit.data.db.LienDao
import app.brasdroit.data.db.NoteDao
import app.brasdroit.data.db.PartageDao
import app.brasdroit.data.db.RappelEvenementDao
import app.brasdroit.data.db.TacheDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object ModuleDonnees {
    @Provides
    @Singleton
    fun base(
        @ApplicationContext contexte: Context,
    ): BaseDeDonnees = BaseDeDonnees.creer(contexte)

    @Provides
    fun categorieDao(base: BaseDeDonnees): CategorieDao = base.categorieDao()

    @Provides
    fun tacheDao(base: BaseDeDonnees): TacheDao = base.tacheDao()

    @Provides
    fun noteDao(base: BaseDeDonnees): NoteDao = base.noteDao()

    @Provides
    fun rappelEvenementDao(base: BaseDeDonnees): RappelEvenementDao = base.rappelEvenementDao()

    @Provides
    fun lienDao(base: BaseDeDonnees): LienDao = base.lienDao()

    @Provides
    fun partageDao(base: BaseDeDonnees): PartageDao = base.partageDao()

    @Provides
    fun evenementLocalDao(base: BaseDeDonnees): EvenementLocalDao = base.evenementLocalDao()
}
