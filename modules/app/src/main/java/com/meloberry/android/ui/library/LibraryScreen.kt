package com.meloberry.android.ui.library

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.adaptive.currentWindowAdaptiveInfo
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.window.core.layout.WindowWidthSizeClass
import coil3.compose.AsyncImage
import com.meloberry.android.R
import com.meloberry.android.domain.model.LibraryFilter
import com.meloberry.android.domain.model.LibraryPackageCard
import com.meloberry.android.domain.model.PackageOrigin
import com.meloberry.android.ui.components.MbyButton
import com.meloberry.android.ui.components.MbyButtonVariant
import com.meloberry.android.ui.components.MbyIconActionButton
import com.meloberry.android.ui.components.MbyPill
import com.meloberry.android.ui.components.MbyPillTone
import com.meloberry.android.ui.components.MbyProgressBar
import com.meloberry.android.ui.components.MbySegmentedControl
import com.meloberry.android.ui.components.MbySurfaceCard
import com.meloberry.android.ui.components.MbyTextField
import com.meloberry.android.ui.components.MbyTopBar
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles
import com.meloberry.android.ui.theme.MeloberryShapeTokens
import java.io.File
import kotlin.math.roundToInt

@Composable
fun LibraryRoute(
    pendingPackageUriString: String?,
    onPendingPackageConsumed: () -> Unit,
    onOpenSession: (String) -> Unit,
    onOpenAppearance: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LibraryViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    LaunchedEffect(pendingPackageUriString) {
        if (!pendingPackageUriString.isNullOrBlank()) {
            viewModel.importPackageUriString(pendingPackageUriString)
            onPendingPackageConsumed()
        }
    }

    val openPackageLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.toString()?.let(viewModel::importPackageUriString)
    }

    LibraryScreen(
        uiState = uiState,
        onSearchQueryChange = viewModel::setSearchQuery,
        onFilterSelect = viewModel::setFilter,
        onRequestImport = { openPackageLauncher.launch(arrayOf("*/*")) },
        onOpenSession = onOpenSession,
        onDeletePackage = viewModel::deletePackage,
        onOpenAppearance = onOpenAppearance,
        onMessageShown = viewModel::onMessageShown,
        modifier = modifier
    )
}

@Composable
fun LibraryScreen(
    uiState: LibraryUiState,
    onSearchQueryChange: (String) -> Unit,
    onFilterSelect: (LibraryFilter) -> Unit,
    onRequestImport: () -> Unit,
    onOpenSession: (String) -> Unit,
    onDeletePackage: (String) -> Unit,
    onOpenAppearance: () -> Unit,
    onMessageShown: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val snackbarHostState = remember { SnackbarHostState() }
    var pendingDeleteId by remember { mutableStateOf<String?>(null) }

    val greeting = remember { HomeGreeting.currentGreeting() }
    val promptIdx = rememberSaveable { (System.currentTimeMillis() / 60_000L).toInt() }
    val subPrompt = remember(promptIdx) { HomeGreeting.promptForIndex(promptIdx) }

    val widthSizeClass = currentWindowAdaptiveInfo().windowSizeClass.windowWidthSizeClass
    val isExpanded = widthSizeClass == WindowWidthSizeClass.EXPANDED

    val currentMessage = uiState.userMessages.firstOrNull()
    LaunchedEffect(currentMessage?.id) {
        if (currentMessage != null) {
            snackbarHostState.showSnackbar(currentMessage.text)
            onMessageShown(currentMessage.id)
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = tokens.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            MbyTopBar(
                title = "Meloberry",
                subtitle = "Study Library",
                showBrandMark = true,
                actions = {
                    MbyButton(
                        onClick = onRequestImport,
                        variant = MbyButtonVariant.SoftAccent,
                        enabled = !uiState.isImporting,
                        compact = true
                    ) {
                        if (uiState.isImporting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = tokens.accent
                            )
                        } else {
                            Icon(
                                painter = painterResource(R.drawable.ic_mby_plus),
                                contentDescription = null,
                                modifier = Modifier.size(15.dp)
                            )
                        }
                        Text(
                            text = if (uiState.isImporting) "Importing" else "Import",
                            style = MaterialTheme.typography.labelLarge
                        )
                    }
                    MbyIconActionButton(
                        painter = painterResource(R.drawable.ic_mby_settings),
                        contentDescription = "Appearance & Theme",
                        onClick = onOpenAppearance
                    )
                }
            )
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentAlignment = Alignment.TopCenter
        ) {
            LazyVerticalGrid(
                columns = if (isExpanded) GridCells.Adaptive(minSize = 320.dp) else GridCells.Fixed(1),
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 1120.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 16.dp)
            ) {
                item(key = "library_hero", span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 2.dp, bottom = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = greeting,
                            style = textStyles.heroGreeting,
                            color = tokens.text
                        )
                        Text(
                            text = subPrompt,
                            style = MaterialTheme.typography.bodyMedium,
                            color = tokens.muted
                        )
                    }
                }

                item(key = "library_controls", span = { GridItemSpan(maxLineSpan) }) {
                    val searchField: @Composable (Modifier) -> Unit = { mod ->
                        MbyTextField(
                            value = uiState.searchQuery,
                            onValueChange = onSearchQueryChange,
                            modifier = mod,
                            placeholder = "Search sessions, subjects, topics...",
                            leadingIcon = {
                                Icon(
                                    imageVector = Icons.Default.Search,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                            },
                            trailingIcon = if (uiState.searchQuery.isNotEmpty()) {
                                {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear search",
                                        modifier = Modifier
                                            .size(18.dp)
                                            .clickable { onSearchQueryChange("") }
                                    )
                                }
                            } else {
                                null
                            }
                        )
                    }

                    if (isExpanded) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            searchField(Modifier.weight(1f))
                            MbySegmentedControl(
                                options = LibraryFilter.entries,
                                selected = uiState.activeFilter,
                                onSelect = onFilterSelect,
                                labelFor = { it.label }
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            searchField(Modifier.fillMaxWidth())
                            MbySegmentedControl(
                                options = LibraryFilter.entries,
                                selected = uiState.activeFilter,
                                onSelect = onFilterSelect,
                                labelFor = { it.label },
                                fillWidth = true
                            )
                        }
                    }
                }

                if (uiState.items.isEmpty()) {
                    item(key = "library_empty", span = { GridItemSpan(maxLineSpan) }) {
                        EmptyLibraryPlaceholder(
                            hasQuery = uiState.searchQuery.isNotBlank() || uiState.activeFilter != LibraryFilter.ALL,
                            onRequestImport = onRequestImport,
                            onClearFilters = {
                                onSearchQueryChange("")
                                onFilterSelect(LibraryFilter.ALL)
                            }
                        )
                    }
                } else {
                    items(uiState.items, key = { it.pkg.packageId }) { card ->
                        PackageCardItem(
                            card = card,
                            onClick = {
                                card.sessions.firstOrNull()?.let { onOpenSession(it.sessionKey) }
                            },
                            onDeleteClick = { pendingDeleteId = card.pkg.packageId }
                        )
                    }

                    item(key = "library_bottom_spacer", span = { GridItemSpan(maxLineSpan) }) {
                        Spacer(modifier = Modifier.height(16.dp))
                    }
                }
            }
        }
    }

    pendingDeleteId?.let { idToDelete ->
        AlertDialog(
            onDismissRequest = { pendingDeleteId = null },
            containerColor = tokens.surface,
            shape = MeloberryShapeTokens.Dialog,
            title = {
                Text(
                    "Remove Package?",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.text
                )
            },
            text = {
                Text(
                    "This deletes the offline package and local study progress from this device.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = tokens.muted
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    onDeletePackage(idToDelete)
                    pendingDeleteId = null
                }) {
                    Text("Remove", color = tokens.bad, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingDeleteId = null }) {
                    Text("Cancel", color = tokens.muted)
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PackageCardItem(
    card: LibraryPackageCard,
    onClick: () -> Unit,
    onDeleteClick: () -> Unit
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val pkg = card.pkg
    val (sourceLabel, sourceTone) = when (pkg.origin) {
        PackageOrigin.LAN_PINNED -> "Pinned" to MbyPillTone.Accent
        PackageOrigin.REVIEW_DECK -> "Review Deck" to MbyPillTone.Select
        PackageOrigin.CRAM_DECK -> "Cram Deck" to MbyPillTone.Warn
        PackageOrigin.LOCAL_IMPORT -> "Local" to MbyPillTone.Neutral
    }
    val primarySession = card.sessions.firstOrNull()
    val taxonomy = listOfNotNull(
        primarySession?.subject?.takeIf { it.isNotBlank() },
        primarySession?.topic?.takeIf { it.isNotBlank() }
    ).joinToString(" · ")
    val progressPct = (card.progressFraction.coerceIn(0f, 1f) * 100f).roundToInt()

    MbySurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            val verifiedCover = pkg.verifiedCoverImagePath
            if (verifiedCover != null) {
                AsyncImage(
                    model = File(verifiedCover),
                    contentDescription = pkg.title,
                    modifier = Modifier
                        .size(48.dp)
                        .clip(MeloberryShapeTokens.IconTile)
                        .background(tokens.accentSoft)
                        .border(1.dp, tokens.border, MeloberryShapeTokens.IconTile),
                    contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(MeloberryShapeTokens.IconTile)
                        .background(tokens.accentSoft),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_mby_viewer),
                        contentDescription = null,
                        tint = tokens.accent,
                        modifier = Modifier.size(22.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = pkg.title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.text,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (taxonomy.isNotBlank()) {
                    Text(
                        text = taxonomy,
                        style = MaterialTheme.typography.labelMedium,
                        color = tokens.accent,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                } else if (pkg.description.isNotBlank()) {
                    Text(
                        text = pkg.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.muted,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.size(40.dp)
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_mby_trash),
                    contentDescription = "Delete package",
                    tint = tokens.muted,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            MbyPill(text = sourceLabel, tone = sourceTone)
            MbyPill(
                text = "${pkg.articleCount} art · ${pkg.questionCount} q",
                tone = MbyPillTone.Neutral
            )
            if (pkg.kind == "course") {
                MbyPill(text = "${pkg.sessionCount} sessions", tone = MbyPillTone.Select)
            }
            if (pkg.isCompletedPendingSync) {
                MbyPill(
                    text = "Pending sync",
                    tone = MbyPillTone.Warn,
                    leadingIcon = {
                        Icon(
                            imageVector = Icons.Default.CloudUpload,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp)
                        )
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MbyProgressBar(
                progress = card.progressFraction,
                modifier = Modifier.weight(1f),
                height = 7.dp
            )
            Text(
                text = "$progressPct%",
                style = textStyles.tabularBadge,
                color = if (progressPct >= 100) tokens.ok else tokens.muted
            )
        }
    }
}

@Composable
private fun EmptyLibraryPlaceholder(
    hasQuery: Boolean,
    onRequestImport: () -> Unit,
    onClearFilters: () -> Unit
) {
    val tokens = LocalMeloberryColors.current
    MbySurfaceCard(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        primaryWash = !hasQuery,
        contentPadding = PaddingValues(24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(tokens.accentSoft)
                    .border(BorderStroke(1.dp, tokens.accentBorder), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    painter = painterResource(R.drawable.ic_mby_folder_open),
                    contentDescription = null,
                    tint = tokens.accent,
                    modifier = Modifier.size(26.dp)
                )
            }
            Text(
                text = if (hasQuery) "No matching sessions" else "Your study library is empty",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = tokens.text
            )
            Text(
                text = if (hasQuery) {
                    "Try clearing your search or switching to another filter."
                } else {
                    "Import a .mbypkg study archive directly, or pair with Meloberry Studio over Wi-Fi in the Sync tab."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.muted
            )
            Spacer(modifier = Modifier.height(4.dp))
            if (hasQuery) {
                MbyButton(onClick = onClearFilters, variant = MbyButtonVariant.Secondary) {
                    Text("Reset Filters", style = MaterialTheme.typography.labelLarge)
                }
            } else {
                MbyButton(onClick = onRequestImport, variant = MbyButtonVariant.Primary) {
                    Icon(
                        painter = painterResource(R.drawable.ic_mby_plus),
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Text("Import .mbypkg", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
