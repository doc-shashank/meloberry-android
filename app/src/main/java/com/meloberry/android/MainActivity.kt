package com.meloberry.android

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meloberry.android.ui.MainViewModel
import com.meloberry.android.ui.MeloberryApp
import com.meloberry.android.ui.theme.MeloberryTheme
import dagger.hilt.android.AndroidEntryPoint

@AndroidEntryPoint
class MainActivity : ComponentActivity() {

    private val mainViewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        capturePackageIntent(intent)

        setContent {
            val mainState by mainViewModel.uiState.collectAsStateWithLifecycle()

            MeloberryTheme(mode = mainState.themeMode) {
                MeloberryApp(
                    themeMode = mainState.themeMode,
                    onSelectTheme = mainViewModel::selectTheme,
                    pendingPackageUriString = mainState.pendingPackageUriString,
                    onPendingPackageConsumed = mainViewModel::onIncomingPackageConsumed,
                    onLaunchSync = mainViewModel::syncIfPairedOnLaunch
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
            intent.data?.toString()?.let(mainViewModel::onIncomingPackageUri)
        }
    }
}
