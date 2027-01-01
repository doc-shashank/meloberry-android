package com.meloberry.android.ui.theme

import androidx.compose.ui.graphics.Color
import com.meloberry.android.domain.model.ReaderScale
import com.meloberry.android.domain.model.ThemeMode
import com.meloberry.android.ui.library.HomeGreeting
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MeloberryThemeTokensTest {

    @Test
    fun allFourDesktopThemesAndFollowSystemExistWithExactTokens() {
        val modes = ThemeMode.entries.map { it.name }.toSet()
        assertTrue(modes.containsAll(setOf("Berry", "Light", "Dark", "Paper", "FollowSystem")))

        val berry = meloberryColorTokensFor(ThemeMode.Berry, systemDark = false)
        assertEquals(Color(0xFFFDF6F9), berry.background)
        assertEquals(Color(0xFFFFFFFF), berry.surface)
        assertEquals(Color(0xFFB8295B), berry.accent)
        assertEquals(Color(0xFF2563EB), berry.select)

        val light = meloberryColorTokensFor(ThemeMode.Light, systemDark = false)
        assertEquals(Color(0xFFF6F8FA), light.background)
        assertEquals(Color(0xFFFFFFFF), light.surface)
        assertEquals(Color(0xFF2563EB), light.accent)
        assertEquals(Color(0xFF7C3AED), light.select)

        val dark = meloberryColorTokensFor(ThemeMode.Dark, systemDark = false)
        assertEquals(Color(0xFF0F1117), dark.background)
        assertEquals(Color(0xFF181B24), dark.surface)
        assertEquals(Color(0xFFF43F5E), dark.accent)
        assertEquals(Color(0xFF38BDF8), dark.select)

        val paper = meloberryColorTokensFor(ThemeMode.Paper, systemDark = false)
        assertEquals(Color(0xFFF7F3E9), paper.background)
        assertEquals(Color(0xFFFFFDF8), paper.surface)
        assertEquals(Color(0xFF9A3412), paper.accent)
        assertEquals(Color(0xFF1D4ED8), paper.select)

        // Semantic status tokens consistent across themes
        assertEquals(Color(0xFF198754), berry.ok)
        assertEquals(Color(0xFFD97706), berry.warn)
        assertEquals(Color(0xFFDC3545), berry.bad)

        // FollowSystem resolves to Dark when systemDark=true and Light when systemDark=false
        assertEquals(dark.background, meloberryColorTokensFor(ThemeMode.FollowSystem, systemDark = true).background)
        assertEquals(light.background, meloberryColorTokensFor(ThemeMode.FollowSystem, systemDark = false).background)

        // Derived semantic tokens & callout/table tokens stay distinct from base surface
        assertNotEquals(berry.surface, berry.primaryWashStart)
        assertNotEquals(dark.surface, dark.codeBlockBg)
        assertEquals(Color(0xFFB45309), berry.calloutPearl)
        assertEquals(Color(0xFF0369A1), berry.calloutClinical)
        assertEquals(Color(0xFFDC2626), berry.calloutWarning)
    }

    @Test
    fun homeGreetingMatchesDesktopTimeWindows() {
        assertEquals("Good morning!", HomeGreeting.greetingForHour(5))
        assertEquals("Good morning!", HomeGreeting.greetingForHour(11))
        assertEquals("Good afternoon!", HomeGreeting.greetingForHour(12))
        assertEquals("Good afternoon!", HomeGreeting.greetingForHour(16))
        assertEquals("Good evening!", HomeGreeting.greetingForHour(17))
        assertEquals("Good evening!", HomeGreeting.greetingForHour(21))
        assertEquals("A night's work?", HomeGreeting.greetingForHour(22))
        assertEquals("A night's work?", HomeGreeting.greetingForHour(2))
        assertTrue(HomeGreeting.promptForIndex(0).isNotBlank())
        assertEquals(HomeGreeting.promptForIndex(0), HomeGreeting.promptForIndex(4))
        assertEquals(HomeGreeting.promptForIndex(1), HomeGreeting.promptForIndex(-3))
    }

    @Test
    fun readerScaleCoversAllFourDesktopZoomSteps() {
        assertEquals(listOf("90%", "100%", "115%", "130%"), ReaderScale.entries.map { it.label })
        assertEquals(1.0f, ReaderScale.Standard.factor, 0.0001f)
    }
}
