package com.meloberry.android.data.repository

import com.meloberry.android.data.db.PackageEntity
import com.meloberry.android.data.db.PackageSource
import com.meloberry.android.data.db.SessionEntity
import com.meloberry.android.data.model.ArticleBlockPackageDto
import com.meloberry.android.data.model.ComponentPackageDto
import com.meloberry.android.data.model.SessionPackageDto
import com.meloberry.android.domain.logic.TelemetryReportBuilder
import com.meloberry.android.domain.model.FreeRecallDraft
import com.meloberry.android.domain.model.TelemetrySessionInput
import com.meloberry.android.fakes.FakeAnswerMediaDataSource
import com.meloberry.android.fakes.FakeLibraryDao
import com.meloberry.android.fakes.FakePackageFileDataSource
import com.meloberry.android.fakes.FakeStudyProgressDao
import com.meloberry.android.fakes.FakeTelemetryDao
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DefaultPackageAndSessionRepositoryTest {

    @Test
    fun packageRepository_verifiesCoverPathOffMainThreadAndDeletesDirectory() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val libraryDao = FakeLibraryDao()
        val progressDao = FakeStudyProgressDao()
        val fileSource = FakePackageFileDataSource().apply {
            verifiedPaths = setOf("/pkg/p1/cover.png")
        }
        libraryDao.upsertPackage(
            PackageEntity(
                packageId = "P1",
                kind = "session",
                title = "Cardio",
                description = "",
                source = PackageSource.LOCAL_IMPORT,
                extractedDirPath = "/pkg/p1",
                coverImagePath = "/pkg/p1/cover.png",
                sessionCount = 1,
                articleCount = 1,
                questionCount = 0,
                importedAtUtc = 1L
            )
        )
        libraryDao.upsertPackage(
            PackageEntity(
                packageId = "P2",
                kind = "session",
                title = "Missing Cover",
                description = "",
                source = PackageSource.LOCAL_IMPORT,
                extractedDirPath = "/pkg/p2",
                coverImagePath = "/pkg/p2/missing.png",
                sessionCount = 1,
                articleCount = 1,
                questionCount = 0,
                importedAtUtc = 2L
            )
        )

        val repo = DefaultPackageRepository(
            libraryDao = libraryDao,
            progressDao = progressDao,
            fileDataSource = fileSource,
            ioDispatcher = dispatcher,
            externalScope = CoroutineScope(SupervisorJob() + dispatcher)
        )

        val pkgs = repo.observePackages().first()
        assertEquals("/pkg/p1/cover.png", pkgs.first { it.packageId == "P1" }.verifiedCoverImagePath)
        assertNull(pkgs.first { it.packageId == "P2" }.verifiedCoverImagePath)

        repo.deletePackage("P1")
        assertEquals(listOf("/pkg/p1"), fileSource.deletedDirs)
        assertNull(libraryDao.getPackageById("P1"))
    }

    @Test
    fun studySessionRepository_loadsSessionWithResolvedAssetsAndPersistsTelemetry() = runTest {
        val dispatcher = StandardTestDispatcher(testScheduler)
        val libraryDao = FakeLibraryDao()
        val progressDao = FakeStudyProgressDao()
        val telemetryDao = FakeTelemetryDao()
        val fileSource = FakePackageFileDataSource().apply {
            sessionDtoByPath["/pkg/p1/workspace.json"] = SessionPackageDto(
                id = "S1",
                name = "Cardio",
                components = listOf(
                    ComponentPackageDto(
                        id = "C1",
                        index = 0,
                        kind = "article",
                        title = "Overview",
                        articleBlocks = listOf(
                            ArticleBlockPackageDto(id = "B1", index = 0, kind = "image", imagePath = "assets/fig.png")
                        )
                    )
                )
            )
            resolvedAssets = mapOf("assets/fig.png" to "/pkg/p1/assets/fig.png")
        }
        libraryDao.upsertPackage(
            PackageEntity("P1", "session", "Cardio", "", PackageSource.REVIEW_DECK, null, "/pkg/p1", null, 1, 1, 0, false, 1L)
        )
        libraryDao.upsertSessions(
            listOf(SessionEntity("P1::S1", "P1", "S1", "Cardio", "", "Med", "Heart", 1, 0, "/pkg/p1/workspace.json", "/pkg/p1/assets"))
        )

        val repo = DefaultStudySessionRepository(
            libraryDao = libraryDao,
            progressDao = progressDao,
            telemetryDao = telemetryDao,
            fileDataSource = fileSource,
            answerMediaDataSource = FakeAnswerMediaDataSource(),
            ioDispatcher = dispatcher,
            externalScope = CoroutineScope(SupervisorJob() + dispatcher)
        )

        val loaded = repo.loadSession("P1::S1").getOrThrow()
        assertEquals("review", loaded.sessionMode)
        assertEquals("/pkg/p1/assets/fig.png", loaded.resolvedAssetPaths["assets/fig.png"])

        val draftMap = mapOf(
            "q_fr_1" to FreeRecallDraft(
                text = "Venous return increases preload.",
                attachmentPaths = listOf("/files/answer_media/p1/q_fr_1/note.jpg"),
                rating = "good",
                modelAnswerRevealed = true,
                revealCount = 1
            )
        )
        repo.saveProgress("P1::S1", 0, 1, 1, draftMap)
        advanceUntilIdle()
        assertEquals(1, progressDao.getProgress("P1::S1")?.revealedStageIndex)

        val reloaded = repo.loadSession("P1::S1").getOrThrow()
        assertEquals("Venous return increases preload.", reloaded.initialFreeRecallDrafts["q_fr_1"]?.text)
        assertEquals(listOf("/files/answer_media/p1/q_fr_1/note.jpg"), reloaded.initialFreeRecallDrafts["q_fr_1"]?.attachmentPaths)

        val report = TelemetryReportBuilder().build(
            TelemetrySessionInput(
                workspaceId = "S1",
                title = "Cardio",
                startedAtUtc = "2026-12-28T00:00:00Z",
                completedAtUtc = "2026-12-28T00:05:00Z",
                slides = emptyList()
            )
        )
        val reportId = repo.recordCompletedSession("P1", report, TelemetryReportBuilder.toJson(report))
        assertTrue(reportId.isNotBlank())
        assertEquals(1, telemetryDao.getPending().size)
        assertTrue(libraryDao.getPackageById("P1")!!.isCompletedPendingSync)
    }
}
