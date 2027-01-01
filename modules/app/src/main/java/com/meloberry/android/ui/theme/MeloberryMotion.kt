package com.meloberry.android.ui.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween

/**
 * Motion curve and timing constants matching Meloberry Desktop's
 * signature deceleration curve: cubic-bezier(0.22, 1, 0.36, 1).
 */
object MeloberryMotion {
    val EaseOutExpo = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

    const val FAST_MS = 140
    const val STANDARD_MS = 200
    const val REVEAL_MS = 240
    const val FLIP_MS = 360

    fun <T> fastTween(): FiniteAnimationSpec<T> =
        tween(durationMillis = FAST_MS, easing = EaseOutExpo)

    fun <T> standardTween(): FiniteAnimationSpec<T> =
        tween(durationMillis = STANDARD_MS, easing = EaseOutExpo)

    fun <T> revealTween(): FiniteAnimationSpec<T> =
        tween(durationMillis = REVEAL_MS, easing = EaseOutExpo)
}
