package com.meloberry.android.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.LibraryBooks
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.meloberry.android.domain.model.ThemeMode
import com.meloberry.android.ui.library.LibraryRoute
import com.meloberry.android.ui.navigation.LibraryDestination
import com.meloberry.android.ui.navigation.ReviewDestination
import com.meloberry.android.ui.navigation.StudyPlayerDestination
import com.meloberry.android.ui.navigation.SyncDestination
import com.meloberry.android.ui.player.StudyPlayerRoute
import com.meloberry.android.ui.review.ReviewRoute
import com.meloberry.android.ui.sync.SyncRoute

private enum class TopLevelTab(
    val label: String,
    val icon: ImageVector,
    val destination: Any
) {
    Library("Library", Icons.AutoMirrored.Filled.LibraryBooks, LibraryDestination),
    Review("Review", Icons.Default.Analytics, ReviewDestination),
    Sync("Sync", Icons.Default.Sync, SyncDestination)
}

@Composable
fun MeloberryApp(
    themeMode: ThemeMode,
    onSelectTheme: (ThemeMode) -> Unit,
    pendingPackageUriString: String?,
    onPendingPackageConsumed: () -> Unit,
    onLaunchSync: () -> Unit
) {
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isPlayerRoute = currentDestination?.hasRoute<StudyPlayerDestination>() == true

    LaunchedEffect(Unit) {
        onLaunchSync()
    }

    LaunchedEffect(pendingPackageUriString) {
        if (pendingPackageUriString != null && currentDestination?.hasRoute<LibraryDestination>() != true) {
            navController.navigate(LibraryDestination) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = false
                }
                launchSingleTop = true
            }
        }
    }

    val adaptiveInfo = currentWindowAdaptiveInfo()
    val layoutType = if (isPlayerRoute) {
        NavigationSuiteType.None
    } else {
        NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(adaptiveInfo)
    }

    NavigationSuiteScaffold(
        layoutType = layoutType,
        navigationSuiteItems = {
            TopLevelTab.entries.forEach { tab ->
                val selected = when (tab) {
                    TopLevelTab.Library -> currentDestination?.hasRoute<LibraryDestination>() == true
                    TopLevelTab.Review -> currentDestination?.hasRoute<ReviewDestination>() == true
                    TopLevelTab.Sync -> currentDestination?.hasRoute<SyncDestination>() == true
                }
                item(
                    selected = selected,
                    onClick = {
                        navController.navigate(tab.destination) {
                            popUpTo(navController.graph.findStartDestination().id) {
                                saveState = true
                            }
                            launchSingleTop = true
                            restoreState = true
                        }
                    },
                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                    label = { Text(tab.label) }
                )
            }
        }
    ) {
        NavHost(
            navController = navController,
            startDestination = LibraryDestination
        ) {
            composable<LibraryDestination> {
                LibraryRoute(
                    pendingPackageUriString = pendingPackageUriString,
                    onPendingPackageConsumed = onPendingPackageConsumed,
                    onOpenSession = { sessionKey ->
                        navController.navigate(StudyPlayerDestination(sessionKey))
                    }
                )
            }
            composable<ReviewDestination> {
                ReviewRoute(
                    onLaunchSession = { sessionKey ->
                        navController.navigate(StudyPlayerDestination(sessionKey))
                    }
                )
            }
            composable<SyncDestination> {
                SyncRoute(
                    themeMode = themeMode,
                    onSelectTheme = onSelectTheme
                )
            }
            composable<StudyPlayerDestination> {
                StudyPlayerRoute(
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }
}
