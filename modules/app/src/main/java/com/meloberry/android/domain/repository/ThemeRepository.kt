package com.meloberry.android.domain.repository

import com.meloberry.android.domain.model.ReaderScale
import com.meloberry.android.domain.model.ThemeMode
import kotlinx.coroutines.flow.Flow

interface ThemeRepository {
    val themeMode: Flow<ThemeMode>
    val readerScale: Flow<ReaderScale>

    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setReaderScale(scale: ReaderScale)
}
