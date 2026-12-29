package com.meloberry.android.ui.library

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meloberry.android.data.db.PackageEntity
import com.meloberry.android.data.db.PackageSource
import com.meloberry.android.data.db.SessionEntity
import com.meloberry.android.data.db.StudyProgressEntity
import com.meloberry.android.data.pkg.MbypkgImportResult
import com.meloberry.android.data.pkg.PackageRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class LibraryFilter(val label: String) {
    All("All"),
    Pinned("Pinned"),
    Local("Local"),
    ReviewDecks("Review Decks")
}

data class LibraryPackageCard(
    val pkg: PackageEntity,
    val sessions: List<SessionEntity>,
    val progressPercent: Float
)

data class LibraryUiState(
    val searchQuery: String = "",
    val activeFilter: LibraryFilter = LibraryFilter.All,
    val items: List<LibraryPackageCard> = emptyList(),
    val isImporting: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class LibraryViewModel @Inject constructor(
    private val packageRepository: PackageRepository
) : ViewModel() {

    private val searchQuery = MutableStateFlow("")
    private val activeFilter = MutableStateFlow(LibraryFilter.All)
    private val isImporting = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val libraryData = combine(
        packageRepository.observePackages(),
        packageRepository.observeSessions(),
        packageRepository.observeProgress()
    ) { packages, sessions, progressList ->
        Triple(packages, sessions, progressList)
    }

    private val uiControls = combine(
        searchQuery,
        activeFilter,
        isImporting,
        statusMessage,
        errorMessage
    ) { query, filter, importing, status, error ->
        ControlSnapshot(query, filter, importing, status, error)
    }

    val uiState: StateFlow<LibraryUiState> = combine(libraryData, uiControls) { data, controls ->
        val (packages, sessions, progressList) = data
        val sessionsByPkg = sessions.groupBy { it.packageId }
        val progressByKey = progressList.associateBy { it.sessionKey }

        val cards = packages
            .filter { pkg -> matchesFilter(pkg, controls.filter) }
            .map { pkg ->
                val pkgSessions = sessionsByPkg[pkg.packageId].orEmpty()
                val progress = computePackageProgress(pkgSessions, progressByKey)
                LibraryPackageCard(pkg, pkgSessions, progress)
            }
            .filter { card -> matchesQuery(card, controls.query) }

        LibraryUiState(
            searchQuery = controls.query,
            activeFilter = controls.filter,
            items = cards,
            isImporting = controls.importing,
            statusMessage = controls.status,
            errorMessage = controls.error
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = LibraryUiState()
    )

    fun setSearchQuery(query: String) {
        searchQuery.value = query
    }

    fun setFilter(filter: LibraryFilter) {
        activeFilter.value = filter
    }

    fun clearMessages() {
        statusMessage.value = null
        errorMessage.value = null
    }

    fun importPackageUri(uri: Uri) {
        if (isImporting.value) return
        viewModelScope.launch {
            isImporting.value = true
            errorMessage.value = null
            statusMessage.value = null
            when (val res = packageRepository.importFromUri(uri, PackageSource.LOCAL_IMPORT)) {
                is MbypkgImportResult.Success -> {
                    val title = res.data.manifest.preview?.title?.ifBlank { res.data.manifest.id }
                        ?: res.data.manifest.id
                    statusMessage.value = "Imported \"$title\" (${res.data.sessions.size} session${if (res.data.sessions.size == 1) "" else "s"})."
                }
                is MbypkgImportResult.Failure -> {
                    errorMessage.value = res.error.message
                }
            }
            isImporting.value = false
        }
    }

    fun deletePackage(packageId: String) {
        viewModelScope.launch {
            packageRepository.deletePackage(packageId)
            statusMessage.value = "Removed package from library."
        }
    }

    private fun matchesFilter(pkg: PackageEntity, filter: LibraryFilter): Boolean =
        when (filter) {
            LibraryFilter.All -> true
            LibraryFilter.Pinned -> pkg.source == PackageSource.LAN_PINNED
            LibraryFilter.Local -> pkg.source == PackageSource.LOCAL_IMPORT
            LibraryFilter.ReviewDecks -> pkg.source == PackageSource.REVIEW_DECK || pkg.source == PackageSource.CRAM_DECK
        }

    private fun matchesQuery(card: LibraryPackageCard, rawQuery: String): Boolean {
        val q = rawQuery.trim().lowercase()
        if (q.isEmpty()) return true
        if (card.pkg.title.lowercase().contains(q) || card.pkg.description.lowercase().contains(q)) {
            return true
        }
        return card.sessions.any { s ->
            s.title.lowercase().contains(q) ||
                s.subject.lowercase().contains(q) ||
                s.topic.lowercase().contains(q)
        }
    }

    private fun computePackageProgress(
        sessions: List<SessionEntity>,
        progressByKey: Map<String, StudyProgressEntity>
    ): Float {
        if (sessions.isEmpty()) return 0f
        var sum = 0f
        for (s in sessions) {
            val p = progressByKey[s.sessionKey]
            if (p != null && p.totalSlides > 0) {
                sum += ((p.lastSlideIndex + 1).toFloat() / p.totalSlides.toFloat()).coerceIn(0f, 1f)
            }
        }
        return (sum / sessions.size).coerceIn(0f, 1f)
    }

    private data class ControlSnapshot(
        val query: String,
        val filter: LibraryFilter,
        val importing: Boolean,
        val status: String?,
        val error: String?
    )
}
