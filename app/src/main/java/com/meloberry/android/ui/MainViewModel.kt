package com.meloberry.android.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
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
    val pendingPackageUriString: String? = null
)

@HiltViewModel
class MainViewModel @Inject constructor(
    private val themeRepository: ThemeRepository,
    private val lanSyncRepository: LanSyncRepository
) : ViewModel() {

    private val pendingPackageUriString = MutableStateFlow<String?>(null)
    private var launchSyncStarted = false

    val uiState: StateFlow<MainUiState> = combine(
        themeRepository.themeMode,
        pendingPackageUriString
    ) { mode, pendingUri ->
        MainUiState(
            themeMode = mode,
            pendingPackageUriString = pendingUri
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
