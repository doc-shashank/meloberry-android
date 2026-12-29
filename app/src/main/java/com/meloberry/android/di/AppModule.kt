package com.meloberry.android.di

import android.content.Context
import androidx.room.Room
import com.meloberry.android.data.db.LibraryDao
import com.meloberry.android.data.db.MeloberryDatabase
import com.meloberry.android.data.db.StudyProgressDao
import com.meloberry.android.data.db.SyncDao
import com.meloberry.android.data.db.TelemetryDao
import com.meloberry.android.data.pkg.MbypkgImporter
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDatabase(@ApplicationContext context: Context): MeloberryDatabase =
        Room.databaseBuilder(
            context,
            MeloberryDatabase::class.java,
            "meloberry_android.db"
        ).fallbackToDestructiveMigration().build()

    @Provides
    fun provideLibraryDao(db: MeloberryDatabase): LibraryDao = db.libraryDao()

    @Provides
    fun provideStudyProgressDao(db: MeloberryDatabase): StudyProgressDao = db.studyProgressDao()

    @Provides
    fun provideTelemetryDao(db: MeloberryDatabase): TelemetryDao = db.telemetryDao()

    @Provides
    fun provideSyncDao(db: MeloberryDatabase): SyncDao = db.syncDao()

    @Provides
    @Singleton
    fun provideMbypkgImporter(): MbypkgImporter = MbypkgImporter()
}
