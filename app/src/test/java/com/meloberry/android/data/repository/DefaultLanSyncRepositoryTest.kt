package com.meloberry.android.data.repository

import com.meloberry.android.data.source.local.PendingTelemetryRecord
import com.meloberry.android.data.source.remote.LanTelemetryBatchResponseDto
import com.meloberry.android.data.source.remote.LanTelemetryItemResultDto
import com.meloberry.android.data.source.remote.RemoteCallResult
import com.meloberry.android.domain.model.ExamMutationKind
import com.meloberry.android.domain.model.ExamMutationOutcome
import com.meloberry.android.domain.model.ExamMutationPushResult
import com.meloberry.android.domain.model.PackageImportResult
import com.meloberry.android.domain.model.PackageOrigin
import com.meloberry.android.domain.model.PairedDesktop
import com.meloberry.android.domain.model.PendingExamMutation
import com.meloberry.android.domain.model.RemoteCatalogSession
import com.meloberry.android.domain.model.StudyPackage
import com.meloberry.android.domain.model.SyncOutcome
import com.meloberry.android.fakes.FakeLanSyncLocalDataSource
import com.meloberry.android.fakes.FakeLanSyncRemoteDataSource
import com.meloberry.android.fakes.FakeMdnsDesktopDiscovery
import com.meloberry.android.fakes.FakePackageRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultLanSyncRepositoryTest {

    private fun pairedDesktop() = PairedDesktop(
        deviceId = "dev1",
        serverName = "Studio",
        host = "192.168.1.10",
        port = 47821,
        certFingerprintSha256 = "a".repeat(64)
    )

    @Test
    fun syncNow_uploadsTelemetryFlushesExamsRefreshesDashboardAndUpdatedPinnedSessions() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val local = FakeLanSyncLocalDataSource().apply {
            pairedFlow.value = pairedDesktop()
            pendingTelemetry.add(PendingTelemetryRecord("rep1", "S1", """{"schemaVersion":"1.0"}"""))
            pendingExamMutationsFlow.value = listOf(
                PendingExamMutation("S1", ExamMutationKind.UPSERT, "Midterm", "2027-06-01T00:00:00Z", 40, 1L)
            )
            pinnedHashes = mapOf("S1" to "old_hash")
        }
        val remote = FakeLanSyncRemoteDataSource().apply {
            telemetryHandler = { _, _ ->
                RemoteCallResult.Success(
                    LanTelemetryBatchResponseDto(results = listOf(LanTelemetryItemResultDto(workspaceId = "S1")))
                )
            }
            examPushHandler = { _, _ -> ExamMutationPushResult.Accepted }
            catalogHandler = {
                RemoteCallResult.Success(
                    listOf(RemoteCatalogSession("S1", "Cardio", null, "Med", "Heart", 1, 2, null, "new_hash"))
                )
            }
        }
        val pkgRepo = FakePackageRepository().apply {
            nextImportResult = Result.success(
                PackageImportResult(
                    StudyPackage("S1", "session", "Cardio", "", PackageOrigin.LAN_PINNED, "new_hash", "/p", null, null, 1, 1, 2, false, 1L),
                    emptyList()
                )
            )
        }
        val repo = DefaultLanSyncRepository(
            localDataSource = local,
            remoteDataSource = remote,
            mdnsDiscovery = FakeMdnsDesktopDiscovery(),
            packageRepository = pkgRepo,
            ioDispatcher = dispatcher,
            externalScope = CoroutineScope(SupervisorJob() + dispatcher)
        )

        val outcome = repo.syncNow()
        assertTrue(outcome is SyncOutcome.Success)
        val success = outcome as SyncOutcome.Success
        assertEquals(1, success.telemetryUploaded)
        assertEquals(1, success.examsSynced)
        assertEquals(1, success.refreshedPinnedSessions)
        assertEquals(listOf("rep1"), local.uploadedReportIds)
        assertTrue(local.getPendingExamMutations().isEmpty())
        assertEquals(listOf("/tmp/S1.mbypkg"), remote.deletedTempFiles)
        assertFalse(repo.isDeviceRevoked.value)
    }

    @Test
    fun syncNow_setsRevokedStateOn401Unauthorized() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val local = FakeLanSyncLocalDataSource().apply { pairedFlow.value = pairedDesktop() }
        val remote = FakeLanSyncRemoteDataSource().apply {
            dashboardHandler = { RemoteCallResult.Unauthorized() }
        }
        val repo = DefaultLanSyncRepository(
            localDataSource = local,
            remoteDataSource = remote,
            mdnsDiscovery = FakeMdnsDesktopDiscovery(),
            packageRepository = FakePackageRepository(),
            ioDispatcher = dispatcher,
            externalScope = CoroutineScope(SupervisorJob() + dispatcher)
        )

        val outcome = repo.syncNow()
        assertTrue(outcome is SyncOutcome.Revoked)
        assertTrue(repo.isDeviceRevoked.value)
    }

    @Test
    fun upsertExamTarget_drops4xxRejectionAndKeeps5xxQueuedForRetry() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val local = FakeLanSyncLocalDataSource().apply { pairedFlow.value = pairedDesktop() }
        val remote = FakeLanSyncRemoteDataSource()
        val repo = DefaultLanSyncRepository(
            localDataSource = local,
            remoteDataSource = remote,
            mdnsDiscovery = FakeMdnsDesktopDiscovery(),
            packageRepository = FakePackageRepository(),
            ioDispatcher = dispatcher,
            externalScope = CoroutineScope(SupervisorJob() + dispatcher)
        )

        remote.examPushHandler = { _, _ -> ExamMutationPushResult.Rejected(400, "Past date") }
        val rejected = repo.upsertExamTarget("W1", "Exam", "2020-01-01T00:00:00Z", 30)
        assertTrue(rejected is ExamMutationOutcome.Rejected)
        assertTrue(local.getPendingExamMutations().isEmpty())

        remote.examPushHandler = { _, _ -> ExamMutationPushResult.TransientFailure("HTTP 503") }
        val queued = repo.upsertExamTarget("W2", "Exam 2", "2027-01-01T00:00:00Z", 30)
        assertTrue(queued is ExamMutationOutcome.QueuedOffline)
        assertEquals(1, local.getPendingExamMutations().size)
    }
}
