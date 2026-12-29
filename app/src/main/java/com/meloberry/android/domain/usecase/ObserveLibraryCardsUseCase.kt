package com.meloberry.android.domain.usecase

import com.meloberry.android.di.DefaultDispatcher
import com.meloberry.android.domain.model.LibraryFilter
import com.meloberry.android.domain.model.LibraryPackageCard
import com.meloberry.android.domain.model.PackageOrigin
import com.meloberry.android.domain.repository.PackageRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import javax.inject.Inject

class ObserveLibraryCardsUseCase @Inject constructor(
    private val packageRepository: PackageRepository,
    @DefaultDispatcher private val defaultDispatcher: CoroutineDispatcher
) {
    operator fun invoke(
        queryFlow: Flow<String>,
        filterFlow: Flow<LibraryFilter>
    ): Flow<List<LibraryPackageCard>> = combine(
        packageRepository.observePackages(),
        packageRepository.observeSessions(),
        packageRepository.observeProgress(),
        queryFlow,
        filterFlow
    ) { packages, sessions, progressList, query, filter ->
        val sessionsByPkg = sessions.groupBy { it.packageId }
        val progressByKey = progressList.associateBy { it.sessionKey }
        val normalizedQuery = query.trim().lowercase()

        packages.mapNotNull { pkg ->
            val matchesFilter = when (filter) {
                LibraryFilter.ALL -> true
                LibraryFilter.PINNED -> pkg.origin == PackageOrigin.LAN_PINNED
                LibraryFilter.LOCAL -> pkg.origin == PackageOrigin.LOCAL_IMPORT
                LibraryFilter.DECKS ->
                    pkg.origin == PackageOrigin.REVIEW_DECK || pkg.origin == PackageOrigin.CRAM_DECK
            }
            if (!matchesFilter) return@mapNotNull null

            val pkgSessions = sessionsByPkg[pkg.packageId].orEmpty()
            if (normalizedQuery.isNotEmpty()) {
                val haystack = buildString {
                    append(pkg.title).append(' ')
                    append(pkg.description).append(' ')
                    pkgSessions.forEach { s ->
                        append(s.title).append(' ')
                        append(s.subject).append(' ')
                        append(s.topic).append(' ')
                    }
                }.lowercase()
                if (!haystack.contains(normalizedQuery)) return@mapNotNull null
            }

            val totalSlides = pkgSessions.sumOf { s ->
                progressByKey[s.sessionKey]?.totalSlides?.takeIf { it > 0 }
                    ?: (s.articleCount + s.questionCount).coerceAtLeast(1)
            }.coerceAtLeast(1)
            val viewedSlides = pkgSessions.sumOf { s ->
                val p = progressByKey[s.sessionKey]
                if (p == null || p.totalSlides == 0) 0 else (p.lastSlideIndex + 1).coerceAtMost(p.totalSlides)
            }
            val fraction = (viewedSlides.toFloat() / totalSlides.toFloat()).coerceIn(0f, 1f)

            LibraryPackageCard(
                pkg = pkg,
                sessions = pkgSessions,
                progressFraction = fraction
            )
        }
    }.flowOn(defaultDispatcher)
}
