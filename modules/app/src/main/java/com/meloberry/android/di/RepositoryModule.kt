package com.meloberry.android.di

import com.meloberry.android.data.repository.DefaultDesktopCaptureRepository
import com.meloberry.android.data.repository.DefaultLanSyncRepository
import com.meloberry.android.data.repository.DefaultPackageRepository
import com.meloberry.android.data.repository.DefaultStudySessionRepository
import com.meloberry.android.data.repository.DefaultThemeRepository
import com.meloberry.android.data.source.local.AndroidAnswerMediaDataSource
import com.meloberry.android.data.source.local.AndroidPackageFileDataSource
import com.meloberry.android.data.source.local.AnswerMediaDataSource
import com.meloberry.android.data.source.local.DataStoreThemePreferencesDataSource
import com.meloberry.android.data.source.local.LanSyncLocalDataSource
import com.meloberry.android.data.source.local.PackageFileDataSource
import com.meloberry.android.data.source.local.RoomLanSyncLocalDataSource
import com.meloberry.android.data.source.local.ThemePreferencesDataSource
import com.meloberry.android.data.source.pkg.MbypkgImporter
import com.meloberry.android.data.source.remote.AndroidMdnsDesktopDiscovery
import com.meloberry.android.data.source.remote.DesktopCaptureRemoteDataSource
import com.meloberry.android.data.source.remote.LanSyncRemoteDataSource
import com.meloberry.android.data.source.remote.MdnsDesktopDiscovery
import com.meloberry.android.data.source.remote.OkHttpDesktopCaptureRemoteDataSource
import com.meloberry.android.data.source.remote.OkHttpLanSyncRemoteDataSource
import com.meloberry.android.domain.repository.DesktopCaptureRepository
import com.meloberry.android.domain.repository.LanSyncRepository
import com.meloberry.android.domain.repository.PackageRepository
import com.meloberry.android.domain.repository.StudySessionRepository
import com.meloberry.android.domain.repository.ThemeRepository
import dagger.Binds
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindThemePreferencesDataSource(
        impl: DataStoreThemePreferencesDataSource
    ): ThemePreferencesDataSource

    @Binds
    @Singleton
    abstract fun bindPackageFileDataSource(
        impl: AndroidPackageFileDataSource
    ): PackageFileDataSource

    @Binds
    @Singleton
    abstract fun bindAnswerMediaDataSource(
        impl: AndroidAnswerMediaDataSource
    ): AnswerMediaDataSource

    @Binds
    @Singleton
    abstract fun bindLanSyncLocalDataSource(
        impl: RoomLanSyncLocalDataSource
    ): LanSyncLocalDataSource

    @Binds
    @Singleton
    abstract fun bindLanSyncRemoteDataSource(
        impl: OkHttpLanSyncRemoteDataSource
    ): LanSyncRemoteDataSource

    @Binds
    @Singleton
    abstract fun bindDesktopCaptureRemoteDataSource(
        impl: OkHttpDesktopCaptureRemoteDataSource
    ): DesktopCaptureRemoteDataSource

    @Binds
    @Singleton
    abstract fun bindMdnsDesktopDiscovery(
        impl: AndroidMdnsDesktopDiscovery
    ): MdnsDesktopDiscovery

    @Binds
    @Singleton
    abstract fun bindThemeRepository(impl: DefaultThemeRepository): ThemeRepository

    @Binds
    @Singleton
    abstract fun bindPackageRepository(impl: DefaultPackageRepository): PackageRepository

    @Binds
    @Singleton
    abstract fun bindStudySessionRepository(impl: DefaultStudySessionRepository): StudySessionRepository

    @Binds
    @Singleton
    abstract fun bindLanSyncRepository(impl: DefaultLanSyncRepository): LanSyncRepository

    @Binds
    @Singleton
    abstract fun bindDesktopCaptureRepository(impl: DefaultDesktopCaptureRepository): DesktopCaptureRepository

    companion object {
        @Provides
        @Singleton
        fun provideMbypkgImporter(): MbypkgImporter = MbypkgImporter()
    }
}
