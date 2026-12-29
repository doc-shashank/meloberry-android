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
        isBusy,
        statusMessage,
        errorMessage
    ) { core, busy, status, err ->
        SyncUiState(
            pairedDesktop = core.paired,
            pendingTelemetryCount = core.pendingCount,
            discoveredDesktops = core.discovered,
            remoteCatalog = core.catalog,
            pinnedSessionIds = core.pinnedIds,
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

    fun pairWithQr(qrData: PairingQrData, deviceName: String = "") {
        viewModelScope.launch {
            isBusy.value = true
            errorMessage.value = null
            statusMessage.value = null
            val res = syncRepository.pairWithDesktop(qrData, deviceName)
            res.onSuccess {
                statusMessage.value = "Paired with ${it.serverName}."
                val syncOutcome = syncRepository.syncNow()
                statusMessage.value = syncOutcome.message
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
