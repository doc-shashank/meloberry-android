package com.meloberry.android.data.mapper

import com.meloberry.android.data.db.PackageEntity
import com.meloberry.android.data.db.SessionEntity
import com.meloberry.android.data.db.StudyProgressEntity
import com.meloberry.android.domain.model.PackageOrigin
import com.meloberry.android.domain.model.StudyPackage
import com.meloberry.android.domain.model.StudyProgress
import com.meloberry.android.domain.model.StudySession

fun PackageEntity.toDomain(verifiedCoverImagePath: String? = null): StudyPackage = StudyPackage(
    packageId = packageId,
    kind = kind,
    title = title,
    description = description,
    origin = PackageOrigin.fromWireValue(source),
    desktopContentHash = desktopContentHash,
    extractedDirPath = extractedDirPath,
    coverImagePath = coverImagePath,
    verifiedCoverImagePath = verifiedCoverImagePath,
    sessionCount = sessionCount,
    articleCount = articleCount,
    questionCount = questionCount,
    isCompletedPendingSync = isCompletedPendingSync,
    importedAtUtc = importedAtUtc
)

fun SessionEntity.toDomain(): StudySession = StudySession(
    sessionKey = sessionKey,
    packageId = packageId,
    sessionId = sessionId,
    title = title,
    description = description,
    subject = subject,
    topic = topic,
    articleCount = articleCount,
    questionCount = questionCount,
    workspaceJsonPath = workspaceJsonPath,
    assetsRootPath = assetsRootPath,
    coverImagePath = coverImagePath
)

fun StudyProgressEntity.toDomain(): StudyProgress = StudyProgress(
    sessionKey = sessionKey,
    lastSlideIndex = lastSlideIndex,
    revealedStageIndex = revealedStageIndex,
    totalSlides = totalSlides,
    updatedAtUtc = updatedAtUtc
)
