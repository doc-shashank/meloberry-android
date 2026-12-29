package com.meloberry.android.ui.sync

import com.meloberry.android.domain.model.DiscoveredDesktop
import com.meloberry.android.domain.model.PairedDesktop
import com.meloberry.android.domain.model.RemoteCatalogSession
import com.meloberry.android.ui.common.UserMessage

data class SyncUiState(
    val pairedDesktop: PairedDesktop? = null,
    val pendingTelemetryCount: Int = 0,
    val discoveredDesktops: List<DiscoveredDesktop> = emptyList(),
    val remoteCatalog: List<RemoteCatalogSession> = emptyList(),
    val pinnedSessionIds: Set<String> = emptySet(),
    val isDeviceRevoked: Boolean = false,
    val isBusy: Boolean = false,
    val userMessages: List<UserMessage> = emptyList()
)
