package com.meloberry.android.ui.sync

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meloberry.android.domain.logic.PairingUriParser
import com.meloberry.android.domain.model.DiscoveredDesktop
import com.meloberry.android.domain.model.PackageOrigin
import com.meloberry.android.domain.model.PairedDesktop
import com.meloberry.android.domain.model.PairingQrData
import com.meloberry.android.domain.model.RemoteCatalogSession
import com.meloberry.android.domain.model.SyncOutcome
import com.meloberry.android.domain.repository.LanSyncRepository
import com.meloberry.android.domain.repository.PackageRepository
import com.meloberry.android.domain.usecase.PairAndSyncDesktopUseCase
import com.meloberry.android.ui.common.UserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SyncViewModel @Inject constructor(
    private val lanSyncRepository: LanSyncRepository,
    packageRepository: PackageRepository,
    private val pairAndSyncDesktopUseCase: PairAndSyncDesktopUseCase
) : ViewModel() {

    private val isBusy = MutableStateFlow(false)
    private val userMessages = MutableStateFlow<List<UserMessage>>(emptyList())

    private val coreData = combine(
        lanSyncRepository.observePairedDesktop(),
        lanSyncRepository.observePendingTelemetryCount(),
        lanSyncRepository.discoveredDesktops,
        lanSyncRepository.remoteCatalog,
        packageRepository.observePackages()
    ) { paired, pendingCount, discovered, catalog, packages ->
        val pinnedIds = packages
            .filter { it.origin == PackageOrigin.LAN_PINNED }
            .map { it.packageId }
            .toSet()
        CoreSyncSnapshot(paired, pendingCount, discovered, catalog, pinnedIds)
    }

    val uiState: StateFlow<SyncUiState> = combine(
        coreData,
        lanSyncRepository.isDeviceRevoked,
        isBusy,
        userMessages
    ) { core, revoked, busy, messages ->
        SyncUiState(
            pairedDesktop = core.paired,
            pendingTelemetryCount = core.pendingCount,
            discoveredDesktops = core.discovered,
            remoteCatalog = core.catalog,
            pinnedSessionIds = core.pinnedIds,
            isDeviceRevoked = revoked,
            isBusy = busy,
            userMessages = messages
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = SyncUiState()
    )

    fun startDiscovery() = lanSyncRepository.startMdnsDiscovery()
    fun stopDiscovery() = lanSyncRepository.stopMdnsDiscovery()

    fun onMessageShown(messageId: Long) {
        userMessages.update { list -> list.filterNot { it.id == messageId } }
    }

    fun pairWithLink(rawUri: String, deviceName: String = "") {
        val parsed = PairingUriParser.parse(rawUri)
        if (parsed == null) {
            enqueueMessage(
                UserMessage.error(
                    "Invalid pairing link. Copy the full meloberry://pair?... link from Meloberry Studio."
                )
            )
            return
        }
        pairWithQr(parsed, deviceName)
    }

    fun pairWithQr(qrData: PairingQrData, deviceName: String = "") {
        if (isBusy.value) return
        viewModelScope.launch {
            isBusy.value = true
            pairAndSyncDesktopUseCase(qrData, deviceName.takeIf { it.isNotBlank() })
                .onSuccess { result ->
                    when (val outcome = result.syncOutcome) {
                        is SyncOutcome.Success -> enqueueMessage(
                            UserMessage.info(
                                "Paired with ${result.pairedDesktop.serverName} · ${formatSyncSummary(outcome)}"
                            )
                        )
                        is SyncOutcome.NotPaired -> enqueueMessage(
                            UserMessage.info("Paired with ${result.pairedDesktop.serverName}.")
                        )
                        is SyncOutcome.Revoked -> enqueueMessage(UserMessage.error(outcome.message))
                        is SyncOutcome.OfflineOrFailed -> {
                            enqueueMessage(UserMessage.info("Paired with ${result.pairedDesktop.serverName}."))
                            enqueueMessage(UserMessage.error(outcome.message))
                        }
                    }
                }
                .onFailure { err ->
                    enqueueMessage(UserMessage.error(err.message ?: "Pairing failed."))
                }
            isBusy.value = false
        }
    }

    fun syncNow() {
        if (isBusy.value) return
        viewModelScope.launch {
            isBusy.value = true
            when (val outcome = lanSyncRepository.syncNow()) {
                is SyncOutcome.Success -> enqueueMessage(UserMessage.info(formatSyncSummary(outcome)))
                is SyncOutcome.NotPaired -> enqueueMessage(UserMessage.error("No Desktop paired yet."))
                is SyncOutcome.Revoked -> enqueueMessage(UserMessage.error(outcome.message))
                is SyncOutcome.OfflineOrFailed -> enqueueMessage(UserMessage.error(outcome.message))
            }
            isBusy.value = false
        }
    }

    fun unpair() {
        viewModelScope.launch {
            lanSyncRepository.unpairDesktop()
            enqueueMessage(UserMessage.info("Unpaired Desktop Studio."))
        }
    }

    fun togglePin(session: RemoteCatalogSession, isCurrentlyPinned: Boolean) {
        if (isBusy.value) return
        viewModelScope.launch {
            isBusy.value = true
            if (isCurrentlyPinned) {
                lanSyncRepository.unpinSession(session.sessionId)
                enqueueMessage(UserMessage.info("Removed \"${session.name}\" from pinned library."))
            } else {
                lanSyncRepository.pinSession(session)
                    .onSuccess {
                        enqueueMessage(UserMessage.info("Pinned \"${session.name}\" for offline study."))
                    }
                    .onFailure { err ->
                        enqueueMessage(UserMessage.error(err.message ?: "Download failed."))
                    }
            }
            isBusy.value = false
        }
    }

    override fun onCleared() {
        lanSyncRepository.stopMdnsDiscovery()
        super.onCleared()
    }

    private fun enqueueMessage(message: UserMessage) {
        userMessages.update { it + message }
    }

    private fun formatSyncSummary(outcome: SyncOutcome.Success): String =
        "Synced · ${outcome.telemetryUploaded} report(s), ${outcome.refreshedPinnedSessions} updated, ${outcome.examsSynced} exam change(s)."

    private data class CoreSyncSnapshot(
        val paired: PairedDesktop?,
        val pendingCount: Int,
        val discovered: List<DiscoveredDesktop>,
        val catalog: List<RemoteCatalogSession>,
        val pinnedIds: Set<String>
    )
}
