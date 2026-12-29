package com.meloberry.android

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.meloberry.android.data.prefs.ThemePreferences
import com.meloberry.android.ui.MeloberryApp
import com.meloberry.android.ui.theme.MeloberryTheme
import com.meloberry.android.ui.theme.MeloberryThemeMode
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    @Inject
    lateinit var themePreferences: ThemePreferences

    private val pendingPackageUri = MutableStateFlow<Uri?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        capturePackageIntent(intent)

        setContent {
            val themeMode by themePreferences.themeMode.collectAsStateWithLifecycle(
                initialValue = MeloberryThemeMode.Berry
            )
            val incomingUri by pendingPackageUri.collectAsStateWithLifecycle()

            MeloberryTheme(mode = themeMode) {
                MeloberryApp(
                    themeMode = themeMode,
                    onSelectTheme = { mode ->
                        lifecycleScope.launch {
                            themePreferences.setThemeMode(mode)
                        }
                    },
                    incomingPackageUri = incomingUri,
                    onIncomingPackageHandled = {
                        pendingPackageUri.value = null
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        capturePackageIntent(intent)
    }

    private fun capturePackageIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { uri ->
                pendingPackageUri.value = uri
            }
        }
    }
}
