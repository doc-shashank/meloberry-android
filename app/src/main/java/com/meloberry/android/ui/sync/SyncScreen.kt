package com.meloberry.android.ui.sync

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.meloberry.android.domain.model.DiscoveredDesktop
import com.meloberry.android.domain.model.PairingQrData
import com.meloberry.android.domain.model.RemoteCatalogSession
import com.meloberry.android.domain.model.ThemeMode
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.meloberryColorTokensFor

@Composable
fun SyncRoute(
    themeMode: ThemeMode,
    onSelectTheme: (ThemeMode) -> Unit,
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
        onSelectTheme = onSelectTheme,
        onPairWithLink = { link -> viewModel.pairWithLink(link) },
        onPairWithQr = { qr -> viewModel.pairWithQr(qr) },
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
    onSelectTheme: (ThemeMode) -> Unit,
    onPairWithLink: (String) -> Unit,
    onPairWithQr: (PairingQrData) -> Unit,
    onSyncNow: () -> Unit,
    onUnpair: () -> Unit,
    onTogglePin: (RemoteCatalogSession, Boolean) -> Unit,
    onMessageShown: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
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

    Scaffold(
        modifier = modifier,
        containerColor = tokens.background,
        snackbarHost = { SnackbarHost(snackbarHostState) }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text("Sync & Settings", style = MaterialTheme.typography.headlineMedium, color = tokens.text)

            // Pending telemetry queue badge
            if (uiState.pendingTelemetryCount > 0) {
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    color = tokens.warn.copy(alpha = 0.14f),
                    border = BorderStroke(1.dp, tokens.warn.copy(alpha = 0.45f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.CloudUpload, contentDescription = null, tint = tokens.warn)
                        Text(
                            "${uiState.pendingTelemetryCount} completed session report(s) waiting to sync to Desktop.",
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
                        color = tokens.bad.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, tokens.bad.copy(alpha = 0.5f))
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = tokens.bad)
                                Text(
                                    "Device revoked in Meloberry Studio",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                    color = tokens.text
                                )
                            }
                            Text(
                                "Your offline library and pending study reports are safe. Re-pair with Meloberry Studio to resume syncing.",
                                style = MaterialTheme.typography.bodySmall,
                                color = tokens.muted
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { showRePairPanel = true },
                                    enabled = !uiState.isBusy
                                ) {
                                    Text("Re-pair via QR / Link")
                                }
                                OutlinedButton(
                                    onClick = { showScanner = true },
                                    enabled = !uiState.isBusy
                                ) {
                                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Scan QR")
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

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = tokens.surface),
                    border = BorderStroke(1.dp, tokens.border)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Icon(
                                Icons.Default.DesktopWindows,
                                contentDescription = null,
                                tint = if (uiState.isDeviceRevoked) tokens.bad else tokens.ok
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(paired.serverName, style = MaterialTheme.typography.titleMedium, color = tokens.text)
                                Text(
                                    "${paired.host}:${paired.port} · FP ${paired.certFingerprintSha256.take(12)}…",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = tokens.muted
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onSyncNow, enabled = !uiState.isBusy) {
                                if (uiState.isBusy) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary
                                    )
                                } else {
                                    Icon(Icons.Default.Sync, contentDescription = null)
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Sync Now")
                            }
                            TextButton(onClick = onUnpair) {
                                Text("Unpair", color = tokens.bad)
                            }
                        }
                    }
                }

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = tokens.surface),
                    border = BorderStroke(1.dp, tokens.border)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("Desktop Session Catalog", style = MaterialTheme.typography.titleMedium, color = tokens.text)
                        if (uiState.remoteCatalog.isEmpty()) {
                            Text("Tap Sync Now to browse sessions available on your Desktop.", style = MaterialTheme.typography.bodyMedium, color = tokens.muted)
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
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium, color = tokens.text)
                                            Text(
                                                "${item.articleCount} art · ${item.questionCount} q",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = tokens.muted
                                            )
                                        }
                                        if (isPinned) {
                                            OutlinedButton(onClick = { onTogglePin(item, true) }, enabled = !uiState.isBusy) {
                                                Text("Remove", color = tokens.bad)
                                            }
                                        } else {
                                            Button(onClick = { onTogglePin(item, false) }, enabled = !uiState.isBusy) {
                                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Pin")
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

            // Theme Picker
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = tokens.surface),
                border = BorderStroke(1.dp, tokens.border)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Appearance Theme", style = MaterialTheme.typography.titleMedium, color = tokens.text)
                    ThemeMode.entries.forEach { mode ->
                        val preview = meloberryColorTokensFor(mode, systemDark = mode == ThemeMode.Dark)
                        val selected = mode == themeMode
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectTheme(mode) },
                            shape = RoundedCornerShape(12.dp),
                            color = if (selected) tokens.accentSoft else tokens.background,
                            border = BorderStroke(1.dp, if (selected) tokens.accent else tokens.border)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(mode.displayName, style = MaterialTheme.typography.bodyLarge, color = tokens.text)
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Box(Modifier.size(16.dp).clip(CircleShape).background(preview.background))
                                    Box(Modifier.size(16.dp).clip(CircleShape).background(preview.surface))
                                    Box(Modifier.size(16.dp).clip(CircleShape).background(preview.accent))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showScanner) {
        QrScannerDialog(
            onQrScanned = { qr ->
                showScanner = false
                onPairWithQr(qr)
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
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = tokens.surface),
        border = BorderStroke(1.dp, tokens.border)
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = tokens.text)
            Text(
                "Open Meloberry Studio on your PC → Settings → Android Companion → Enable LAN Sync → Pair Android Device.",
                style = MaterialTheme.typography.bodyMedium,
                color = tokens.muted
            )
            Button(onClick = onScanQr, modifier = Modifier.fillMaxWidth(), enabled = !isBusy) {
                Icon(Icons.Default.QrCodeScanner, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Scan Pairing QR Code")
            }

            Text("Or paste pairing link:", style = MaterialTheme.typography.labelMedium, color = tokens.muted)
            OutlinedTextField(
                value = pairingLink,
                onValueChange = onPairingLinkChange,
                label = { Text("meloberry://pair?...") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedButton(
                onClick = onPairWithLink,
                enabled = !isBusy && pairingLink.trim().startsWith("meloberry://pair", ignoreCase = true),
                modifier = Modifier.fillMaxWidth()
            ) {
                Icon(Icons.Default.Link, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Pair via Link")
            }

            if (discoveredDesktops.isNotEmpty()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text("Discovered on LAN", style = MaterialTheme.typography.labelMedium, color = tokens.accent)
                discoveredDesktops.forEach { d ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        color = tokens.background,
                        border = BorderStroke(1.dp, tokens.border),
                        onClick = { onPickDiscovered(d) }
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(d.displayName, style = MaterialTheme.typography.bodyMedium, color = tokens.text)
                            Text("${d.host}:${d.port}", style = MaterialTheme.typography.labelMedium, color = tokens.muted)
                        }
                    }
                }
            }

            Text("Or enter manually:", style = MaterialTheme.typography.labelMedium, color = tokens.muted)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = manualHost,
                    onValueChange = onManualHostChange,
                    label = { Text("Host IP") },
                    singleLine = true,
                    modifier = Modifier.weight(2f)
                )
                OutlinedTextField(
                    value = manualPort,
                    onValueChange = onManualPortChange,
                    label = { Text("Port") },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            OutlinedTextField(
                value = manualPin,
                onValueChange = { onManualPinChange(it.take(6)) },
                label = { Text("6-Digit PIN") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(
                value = manualFp,
                onValueChange = onManualFpChange,
                label = { Text("TLS Fingerprint (64-char SHA-256)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Button(
                onClick = onPairManual,
                enabled = !isBusy && manualHost.isNotBlank() && manualPin.length == 6 && manualFp.trim().length == 64
            ) {
                Text("Pair Manually")
            }
        }
    }
}
