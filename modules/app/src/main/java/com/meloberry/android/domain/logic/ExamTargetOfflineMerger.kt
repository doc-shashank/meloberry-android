package com.meloberry.android.domain.logic

import com.meloberry.android.domain.model.ExamMutationKind
import com.meloberry.android.domain.model.ExamTarget
import com.meloberry.android.domain.model.PendingExamMutation
import java.time.Instant

object ExamTargetOfflineMerger {
    fun applyPendingMutations(
        cachedExams: List<ExamTarget>,
        pendingMutations: List<PendingExamMutation>
    ): List<ExamTarget> {
        val byWorkspace = linkedMapOf<String, ExamTarget>()
        for (exam in cachedExams) {
            byWorkspace[exam.workspaceId] = exam
        }

        val ordered = pendingMutations.sortedBy { it.queuedAtUtc }
        for (mutation in ordered) {
            when (mutation.kind) {
                ExamMutationKind.DELETE -> byWorkspace.remove(mutation.workspaceId)
                ExamMutationKind.UPSERT -> {
                    val name = mutation.examName?.takeIf { it.isNotBlank() } ?: continue
                    val targetDate = mutation.targetDateUtc?.takeIf { it.isNotBlank() } ?: continue
                    val cap = (mutation.dailyCap ?: 40).coerceIn(1, 500)
                    byWorkspace[mutation.workspaceId] = ExamTarget(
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
