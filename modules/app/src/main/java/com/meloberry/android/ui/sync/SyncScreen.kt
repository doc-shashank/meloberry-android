package com.meloberry.android.ui.sync

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meloberry.android.R
import com.meloberry.android.domain.model.CaptureQrData
import com.meloberry.android.domain.model.DiscoveredDesktop
import com.meloberry.android.domain.model.PairingQrData
import com.meloberry.android.domain.model.ReaderScale
import com.meloberry.android.domain.model.RemoteCatalogSession
import com.meloberry.android.domain.model.ThemeMode
import com.meloberry.android.ui.components.MbyButton
import com.meloberry.android.ui.components.MbyButtonVariant
import com.meloberry.android.ui.components.MbyPill
import com.meloberry.android.ui.components.MbyPillTone
import com.meloberry.android.ui.components.MbySegmentedControl
import com.meloberry.android.ui.components.MbySurfaceCard
import com.meloberry.android.ui.components.MbyTextField
import com.meloberry.android.ui.components.MbyThemeSwatchStrip
import com.meloberry.android.ui.components.MbyTopBar
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles
import com.meloberry.android.ui.theme.MeloberryMotion
import com.meloberry.android.ui.theme.MeloberryShapeTokens

@Composable
fun SyncRoute(
    themeMode: ThemeMode,
    readerScale: ReaderScale,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectReaderScale: (ReaderScale) -> Unit,
    onCaptureQrScanned: (CaptureQrData) -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: SyncViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    DisposableEffect(Unit) {
        viewModel.startDiscovery()
        onDispose { viewModel.stopDiscovery() }
    }

    SyncScreen(
        uiState = uiState,
        themeMode = themeMode,
        readerScale = readerScale,
        onSelectTheme = onSelectTheme,
        onSelectReaderScale = onSelectReaderScale,
        onPairWithLink = { link -> viewModel.pairWithLink(link) },
        onPairWithQr = { qr -> viewModel.pairWithQr(qr) },
        onCaptureQrScanned = onCaptureQrScanned,
        onSyncNow = viewModel::syncNow,
        onUnpair = viewModel::unpair,
        onTogglePin = viewModel::togglePin,
        onMessageShown = viewModel::onMessageShown,
        modifier = modifier
    )
}

@Composable
fun SyncScreen(
    uiState: SyncUiState,
    themeMode: ThemeMode,
    readerScale: ReaderScale,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectReaderScale: (ReaderScale) -> Unit,
    onPairWithLink: (String) -> Unit,
    onPairWithQr: (PairingQrData) -> Unit,
    onCaptureQrScanned: (CaptureQrData) -> Unit = {},
    onSyncNow: () -> Unit,
    onUnpair: () -> Unit,
    onTogglePin: (RemoteCatalogSession, Boolean) -> Unit,
    onMessageShown: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val snackbarHostState = remember { SnackbarHostState() }
    var showScanner by remember { mutableStateOf(false) }
    var showRePairPanel by remember { mutableStateOf(false) }

    var pairingLink by remember { mutableStateOf("") }
    var manualHost by remember { mutableStateOf("") }
    var manualPort by remember { mutableStateOf("47821") }
    var manualPin by remember { mutableStateOf("") }
    var manualFp by remember { mutableStateOf("") }
    var manualName by remember { mutableStateOf("") }

    LaunchedEffect(uiState.isDeviceRevoked) {
        if (!uiState.isDeviceRevoked) {
            showRePairPanel = false
        }
    }

    val currentMessage = uiState.userMessages.firstOrNull()
    LaunchedEffect(currentMessage?.id) {
        if (currentMessage != null) {
            snackbarHostState.showSnackbar(currentMessage.text)
            onMessageShown(currentMessage.id)
        }
    }

    val (statusLabel, statusTone) = when {
        uiState.pairedDesktop == null -> "Unpaired" to MbyPillTone.Neutral
        uiState.isDeviceRevoked -> "Revoked" to MbyPillTone.Bad
        else -> "Connected" to MbyPillTone.Ok
    }

    Scaffold(
        modifier = modifier,
        containerColor = tokens.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            MbyTopBar(
                title = "Sync & Settings",
                subtitle = "LAN Companion & Appearance",
                actions = {
                    MbyPill(text = statusLabel, tone = statusTone)
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentAlignment = Alignment.TopCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 880.dp)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 16.dp, vertical = 16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                // Pending telemetry queue banner
                if (uiState.pendingTelemetryCount > 0) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        color = tokens.warnSoft,
                        border = BorderStroke(1.dp, tokens.warnBorder)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, tint = tokens.warn, modifier = Modifier.size(20.dp))
                            Text(
                                text = "${uiState.pendingTelemetryCount} completed session report(s) queued to sync with Studio.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = tokens.text
                            )
                        }
                    }
                }

                val paired = uiState.pairedDesktop
                if (paired != null) {
                    if (uiState.isDeviceRevoked) {
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(14.dp),
                            color = tokens.badSoft,
                            border = BorderStroke(1.dp, tokens.badBorder)
                        ) {
                            Column(
                                modifier = Modifier.padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = tokens.bad, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = "Device revoked in Meloberry Studio",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.text
                                    )
                                }
                                Text(
                                    text = "Your offline library and pending reports are safe. Re-pair with Meloberry Studio to resume syncing.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = tokens.muted
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    MbyButton(
                                        onClick = { showRePairPanel = true },
                                        variant = MbyButtonVariant.Primary,
                                        enabled = !uiState.isBusy,
                                        compact = true
                                    ) {
                                        Text("Re-pair", style = MaterialTheme.typography.labelLarge)
                                    }
                                    MbyButton(
                                        onClick = { showScanner = true },
                                        variant = MbyButtonVariant.Secondary,
                                        enabled = !uiState.isBusy,
                                        compact = true
                                    ) {
                                        Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(15.dp))
                                        Text("Scan QR", style = MaterialTheme.typography.labelLarge)
                                    }
                                }
                            }
                        }
                    }

                    if (showRePairPanel) {
                        PairingCard(
                            title = "Re-pair Meloberry Studio",
                            isBusy = uiState.isBusy,
                            discoveredDesktops = uiState.discoveredDesktops,
                            pairingLink = pairingLink,
                            onPairingLinkChange = { pairingLink = it },
                            manualHost = manualHost,
                            onManualHostChange = { manualHost = it },
                            manualPort = manualPort,
                            onManualPortChange = { manualPort = it },
                            manualPin = manualPin,
                            onManualPinChange = { manualPin = it },
                            manualFp = manualFp,
                            onManualFpChange = { manualFp = it },
                            onPickDiscovered = { d ->
                                manualHost = d.host
                                manualPort = d.port.toString()
                                manualName = d.displayName
                            },
                            onScanQr = { showScanner = true },
                            onPairWithLink = {
                                onPairWithLink(pairingLink)
                                pairingLink = ""
                            },
                            onPairManual = {
                                val port = manualPort.toIntOrNull() ?: return@PairingCard
                                onPairWithQr(
                                    PairingQrData(
                                        host = manualHost.trim(),
                                        port = port,
                                        pin = manualPin.trim(),
                                        certFingerprintSha256 = manualFp.trim().lowercase(),
                                        serverName = manualName.ifBlank { paired.serverName }
                                    )
                                )
                            }
                        )
                    }

                    // Paired Desktop Card with .ws-dot live status dot
                    MbySurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Box(modifier = Modifier.size(44.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(44.dp)
                                            .clip(MeloberryShapeTokens.IconTile)
                                            .background(tokens.accentSoft),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.DesktopWindows,
                                            contentDescription = null,
                                            tint = tokens.accent,
                                            modifier = Modifier.size(22.dp)
                                        )
                                    }
                                    Box(
                                        modifier = Modifier
                                            .align(Alignment.TopEnd)
                                            .size(11.dp)
                                            .clip(CircleShape)
                                            .background(if (uiState.isDeviceRevoked) tokens.bad else tokens.ok)
                                            .border(2.dp, tokens.surface, CircleShape)
                                    )
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = paired.serverName,
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = tokens.text,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = "${paired.host}:${paired.port} · ${paired.certFingerprintSha256.take(12)}…",
                                        style = textStyles.tabularBadge,
                                        color = tokens.muted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                MbyButton(
                                    onClick = onSyncNow,
                                    variant = MbyButtonVariant.Primary,
                                    enabled = !uiState.isBusy
                                ) {
                                    if (uiState.isBusy) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(15.dp),
                                            strokeWidth = 2.dp,
                                            color = Color.White
                                        )
                                    } else {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_mby_refresh),
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                    Text("Sync Now", style = MaterialTheme.typography.labelLarge)
                                }
                                MbyButton(
                                    onClick = onUnpair,
                                    variant = MbyButtonVariant.DangerGhost
                                ) {
                                    Text("Unpair", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }

                    // Desktop Session Catalog
                    MbySurfaceCard(modifier = Modifier.fillMaxWidth()) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Desktop Session Catalog",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = tokens.text
                                )
                                if (uiState.remoteCatalog.isNotEmpty()) {
                                    MbyPill(text = "${uiState.remoteCatalog.size}", tone = MbyPillTone.Neutral)
                                }
                            }
                            if (uiState.remoteCatalog.isEmpty()) {
                                Text(
                                    text = "Tap Sync Now to browse sessions available on your Desktop Studio.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = tokens.muted
                                )
                            } else {
                                uiState.remoteCatalog.forEach { item ->
                                    val isPinned = item.sessionId in uiState.pinnedSessionIds
                                    Surface(
                                        modifier = Modifier.fillMaxWidth(),
                                        shape = RoundedCornerShape(12.dp),
                                        color = tokens.background,
                                        border = BorderStroke(1.dp, tokens.border)
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = item.name,
                                                    style = MaterialTheme.typography.bodyLarge,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = tokens.text,
                                                    maxLines = 2,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${item.articleCount} art · ${item.questionCount} q",
                                                    style = textStyles.tabularBadge,
                                                    color = tokens.muted
                                                )
                                            }
                                            if (isPinned) {
                                                MbyButton(
                                                    onClick = { onTogglePin(item, true) },
                                                    variant = MbyButtonVariant.DangerGhost,
                                                    enabled = !uiState.isBusy,
                                                    compact = true
                                                ) {
                                                    Text("Remove", style = MaterialTheme.typography.labelMedium)
                                                }
                                            } else {
                                                MbyButton(
                                                    onClick = { onTogglePin(item, false) },
                                                    variant = MbyButtonVariant.SoftAccent,
                                                    enabled = !uiState.isBusy,
                                                    compact = true
                                                ) {
                                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(15.dp))
                                                    Text("Pin", style = MaterialTheme.typography.labelMedium)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    PairingCard(
                        title = "Pair Meloberry Studio",
                        isBusy = uiState.isBusy,
                        discoveredDesktops = uiState.discoveredDesktops,
                        pairingLink = pairingLink,
                        onPairingLinkChange = { pairingLink = it },
                        manualHost = manualHost,
                        onManualHostChange = { manualHost = it },
                        manualPort = manualPort,
                        onManualPortChange = { manualPort = it },
                        manualPin = manualPin,
                        onManualPinChange = { manualPin = it },
                        manualFp = manualFp,
                        onManualFpChange = { manualFp = it },
                        onPickDiscovered = { d ->
                            manualHost = d.host
                            manualPort = d.port.toString()
                            manualName = d.displayName
                        },
                        onScanQr = { showScanner = true },
                        onPairWithLink = {
                            onPairWithLink(pairingLink)
                            pairingLink = ""
                        },
                        onPairManual = {
                            val port = manualPort.toIntOrNull() ?: return@PairingCard
                            onPairWithQr(
                                PairingQrData(
                                    host = manualHost.trim(),
                                    port = port,
                                    pin = manualPin.trim(),
                                    certFingerprintSha256 = manualFp.trim().lowercase(),
                                    serverName = manualName.ifBlank { "Meloberry Studio" }
                                )
                            )
                        }
                    )
                }

                // Desktop-parity Appearance & Reading Card (4-Theme Swatches + Text Size)
                MbySurfaceCard(modifier = Modifier.fillMaxWidth()) {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(
                                text = "Appearance & Reading",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = tokens.text
                            )
                            Text(
                                text = "Matches Meloberry Desktop Studio's 4 themes",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.muted
                            )
                        }

                        MbyThemeSwatchStrip(
                            themeMode = themeMode,
                            onSelectTheme = onSelectTheme
                        )

                        HorizontalDivider(thickness = 1.dp, color = tokens.border)

                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                text = "STUDY TEXT SIZE",
                                style = textStyles.microHeader,
                                color = tokens.muted
                            )
                            MbySegmentedControl(
                                options = ReaderScale.entries,
                                selected = readerScale,
                                onSelect = onSelectReaderScale,
                                labelFor = { it.label },
                                fillWidth = true
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))
            }
        }
    }

    if (showScanner) {
        QrScannerDialog(
            onQrScanned = { qr ->
                showScanner = false
                onPairWithQr(qr)
            },
            onCaptureQrScanned = { qr ->
                showScanner = false
                onCaptureQrScanned(qr)
            },
            onDismiss = { showScanner = false }
        )
    }
}

@Composable
private fun PairingCard(
    title: String,
    isBusy: Boolean,
    discoveredDesktops: List<DiscoveredDesktop>,
    pairingLink: String,
    onPairingLinkChange: (String) -> Unit,
    manualHost: String,
    onManualHostChange: (String) -> Unit,
    manualPort: String,
    onManualPortChange: (String) -> Unit,
    manualPin: String,
    onManualPinChange: (String) -> Unit,
    manualFp: String,
    onManualFpChange: (String) -> Unit,
    onPickDiscovered: (DiscoveredDesktop) -> Unit,
    onScanQr: () -> Unit,
    onPairWithLink: () -> Unit,
    onPairManual: () -> Unit
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    var manualExpanded by remember { mutableStateOf(false) }

    MbySurfaceCard(
        modifier = Modifier.fillMaxWidth(),
        primaryWash = true
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = tokens.text
                )
                Text(
                    text = "Open Meloberry Studio on your PC → Settings → Android Companion → Enable LAN Sync → Pair Android Device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.muted
                )
            }

            MbyButton(
                onClick = onScanQr,
                variant = MbyButtonVariant.Primary,
                enabled = !isBusy,
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(18.dp))
                Text("Scan Pairing QR Code", style = MaterialTheme.typography.labelLarge)
            }

            if (discoveredDesktops.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        text = "DISCOVERED ON WI-FI",
                        style = textStyles.microHeader,
                        color = tokens.accent
                    )
                    discoveredDesktops.forEach { d ->
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .clickable {
                                    onPickDiscovered(d)
                                    manualExpanded = true
                                },
                            shape = RoundedCornerShape(10.dp),
                            color = tokens.surface,
                            border = BorderStroke(1.dp, tokens.border)
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(d.displayName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = tokens.text)
                                Text("${d.host}:${d.port}", style = textStyles.tabularBadge, color = tokens.muted)
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = tokens.border)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                MbyTextField(
                    value = pairingLink,
                    onValueChange = onPairingLinkChange,
                    label = "Or paste pairing link",
                    placeholder = "meloberry://pair?..."
                )
                MbyButton(
                    onClick = onPairWithLink,
                    variant = MbyButtonVariant.Secondary,
                    enabled = !isBusy && pairingLink.trim().startsWith("meloberry://pair", ignoreCase = true),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                    Text("Pair via Link", style = MaterialTheme.typography.labelLarge)
                }
            }

            // Collapsible manual entry to keep mobile view calm & scannable
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .clickable { manualExpanded = !manualExpanded }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Manual connection details",
                    style = MaterialTheme.typography.labelMedium,
                    color = tokens.muted
                )
                Icon(
                    imageVector = if (manualExpanded) Icons.Default.KeyboardArrowUp else Icons.Default.KeyboardArrowDown,
                    contentDescription = if (manualExpanded) "Hide manual pairing" else "Show manual pairing",
                    tint = tokens.muted,
                    modifier = Modifier.size(18.dp)
                )
            }

            AnimatedVisibility(
                visible = manualExpanded,
                enter = fadeIn(MeloberryMotion.standardTween()) + expandVertically(MeloberryMotion.revealTween())
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MbyTextField(
                            value = manualHost,
                            onValueChange = onManualHostChange,
                            label = "Host IP",
                            placeholder = "192.168.1.10",
                            modifier = Modifier.weight(2f)
                        )
                        MbyTextField(
                            value = manualPort,
                            onValueChange = onManualPortChange,
                            label = "Port",
                            placeholder = "47821",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    MbyTextField(
                        value = manualPin,
                        onValueChange = { onManualPinChange(it.take(6)) },
                        label = "6-Digit PIN",
                        placeholder = "000000"
                    )
                    MbyTextField(
                        value = manualFp,
                        onValueChange = onManualFpChange,
                        label = "TLS Fingerprint (64-char SHA-256)",
                        placeholder = "abcdef0123..."
                    )
                    MbyButton(
                        onClick = onPairManual,
                        variant = MbyButtonVariant.Primary,
                        enabled = !isBusy && manualHost.isNotBlank() && manualPin.length == 6 && manualFp.trim().length == 64,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Pair Manually", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}
