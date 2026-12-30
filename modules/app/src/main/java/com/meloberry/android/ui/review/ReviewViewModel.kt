package com.meloberry.android.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.meloberry.android.domain.model.ExamMutationOutcome
import com.meloberry.android.domain.model.SyncOutcome
import com.meloberry.android.domain.repository.LanSyncRepository
import com.meloberry.android.domain.usecase.ObserveReviewDashboardUseCase
import com.meloberry.android.ui.common.UserMessage
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ReviewViewModel @Inject constructor(
    observeReviewDashboardUseCase: ObserveReviewDashboardUseCase,
    private val lanSyncRepository: LanSyncRepository
) : ViewModel() {

    private val isBusy = MutableStateFlow(false)
    private val pendingLaunchSessionKey = MutableStateFlow<String?>(null)
    private val userMessages = MutableStateFlow<List<UserMessage>>(emptyList())

    val uiState: StateFlow<ReviewUiState> = combine(
        observeReviewDashboardUseCase(),
        isBusy,
        pendingLaunchSessionKey,
        userMessages
    ) { snapshot, busy, launchKey, messages ->
        ReviewUiState(
            dashboard = snapshot.dashboard,
            mergedExamTargets = snapshot.dashboard?.examTargets.orEmpty(),
            syncedAtUtc = snapshot.lastSyncedAtUtc,
            isPaired = snapshot.pairedDesktop != null,
            pendingExamMutationCount = snapshot.pendingExamMutationCount,
            isBusy = busy,
            pendingLaunchSessionKey = launchKey,
            userMessages = messages
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = ReviewUiState()
    )

    fun onMessageShown(messageId: Long) {
        userMessages.update { list -> list.filterNot { it.id == messageId } }
    }

    fun onDeckLaunchHandled() {
        pendingLaunchSessionKey.value = null
    }

    fun refreshFromDesktop() {
        if (isBusy.value) return
        viewModelScope.launch {
            isBusy.value = true
            when (val res = lanSyncRepository.syncNow()) {
                is SyncOutcome.Success -> enqueueMessage(
                    UserMessage.info(
                        "Synced · ${res.telemetryUploaded} report(s), ${res.refreshedPinnedSessions} updated, ${res.examsSynced} exam change(s)."
                    )
                )
                is SyncOutcome.NotPaired -> enqueueMessage(UserMessage.error("No Desktop paired yet."))
                is SyncOutcome.Revoked -> enqueueMessage(UserMessage.error(res.message))
                is SyncOutcome.OfflineOrFailed -> enqueueMessage(UserMessage.error(res.message))
            }
            isBusy.value = false
        }
    }

    fun startDeck(
        mode: String,
        limit: Int = 20,
        workspaceId: String? = null,
        leechesOnly: Boolean = false
    ) {
        if (isBusy.value) return
        viewModelScope.launch {
            isBusy.value = true
            lanSyncRepository.pullReviewDeck(mode, limit, workspaceId, leechesOnly)
                .onSuccess { session ->
                    pendingLaunchSessionKey.value = session.sessionKey
                }
                .onFailure { err ->
                    enqueueMessage(UserMessage.error(err.message ?: "Could not pull deck from Desktop."))
                }
            isBusy.value = false
        }
    }

    fun upsertExamTarget(
        workspaceId: String,
        examName: String,
        targetDateUtc: String,
        dailyCap: Int
    ) {
        viewModelScope.launch {
            when (val outcome = lanSyncRepository.upsertExamTarget(workspaceId, examName, targetDateUtc, dailyCap)) {
                is ExamMutationOutcome.Synced -> enqueueMessage(UserMessage.info("Exam target saved & synced."))
                is ExamMutationOutcome.QueuedOffline -> enqueueMessage(
                    UserMessage.info("Saved offline — will sync when connected to Desktop.")
                )
                is ExamMutationOutcome.Rejected -> enqueueMessage(UserMessage.error(outcome.message))
                is ExamMutationOutcome.Revoked -> enqueueMessage(UserMessage.error(outcome.message))
            }
        }
    }

    fun deleteExamTarget(workspaceId: String) {
        viewModelScope.launch {
            when (val outcome = lanSyncRepository.deleteExamTarget(workspaceId)) {
                is ExamMutationOutcome.Synced -> enqueueMessage(UserMessage.info("Exam target deleted."))
                is ExamMutationOutcome.QueuedOffline -> enqueueMessage(
                    UserMessage.info("Deletion queued — will sync when connected.")
                )
                is ExamMutationOutcome.Rejected -> enqueueMessage(UserMessage.error(outcome.message))
                is ExamMutationOutcome.Revoked -> enqueueMessage(UserMessage.error(outcome.message))
            }
        }
    }

    private fun enqueueMessage(message: UserMessage) {
        userMessages.update { it + message }
    }
}
