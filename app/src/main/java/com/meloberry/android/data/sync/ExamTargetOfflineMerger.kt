package com.meloberry.android.data.sync

import com.meloberry.android.data.db.ExamMutationAction
import com.meloberry.android.data.db.PendingExamMutationEntity
import java.time.Instant

object ExamTargetOfflineMerger {
    fun applyPendingMutations(
        cachedExams: List<ExamTargetDto>,
        pendingMutations: List<PendingExamMutationEntity>
    ): List<ExamTargetDto> {
        val byWorkspace = linkedMapOf<String, ExamTargetDto>()
        for (exam in cachedExams) {
            byWorkspace[exam.workspaceId] = exam
        }

        val ordered = pendingMutations.sortedBy { it.queuedAtUtc }
        for (mutation in ordered) {
            when (mutation.action.uppercase()) {
                ExamMutationAction.DELETE -> byWorkspace.remove(mutation.workspaceId)
                ExamMutationAction.UPSERT -> {
                    val name = mutation.examName?.takeIf { it.isNotBlank() } ?: continue
                    val targetDate = mutation.targetDateUtc?.takeIf { it.isNotBlank() } ?: continue
                    val cap = (mutation.dailyCap ?: 40).coerceIn(1, 500)
                    byWorkspace[mutation.workspaceId] = ExamTargetDto(
                        workspaceId = mutation.workspaceId,
                        examName = name,
                        targetDateUtc = targetDate,
                        dailyCap = cap,
                        updatedAtUtc = Instant.ofEpochMilli(mutation.queuedAtUtc).toString()
                    )
                }
            }
        }

        return byWorkspace.values.sortedBy { it.targetDateUtc }
    }
}
