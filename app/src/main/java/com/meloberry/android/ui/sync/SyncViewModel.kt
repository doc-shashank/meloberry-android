package com.meloberry.android.ui.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meloberry.android.data.db.PackageSource
import com.meloberry.android.data.db.PairedDesktopEntity
import com.meloberry.android.data.pkg.PackageRepository
import com.meloberry.android.data.sync.DiscoveredDesktop
import com.meloberry.android.data.sync.LanCatalogSessionDto
import com.meloberry.android.data.sync.LanSyncRepository
import com.meloberry.android.data.sync.PairingQrData
import com.meloberry.android.data.sync.PairingUriParser
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SyncUiState(
    val pairedDesktop: PairedDesktopEntity? = null,
    val pendingTelemetryCount: Int = 0,
    val discoveredDesktops: List<DiscoveredDesktop> = emptyList(),
    val remoteCatalog: List<LanCatalogSessionDto> = emptyList(),
    val pinnedSessionIds: Set<String> = emptySet(),
    val isDeviceRevoked: Boolean = false,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class SyncViewModel @Inject constructor(
    private val syncRepository: LanSyncRepository,
    private val packageRepository: PackageRepository
) : ViewModel() {

    private val isBusy = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val coreData = combine(
        syncRepository.observePairedDesktop(),
        syncRepository.observePendingTelemetryCount(),
        syncRepository.discoveredDesktops,
        syncRepository.remoteCatalog,
        packageRepository.observePackages()
    ) { paired, pendingCount, discovered, catalog, packages ->
        val pinnedIds = packages.filter { it.source == PackageSource.LAN_PINNED }.map { it.packageId }.toSet()
        CoreSyncSnapshot(paired, pendingCount, discovered, catalog, pinnedIds)
    }

    val uiState: StateFlow<SyncUiState> = combine(
        coreData,
        syncRepository.isDeviceRevoked,
        isBusy,
        statusMessage,
        errorMessage
    ) { core, revoked, busy, status, err ->
        SyncUiState(
            pairedDesktop = core.paired,
            pendingTelemetryCount = core.pendingCount,
            discoveredDesktops = core.discovered,
            remoteCatalog = core.catalog,
            pinnedSessionIds = core.pinnedIds,
            isDeviceRevoked = revoked,
            isBusy = busy,
            statusMessage = status,
            errorMessage = err
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SyncUiState())

    fun startDiscovery() = syncRepository.startMdnsDiscovery()
    fun stopDiscovery() = syncRepository.stopMdnsDiscovery()

    fun syncIfPairedOnLaunch() {
        viewModelScope.launch {
            syncRepository.syncIfPaired()
        }
    }

    fun clearMessages() {
        statusMessage.value = null
        errorMessage.value = null
    }

    fun pairWithLink(rawUri: String, deviceName: String = "") {
        val parsed = PairingUriParser.parse(rawUri)
        if (parsed == null) {
            errorMessage.value = "Invalid pairing link. Copy the full meloberry://pair?... link from Meloberry Studio."
            return
        }
        pairWithQr(parsed, deviceName)
    }

    fun pairWithQr(qrData: PairingQrData, deviceName: String = "") {
        viewModelScope.launch {
            isBusy.value = true
            errorMessage.value = null
            statusMessage.value = null
            val res = syncRepository.pairWithDesktop(qrData, deviceName)
            res.onSuccess { paired ->
                val syncOutcome = syncRepository.syncNow()
                if (syncOutcome.ok) {
                    statusMessage.value = "Paired with ${paired.serverName} · ${syncOutcome.message}"
                } else {
                    statusMessage.value = "Paired with ${paired.serverName}."
                    errorMessage.value = syncOutcome.message
                }
            }.onFailure { err ->
                errorMessage.value = err.message ?: "Pairing failed."
            }
            isBusy.value = false
        }
    }

    fun syncNow() {
        if (isBusy.value) return
        viewModelScope.launch {
            isBusy.value = true
            errorMessage.value = null
            val outcome = syncRepository.syncNow()
            if (outcome.ok) statusMessage.value = outcome.message else errorMessage.value = outcome.message
            isBusy.value = false
        }
    }

    fun unpair() {
        viewModelScope.launch {
            syncRepository.unpairDesktop()
            statusMessage.value = "Unpaired Desktop Studio."
        }
    }

    fun togglePin(session: LanCatalogSessionDto, isCurrentlyPinned: Boolean) {
        viewModelScope.launch {
            isBusy.value = true
            if (isCurrentlyPinned) {
                syncRepository.unpinSession(session.sessionId)
                statusMessage.value = "Removed \"${session.name}\" from pinned library."
            } else {
                syncRepository.pinSession(session).onSuccess {
                    statusMessage.value = "Pinned \"${session.name}\" for offline study."
                }.onFailure { err ->
                    errorMessage.value = err.message ?: "Download failed."
                }
            }
            isBusy.value = false
        }
    }

    override fun onCleared() {
        syncRepository.stopMdnsDiscovery()
        super.onCleared()
    }

    private data class CoreSyncSnapshot(
        val paired: PairedDesktopEntity?,
        val pendingCount: Int,
        val discovered: List<DiscoveredDesktop>,
        val catalog: List<LanCatalogSessionDto>,
        val pinnedIds: Set<String>
    )
}
