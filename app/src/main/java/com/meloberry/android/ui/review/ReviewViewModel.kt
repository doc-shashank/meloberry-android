package com.meloberry.android.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meloberry.android.data.db.SessionEntity
import com.meloberry.android.data.sync.AnalyticsDashboardDto
import com.meloberry.android.data.sync.ExamTargetDto
import com.meloberry.android.data.sync.ExamTargetOfflineMerger
import com.meloberry.android.data.sync.LanSyncJson
import com.meloberry.android.data.sync.LanSyncRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class ReviewUiState(
    val dashboard: AnalyticsDashboardDto? = null,
    val mergedExamTargets: List<ExamTargetDto> = emptyList(),
    val syncedAtUtc: Long? = null,
    val isPaired: Boolean = false,
    val pendingExamMutationCount: Int = 0,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null
)

@HiltViewModel
class ReviewViewModel @Inject constructor(
    private val syncRepository: LanSyncRepository
) : ViewModel() {

    private val isBusy = MutableStateFlow(false)
    private val statusMessage = MutableStateFlow<String?>(null)
    private val errorMessage = MutableStateFlow<String?>(null)

    private val dataFlow = combine(
        syncRepository.observeCachedDashboard(),
        syncRepository.observePendingExamMutations(),
        syncRepository.observePairedDesktop()
    ) { cached, mutations, paired ->
        val dashboard = cached?.jsonPayload?.let { runCatching { LanSyncJson.decodeDashboard(it) }.getOrNull() }
        val mergedExams = ExamTargetOfflineMerger.applyPendingMutations(dashboard?.examTargets.orEmpty(), mutations)
        Triple(dashboard to cached?.syncedAtUtc, mergedExams to mutations.size, paired != null)
    }

    val uiState: StateFlow<ReviewUiState> = combine(
        dataFlow,
        isBusy,
        statusMessage,
        errorMessage
    ) { data, busy, status, err ->
        val (dashPair, examPair, isPaired) = data
        ReviewUiState(
            dashboard = dashPair.first,
            mergedExamTargets = examPair.first,
            syncedAtUtc = dashPair.second,
            isPaired = isPaired,
            pendingExamMutationCount = examPair.second,
            isBusy = busy,
            statusMessage = status,
            errorMessage = err
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ReviewUiState())

    fun clearMessages() {
        statusMessage.value = null
        errorMessage.value = null
    }

    fun refreshFromDesktop() {
        viewModelScope.launch {
            isBusy.value = true
            val res = syncRepository.syncNow()
            if (res.ok) statusMessage.value = res.message else errorMessage.value = res.message
            isBusy.value = false
        }
    }

    fun startDeck(
        mode: String,
        limit: Int = 20,
        workspaceId: String? = null,
        leechesOnly: Boolean = false,
        onDeckReady: (SessionEntity) -> Unit
    ) {
        viewModelScope.launch {
            isBusy.value = true
            errorMessage.value = null
            syncRepository.pullReviewDeck(mode, limit, workspaceId, leechesOnly)
                .onSuccess { session -> onDeckReady(session) }
                .onFailure { err -> errorMessage.value = err.message ?: "Could not pull deck from Desktop." }
            isBusy.value = false
        }
    }

    fun upsertExamTarget(workspaceId: String, examName: String, targetDateUtc: String, dailyCap: Int) {
        viewModelScope.launch {
            syncRepository.upsertExamTarget(workspaceId, examName, targetDateUtc, dailyCap)
                .onSuccess { outcome ->
                    when {
                        outcome.rejectedMessage != null -> errorMessage.value = outcome.rejectedMessage
                        outcome.pushed -> statusMessage.value = "Exam target saved & synced."
                        else -> statusMessage.value = "Saved offline — will sync when connected to Desktop."
                    }
                }
                .onFailure { err ->
                    errorMessage.value = err.message ?: "Failed to save exam target."
                }
        }
    }

    fun deleteExamTarget(workspaceId: String) {
        viewModelScope.launch {
            syncRepository.deleteExamTarget(workspaceId)
                .onSuccess { outcome ->
                    when {
                        outcome.rejectedMessage != null -> errorMessage.value = outcome.rejectedMessage
                        outcome.pushed -> statusMessage.value = "Exam target deleted."
                        else -> statusMessage.value = "Deletion queued — will sync when connected."
                    }
                }
                .onFailure { err ->
                    errorMessage.value = err.message ?: "Failed to delete exam target."
                }
        }
    }
}
