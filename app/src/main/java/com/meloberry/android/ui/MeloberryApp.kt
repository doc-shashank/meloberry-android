package com.meloberry.android.ui

import android.net.Uri
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.hilt.navigation.compose.hiltViewModel
import com.meloberry.android.data.db.SessionEntity
import com.meloberry.android.ui.library.LibraryScreen
import com.meloberry.android.ui.library.LibraryViewModel
import com.meloberry.android.ui.player.StudyPlayerScreen
import com.meloberry.android.ui.review.ReviewDashboardScreen
import com.meloberry.android.ui.review.ReviewViewModel
import com.meloberry.android.ui.sync.SyncScreen
import com.meloberry.android.ui.sync.SyncViewModel
import com.meloberry.android.ui.theme.MeloberryThemeMode

enum class TopDestination(val label: String, val icon: ImageVector) {
    Library("Library", Icons.AutoMirrored.Filled.LibraryBooks),
    Review("Review", Icons.Default.Analytics),
    Sync("Sync", Icons.Default.Sync)
}

@Composable
fun MeloberryApp(
    themeMode: MeloberryThemeMode,
    onSelectTheme: (MeloberryThemeMode) -> Unit,
    incomingPackageUri: Uri?,
    onIncomingPackageHandled: () -> Unit
) {
    var activeDestination by remember { mutableStateOf(TopDestination.Library) }
    var selectedSession by remember { mutableStateOf<SessionEntity?>(null) }

    val libraryViewModel: LibraryViewModel = hiltViewModel()
    val reviewViewModel: ReviewViewModel = hiltViewModel()
    val syncViewModel: SyncViewModel = hiltViewModel()

    // Automatically flush telemetry, sync exam targets, refresh dashboard & pinned sessions on app open.
    LaunchedEffect(Unit) {
        syncViewModel.syncIfPairedOnLaunch()
    }

    LaunchedEffect(incomingPackageUri) {
        if (incomingPackageUri != null) {
            activeDestination = TopDestination.Library
            selectedSession = null
            libraryViewModel.importPackageUri(incomingPackageUri)
            onIncomingPackageHandled()
        }
    }

    if (selectedSession != null) {
        val session = selectedSession!!
        StudyPlayerScreen(
            session = session,
            onBack = { selectedSession = null }
        )
        return
    }

    NavigationSuiteScaffold(
        navigationSuiteItems = {
            TopDestination.entries.forEach { dest ->
                item(
                    selected = activeDestination == dest,
                    onClick = { activeDestination = dest },
                    icon = { Icon(dest.icon, contentDescription = dest.label) },
                    label = { Text(dest.label) }
                )
            }
        }
    ) {
        when (activeDestination) {
            TopDestination.Library -> LibraryScreen(
                viewModel = libraryViewModel,
                onOpenSession = { selectedSession = it }
            )
            TopDestination.Review -> ReviewDashboardScreen(
                viewModel = reviewViewModel,
                onLaunchSession = { selectedSession = it }
            )
            TopDestination.Sync -> SyncScreen(
                viewModel = syncViewModel,
                themeMode = themeMode,
                onSelectTheme = onSelectTheme
            )
        }
    }
}
