package com.meloberry.android.data.source.local

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.meloberry.android.di.IoDispatcher
import com.meloberry.android.domain.model.ReaderScale
import com.meloberry.android.domain.model.ThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

private val Context.meloberryPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "meloberry_preferences"
)

interface ThemePreferencesDataSource {
    val themeMode: Flow<ThemeMode>
    val readerScale: Flow<ReaderScale>

    suspend fun setThemeMode(mode: ThemeMode)
    suspend fun setReaderScale(scale: ReaderScale)
}

@Singleton
class DataStoreThemePreferencesDataSource @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val ioDispatcher: CoroutineDispatcher
) : ThemePreferencesDataSource {
    private val themeKey = stringPreferencesKey("theme_mode")
    private val readerScaleKey = stringPreferencesKey("reader_scale")

    override val themeMode: Flow<ThemeMode> = context.meloberryPrefsDataStore.data
        .map { prefs ->
            val raw = prefs[themeKey]
            ThemeMode.entries.firstOrNull { it.name == raw } ?: ThemeMode.Berry
        }
        .flowOn(ioDispatcher)

    override val readerScale: Flow<ReaderScale> = context.meloberryPrefsDataStore.data
        .map { prefs ->
            val raw = prefs[readerScaleKey]
            ReaderScale.entries.firstOrNull { it.name == raw } ?: ReaderScale.Standard
        }
        .flowOn(ioDispatcher)

    override suspend fun setThemeMode(mode: ThemeMode) {
        withContext(ioDispatcher) {
            context.meloberryPrefsDataStore.edit { prefs ->
                prefs[themeKey] = mode.name
            }
        }
    }

    override suspend fun setReaderScale(scale: ReaderScale) {
        withContext(ioDispatcher) {
            context.meloberryPrefsDataStore.edit { prefs ->
                prefs[readerScaleKey] = scale.name
            }
        }
    }
}
