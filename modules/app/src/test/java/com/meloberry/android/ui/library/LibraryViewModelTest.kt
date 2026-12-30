package com.meloberry.android.ui.library

import androidx.lifecycle.SavedStateHandle
import com.meloberry.android.domain.model.LibraryFilter
import com.meloberry.android.domain.model.PackageImportResult
import com.meloberry.android.domain.model.PackageOrigin
import com.meloberry.android.domain.model.StudyPackage
import com.meloberry.android.domain.model.StudyProgress
import com.meloberry.android.domain.model.StudySession
import com.meloberry.android.domain.usecase.ObserveLibraryCardsUseCase
import com.meloberry.android.fakes.FakePackageRepository
import com.meloberry.android.fakes.MainDispatcherRule
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class LibraryViewModelTest {

    @get:Rule
    val mainDispatcherRule = MainDispatcherRule()

    private fun samplePackage(id: String, title: String, origin: PackageOrigin) = StudyPackage(
        packageId = id,
        kind = "session",
        title = title,
        description = "Desc $id",
        origin = origin,
        extractedDirPath = "/pkg/$id",
        sessionCount = 1,
        articleCount = 1,
        questionCount = 3,
        importedAtUtc = 100L
    )

    private fun sampleSession(pkgId: String, title: String, subject: String) = StudySession(
        sessionKey = "$pkgId::S1",
        packageId = pkgId,
        sessionId = "S1",
        title = title,
        description = "",
        subject = subject,
        topic = "Core",
        articleCount = 1,
        questionCount = 3,
        workspaceJsonPath = "/pkg/$pkgId/workspace.json",
        assetsRootPath = "/pkg/$pkgId/assets"
    )

    @Test
    fun searchAndFilterPersistInSavedStateHandleAndFilterCards() = runTest {
        val repo = FakePackageRepository()
        repo.packagesFlow.value = listOf(
            samplePackage("P1", "Cardiology", PackageOrigin.LAN_PINNED),
            samplePackage("P2", "Neurology", PackageOrigin.LOCAL_IMPORT)
        )
        repo.sessionsFlow.value = listOf(
            sampleSession("P1", "Heart Valves", "Medicine"),
            sampleSession("P2", "Cranial Nerves", "Neuro")
        )
        repo.progressFlow.value = listOf(
            StudyProgress("P1::S1", lastSlideIndex = 1, totalSlides = 4)
        )

        val handle = SavedStateHandle()
        val useCase = ObserveLibraryCardsUseCase(repo, mainDispatcherRule.dispatcher)
        val vm = LibraryViewModel(handle, useCase, repo)

        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect {}
        }
        advanceUntilIdle()

        assertEquals(2, vm.uiState.value.items.size)
        assertEquals(0.5f, vm.uiState.value.items.first { it.pkg.packageId == "P1" }.progressFraction, 0.01f)

        vm.setFilter(LibraryFilter.PINNED)
        advanceUntilIdle()
        assertEquals(listOf("P1"), vm.uiState.value.items.map { it.pkg.packageId })
        assertEquals(LibraryFilter.PINNED.name, handle.get<String>("library_active_filter"))

        vm.setFilter(LibraryFilter.ALL)
        vm.setSearchQuery("cranial")
        advanceUntilIdle()
        assertEquals(listOf("P2"), vm.uiState.value.items.map { it.pkg.packageId })
        assertEquals("cranial", handle.get<String>("library_search_query"))

        collectJob.cancel()
    }

    @Test
    fun importAndDeleteEmitIdBackedUserMessagesThatClearOnAck() = runTest {
        val repo = FakePackageRepository()
        val pkg = samplePackage("P9", "Renal", PackageOrigin.LOCAL_IMPORT)
        val sess = sampleSession("P9", "Nephron", "Medicine")
        repo.nextImportResult = Result.success(PackageImportResult(pkg, listOf(sess)))

        val vm = LibraryViewModel(
            SavedStateHandle(),
            ObserveLibraryCardsUseCase(repo, mainDispatcherRule.dispatcher),
            repo
        )

        val collectJob = backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            vm.uiState.collect {}
        }

        vm.importPackageUriString("content://docs/renal.mbypkg")
        advanceUntilIdle()

        val messages = vm.uiState.value.userMessages
        assertEquals(1, messages.size)
        assertFalse(messages.first().isError)
        assertTrue(messages.first().text.contains("Renal"))

        vm.onMessageShown(messages.first().id)
        advanceUntilIdle()
        assertTrue(vm.uiState.value.userMessages.isEmpty())

        vm.deletePackage("P9")
        advanceUntilIdle()
        assertEquals(listOf("P9"), repo.deletedPackageIds)
        assertEquals(1, vm.uiState.value.userMessages.size)

        collectJob.cancel()
    }
}
