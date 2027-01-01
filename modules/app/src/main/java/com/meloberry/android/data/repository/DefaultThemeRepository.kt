package com.meloberry.android.data.repository

import com.meloberry.android.data.source.local.ThemePreferencesDataSource
import com.meloberry.android.domain.model.ReaderScale
import com.meloberry.android.domain.model.ThemeMode
import com.meloberry.android.domain.repository.ThemeRepository
import kotlinx.coroutines.flow.Flow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DefaultThemeRepository @Inject constructor(
    private val preferencesDataSource: ThemePreferencesDataSource
) : ThemeRepository {
    override val themeMode: Flow<ThemeMode> = preferencesDataSource.themeMode
    override val readerScale: Flow<ReaderScale> = preferencesDataSource.readerScale

    override suspend fun setThemeMode(mode: ThemeMode) {
        preferencesDataSource.setThemeMode(mode)
    }

    override suspend fun setReaderScale(scale: ReaderScale) {
        preferencesDataSource.setReaderScale(scale)
    }
}
