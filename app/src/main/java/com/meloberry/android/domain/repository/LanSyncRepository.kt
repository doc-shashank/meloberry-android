package com.meloberry.android.domain.repository

import com.meloberry.android.domain.model.CachedAnalyticsSnapshot
import com.meloberry.android.domain.model.DiscoveredDesktop
import com.meloberry.android.domain.model.ExamMutationOutcome
import com.meloberry.android.domain.model.PackageImportResult
import com.meloberry.android.domain.model.PairedDesktop
import com.meloberry.android.domain.model.PairingQrData
import com.meloberry.android.domain.model.PendingExamMutation
import com.meloberry.android.domain.model.RemoteCatalogSession
import com.meloberry.android.domain.model.StudySession
import com.meloberry.android.domain.model.SyncOutcome
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface LanSyncRepository {
    val remoteCatalog: StateFlow<List<RemoteCatalogSession>>
    val isDeviceRevoked: StateFlow<Boolean>
    val discoveredDesktops: StateFlow<List<DiscoveredDesktop>>

    fun observePairedDesktop(): Flow<PairedDesktop?>
    fun observeCachedDashboard(): Flow<CachedAnalyticsSnapshot?>
    fun observePendingTelemetryCount(): Flow<Int>
    fun observePendingExamMutations(): Flow<List<PendingExamMutation>>

    fun startMdnsDiscovery()
    fun stopMdnsDiscovery()

    suspend fun pairWithDesktop(qrData: PairingQrData, deviceName: String? = null): Result<PairedDesktop>
    suspend fun unpairDesktop()
    suspend fun syncIfPaired(): SyncOutcome
    suspend fun syncNow(): SyncOutcome
    suspend fun refreshRemoteCatalog(): Result<List<RemoteCatalogSession>>
    suspend fun pinSession(session: RemoteCatalogSession): Result<PackageImportResult>
    suspend fun unpinSession(sessionId: String)

    suspend fun pullReviewDeck(
        mode: String,
        limit: Int = 25,
        workspaceId: String? = null,
        leechesOnly: Boolean = false
    ): Result<StudySession>

    suspend fun upsertExamTarget(
        workspaceId: String,
        examName: String,
        targetDateUtc: String,
        dailyCap: Int
    ): ExamMutationOutcome

    suspend fun deleteExamTarget(workspaceId: String): ExamMutationOutcome
}
