package com.meloberry.android.ui.player

data class SlideTimerMetrics(
    val visitedCount: Int = 0,
    val activeTimeSpentMs: Long = 0L,
    val idlePausedMs: Long = 0L
)

/**
 * Tracks per-slide active study time, idle pause duration (after idleTimeoutMs without touch),
 * visit counts, and app lifecycle pauses (ON_PAUSE / ON_RESUME), mirroring Desktop player.js.
 */
class StudyTimerTracker(
    private val clockMs: () -> Long = { System.currentTimeMillis() },
    private val idleTimeoutMs: Long = 60_000L
) {
    private data class MutableMetrics(
        var visitedCount: Int = 0,
        var activeMs: Long = 0L,
        var idleMs: Long = 0L
    )

    private val metricsBySlide = mutableMapOf<Int, MutableMetrics>()
    private var currentSlideIndex: Int? = null
    private var lastFlushMs: Long = 0L
    private var lastInteractionMs: Long = 0L
    private var isPaused: Boolean = false
    private var isStopped: Boolean = false

    fun onSlideEntered(slideIndex: Int) {
        val now = clockMs()
        flushCurrent(now)
        currentSlideIndex = slideIndex
        isStopped = false
        val bucket = metricsBySlide.getOrPut(slideIndex) { MutableMetrics() }
        bucket.visitedCount++
        lastFlushMs = now
        lastInteractionMs = now
    }

    fun onUserInteraction() {
        val now = clockMs()
        if (isPaused || isStopped || currentSlideIndex == null) return
        flushCurrent(now)
        lastInteractionMs = now
    }

    fun onAppPaused() {
        if (isPaused || isStopped) return
        flushCurrent(clockMs())
        isPaused = true
    }

    fun onAppResumed() {
        if (!isPaused || isStopped) return
        val now = clockMs()
        isPaused = false
        lastFlushMs = now
        lastInteractionMs = now
    }

    fun stop() {
        if (isStopped) return
        flushCurrent(clockMs())
        isStopped = true
        currentSlideIndex = null
    }

    fun getMetrics(slideIndex: Int): SlideTimerMetrics {
        val activeNow = if (slideIndex == currentSlideIndex && !isPaused && !isStopped) {
            flushCurrent(clockMs())
            metricsBySlide[slideIndex]
        } else {
            metricsBySlide[slideIndex]
        }
        return if (activeNow == null) {
            SlideTimerMetrics()
        } else {
            SlideTimerMetrics(
                visitedCount = activeNow.visitedCount,
                activeTimeSpentMs = activeNow.activeMs,
                idlePausedMs = activeNow.idleMs
            )
        }
    }

    fun getAllMetrics(): Map<Int, SlideTimerMetrics> {
        if (!isPaused && !isStopped && currentSlideIndex != null) {
            flushCurrent(clockMs())
        }
        return metricsBySlide.mapValues { (_, m) ->
            SlideTimerMetrics(m.visitedCount, m.activeMs, m.idleMs)
        }
    }

    private fun flushCurrent(nowMs: Long) {
        val idx = currentSlideIndex ?: return
        if (isPaused || isStopped) {
            lastFlushMs = nowMs
            return
        }
        val elapsed = (nowMs - lastFlushMs).coerceAtLeast(0L)
        if (elapsed == 0L) return

        val bucket = metricsBySlide.getOrPut(idx) { MutableMetrics() }
        val idleCutoffMs = lastInteractionMs + idleTimeoutMs
        val activeDelta = when {
            lastFlushMs >= idleCutoffMs -> 0L
            nowMs <= idleCutoffMs -> elapsed
            else -> (idleCutoffMs - lastFlushMs).coerceAtLeast(0L)
        }
        val idleDelta = (elapsed - activeDelta).coerceAtLeast(0L)

        bucket.activeMs += activeDelta
        bucket.idleMs += idleDelta
        lastFlushMs = nowMs
    }
}
