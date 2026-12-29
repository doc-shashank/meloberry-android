package com.meloberry.android.domain.logic

import com.meloberry.android.domain.model.RemoteCatalogSession

object CatalogSyncDiffCalculator {
    fun computeSessionsToRefresh(
        remoteCatalog: List<RemoteCatalogSession>,
        localPinnedHashes: Map<String, String>
    ): List<RemoteCatalogSession> =
        remoteCatalog.filter { remote ->
            val localHash = localPinnedHashes[remote.sessionId] ?: return@filter false
            !localHash.equals(remote.contentHashSha256, ignoreCase = true)
        }
}
