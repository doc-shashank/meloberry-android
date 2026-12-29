package com.meloberry.android.data.prefs

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.meloberry.android.ui.theme.MeloberryThemeMode
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.meloberryPrefsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "meloberry_preferences"
)

@Singleton
class ThemePreferences @Inject constructor(
    @ApplicationContext private val context: Context
) {
    private val themeKey = stringPreferencesKey("theme_mode")

    val themeMode: Flow<MeloberryThemeMode> = context.meloberryPrefsDataStore.data.map { prefs ->
        val raw = prefs[themeKey]
        MeloberryThemeMode.entries.firstOrNull { it.name == raw } ?: MeloberryThemeMode.Berry
    }

    suspend fun setThemeMode(mode: MeloberryThemeMode) {
        context.meloberryPrefsDataStore.edit { prefs ->
            prefs[themeKey] = mode.name
        }
    }
}
