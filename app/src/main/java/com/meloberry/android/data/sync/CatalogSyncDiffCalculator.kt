package com.meloberry.android.data.sync

object CatalogSyncDiffCalculator {
    fun computeSessionsToRefresh(
        remoteCatalog: List<LanCatalogSessionDto>,
        localPinnedHashes: Map<String, String>
    ): List<LanCatalogSessionDto> =
        remoteCatalog.filter { remote ->
            val localHash = localPinnedHashes[remote.sessionId] ?: return@filter false
            !localHash.equals(remote.contentHashSha256, ignoreCase = true)
        }
}
