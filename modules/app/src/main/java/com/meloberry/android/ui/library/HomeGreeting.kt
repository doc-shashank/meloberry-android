package com.meloberry.android.ui.library

import java.time.LocalTime

/**
 * Time-aware greeting and rotating prompt matching Meloberry Desktop's `home-view.js`.
 */
object HomeGreeting {
    val subPrompts: List<String> = listOf(
        "How has been your day?",
        "What's on your mind?",
        "What do you want to learn?",
        "Why not start now!"
    )

    fun greetingForHour(hour24: Int): String = when {
        hour24 in 5..11 -> "Good morning!"
        hour24 in 12..16 -> "Good afternoon!"
        hour24 in 17..21 -> "Good evening!"
        else -> "A night's work?"
    }

    fun currentGreeting(): String = greetingForHour(LocalTime.now().hour)

    fun promptForIndex(index: Int): String =
        subPrompts[Math.floorMod(index, subPrompts.size)]
}
