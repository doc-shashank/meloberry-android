package com.meloberry.android.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meloberry.android.domain.model.ReaderScale
import com.meloberry.android.domain.model.ThemeMode
import com.meloberry.android.domain.repository.LanSyncRepository
import com.meloberry.android.domain.repository.ThemeRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MainUiState(
    val themeMode: ThemeMode = ThemeMode.Berry,
    val readerScale: ReaderScale = ReaderScale.Standard,
    val pendingPackageUriString: String? = null,
    val dueTodayCount: Int = 0,
    val pendingTelemetryCount: Int = 0,
    val isPaired: Boolean = false,
    val isDeviceRevoked: Boolean = false
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val themeRepository: ThemeRepository,
    private val lanSyncRepository: LanSyncRepository
) : ViewModel() {

    private val pendingPackageUriString = MutableStateFlow<String?>(null)
    private var launchSyncStarted = false

    private val preferencesFlow = combine(
        themeRepository.themeMode,
        themeRepository.readerScale,
        pendingPackageUriString
    ) { mode, scale, pendingUri ->
        Triple(mode, scale, pendingUri)
    }

    private val syncBadgeFlow = combine(
        lanSyncRepository.observeCachedDashboard(),
        lanSyncRepository.observePendingTelemetryCount(),
        lanSyncRepository.observePairedDesktop(),
        lanSyncRepository.isDeviceRevoked
    ) { dashboard, pendingTelemetry, paired, revoked ->
        SyncBadgeState(
            dueTodayCount = dashboard?.dashboard?.kpis?.dueTodayCount ?: 0,
            pendingTelemetryCount = pendingTelemetry,
            isPaired = paired != null,
            isDeviceRevoked = revoked
        )
    }

    val uiState: StateFlow<MainUiState> = combine(
        preferencesFlow,
        syncBadgeFlow
    ) { (mode, scale, pendingUri), badges ->
        MainUiState(
            themeMode = mode,
            readerScale = scale,
            pendingPackageUriString = pendingUri,
            dueTodayCount = badges.dueTodayCount,
            pendingTelemetryCount = badges.pendingTelemetryCount,
            isPaired = badges.isPaired,
            isDeviceRevoked = badges.isDeviceRevoked
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = MainUiState()
    )

    fun selectTheme(mode: ThemeMode) {
        viewModelScope.launch {
            themeRepository.setThemeMode(mode)
        }
    }

    fun selectReaderScale(scale: ReaderScale) {
        viewModelScope.launch {
            themeRepository.setReaderScale(scale)
        }
    }

    fun onIncomingPackageUri(uriString: String) {
        if (uriString.isNotBlank()) {
            pendingPackageUriString.value = uriString
        }
    }

    fun onIncomingPackageConsumed() {
        pendingPackageUriString.value = null
    }

    fun syncIfPairedOnLaunch() {
        if (launchSyncStarted) return
        launchSyncStarted = true
        viewModelScope.launch {
            lanSyncRepository.syncIfPaired()
        }
    }
}

private data class SyncBadgeState(
    val dueTodayCount: Int,
    val pendingTelemetryCount: Int,
    val isPaired: Boolean,
    val isDeviceRevoked: Boolean
)
