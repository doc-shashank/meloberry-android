package com.meloberry.android.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffold
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteScaffoldDefaults
import androidx.compose.material3.adaptive.navigationsuite.NavigationSuiteType
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.meloberry.android.R
import com.meloberry.android.domain.model.ReaderScale
import com.meloberry.android.domain.model.ThemeMode
import com.meloberry.android.ui.capture.DesktopCaptureRoute
import com.meloberry.android.ui.components.MbyAppearanceSheet
import com.meloberry.android.ui.library.LibraryRoute
import com.meloberry.android.ui.navigation.DesktopCaptureDestination
import com.meloberry.android.ui.navigation.LibraryDestination
import com.meloberry.android.ui.navigation.ReviewDestination
import com.meloberry.android.ui.navigation.StudyPlayerDestination
import com.meloberry.android.ui.navigation.SyncDestination
import com.meloberry.android.ui.player.StudyPlayerRoute
import com.meloberry.android.ui.review.ReviewRoute
import com.meloberry.android.ui.sync.SyncRoute
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles

private enum class TopLevelTab(
    val label: String,
    @DrawableRes val iconRes: Int,
    val destination: Any
) {
    Library("Library", R.drawable.ic_mby_folder_open, LibraryDestination),
    Review("Review", R.drawable.ic_mby_analytics, ReviewDestination),
    Sync("Sync", R.drawable.ic_mby_refresh, SyncDestination)
}

@Composable
fun MeloberryApp(
    mainState: MainUiState,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectReaderScale: (ReaderScale) -> Unit,
    onPendingPackageConsumed: () -> Unit,
    onLaunchSync: () -> Unit
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val isFullScreenRoute = currentDestination?.hasRoute<StudyPlayerDestination>() == true ||
        currentDestination?.hasRoute<DesktopCaptureDestination>() == true
    var showAppearanceSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        onLaunchSync()
    }

    LaunchedEffect(mainState.pendingPackageUriString) {
        if (mainState.pendingPackageUriString != null && currentDestination?.hasRoute<LibraryDestination>() != true) {
            navController.navigate(LibraryDestination) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = false
                }
                launchSingleTop = true
            }
        }
    }

    val adaptiveInfo = currentWindowAdaptiveInfo()
    val layoutType = if (isFullScreenRoute) {
        NavigationSuiteType.None
    } else {
        NavigationSuiteScaffoldDefaults.calculateFromAdaptiveInfo(adaptiveInfo)
    }

    val navItemColors = NavigationSuiteDefaults.itemColors(
        navigationBarItemColors = NavigationBarItemDefaults.colors(
            selectedIconColor = tokens.accent,
            selectedTextColor = tokens.accent,
            indicatorColor = tokens.accentSoft,
            unselectedIconColor = tokens.muted,
            unselectedTextColor = tokens.muted
        ),
        navigationRailItemColors = NavigationRailItemDefaults.colors(
            selectedIconColor = tokens.accent,
            selectedTextColor = tokens.accent,
            indicatorColor = tokens.accentSoft,
            unselectedIconColor = tokens.muted,
            unselectedTextColor = tokens.muted
        ),
        navigationDrawerItemColors = NavigationDrawerItemDefaults.colors(
            selectedIconColor = tokens.accent,
            selectedTextColor = tokens.accent,
            selectedContainerColor = tokens.accentSoft,
            unselectedIconColor = tokens.muted,
            unselectedTextColor = tokens.muted,
            unselectedContainerColor = Color.Transparent
        )
    )

    NavigationSuiteScaffold(
        layoutType = layoutType,
        containerColor = tokens.background,
        contentColor = tokens.text,
        navigationSuiteColors = NavigationSuiteDefaults.colors(
            navigationBarContainerColor = tokens.surface,
            navigationBarContentColor = tokens.text,
            navigationRailContainerColor = tokens.surface,
            navigationRailContentColor = tokens.text,
            navigationDrawerContainerColor = tokens.surface,
            navigationDrawerContentColor = tokens.text
        ),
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
                    colors = navItemColors,
                    icon = {
                        when (tab) {
                            TopLevelTab.Review if mainState.dueTodayCount > 0 -> {
                                BadgedBox(
                                    badge = {
                                        Badge(
                                            containerColor = tokens.accent,
                                            contentColor = Color.White
                                        ) {
                                            Text(
                                                text = if (mainState.dueTodayCount > 99) "99+" else "${mainState.dueTodayCount}",
                                                style = textStyles.tabularBadge,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                ) {
                                    Icon(
                                        painter = painterResource(tab.iconRes),
                                        contentDescription = tab.label,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                            TopLevelTab.Sync if mainState.isPaired || mainState.pendingTelemetryCount > 0 -> {
                                val dotColor = when {
                                    mainState.isDeviceRevoked -> tokens.bad
                                    mainState.pendingTelemetryCount > 0 -> tokens.warn
                                    else -> tokens.ok
                                }
                                BadgedBox(
                                    badge = {
                                        Box(
                                            modifier = Modifier
                                                .size(8.dp)
                                                .clip(CircleShape)
                                                .background(dotColor)
                                        )
                                    }
                                ) {
                                    Icon(
                                        painter = painterResource(tab.iconRes),
                                        contentDescription = tab.label,
                                        modifier = Modifier.size(21.dp)
                                    )
                                }
                            }
                            else -> {
                                Icon(
                                    painter = painterResource(tab.iconRes),
                                    contentDescription = tab.label,
                                    modifier = Modifier.size(21.dp)
                                )
                            }
                        }
                    },
                    label = {
                        Text(
                            text = tab.label,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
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
                    pendingPackageUriString = mainState.pendingPackageUriString,
                    onPendingPackageConsumed = onPendingPackageConsumed,
                    onOpenSession = { sessionKey ->
                        navController.navigate(StudyPlayerDestination(sessionKey))
                    },
                    onOpenAppearance = { showAppearanceSheet = true }
                )
            }
            composable<ReviewDestination> {
                ReviewRoute(
                    onLaunchSession = { sessionKey ->
                        navController.navigate(StudyPlayerDestination(sessionKey))
                    },
                    onOpenAppearance = { showAppearanceSheet = true }
                )
            }
            composable<SyncDestination> {
                SyncRoute(
                    themeMode = mainState.themeMode,
                    readerScale = mainState.readerScale,
                    onSelectTheme = onSelectTheme,
                    onSelectReaderScale = onSelectReaderScale,
                    onCaptureQrScanned = { qr ->
                        navController.navigate(
                            DesktopCaptureDestination(
                                host = qr.host,
                                tlsPort = qr.tlsPort,
                                ticketId = qr.ticketId,
                                certFingerprintSha256 = qr.certFingerprintSha256
                            )
                        )
                    }
                )
            }
            composable<DesktopCaptureDestination> {
                DesktopCaptureRoute(
                    onBack = { navController.popBackStack() }
                )
            }
            composable<StudyPlayerDestination> {
                StudyPlayerRoute(
                    themeMode = mainState.themeMode,
                    readerScale = mainState.readerScale,
                    onSelectTheme = onSelectTheme,
                    onSelectReaderScale = onSelectReaderScale,
                    onBack = { navController.popBackStack() }
                )
            }
        }
    }

    if (showAppearanceSheet) {
        MbyAppearanceSheet(
            themeMode = mainState.themeMode,
            readerScale = mainState.readerScale,
            onSelectTheme = onSelectTheme,
            onSelectReaderScale = onSelectReaderScale,
            onDismiss = { showAppearanceSheet = false }
        )
    }
}
