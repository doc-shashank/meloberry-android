package com.meloberry.android.ui.theme

import androidx.compose.ui.graphics.Color
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MeloberryThemeTokensTest {

    @Test
    fun allFourDesktopThemesAndFollowSystemExistWithExactTokens() {
        val modes = MeloberryThemeMode.entries.map { it.name }.toSet()
        assertTrue(modes.containsAll(setOf("Berry", "Light", "Dark", "Paper", "FollowSystem")))

        val berry = meloberryColorTokensFor(MeloberryThemeMode.Berry, systemDark = false)
        assertEquals(Color(0xFFFDF6F9), berry.background)
        assertEquals(Color(0xFFFFFFFF), berry.surface)
        assertEquals(Color(0xFFB8295B), berry.accent)
        assertEquals(Color(0xFF2563EB), berry.select)

        val light = meloberryColorTokensFor(MeloberryThemeMode.Light, systemDark = false)
        assertEquals(Color(0xFFF6F8FA), light.background)
        assertEquals(Color(0xFFFFFFFF), light.surface)
        assertEquals(Color(0xFF2563EB), light.accent)
        assertEquals(Color(0xFF7C3AED), light.select)

        val dark = meloberryColorTokensFor(MeloberryThemeMode.Dark, systemDark = false)
        assertEquals(Color(0xFF0F1117), dark.background)
        assertEquals(Color(0xFF181B24), dark.surface)
        assertEquals(Color(0xFFF43F5E), dark.accent)
        assertEquals(Color(0xFF38BDF8), dark.select)

        val paper = meloberryColorTokensFor(MeloberryThemeMode.Paper, systemDark = false)
        assertEquals(Color(0xFFF7F3E9), paper.background)
        assertEquals(Color(0xFFFFFDF8), paper.surface)
        assertEquals(Color(0xFF9A3412), paper.accent)
        assertEquals(Color(0xFF1D4ED8), paper.select)

        // Semantic status tokens consistent across themes
        assertEquals(Color(0xFF198754), berry.ok)
        assertEquals(Color(0xFFD97706), berry.warn)
        assertEquals(Color(0xFFDC3545), berry.bad)

        // FollowSystem resolves to Dark when systemDark=true and Light when systemDark=false
        assertEquals(dark.background, meloberryColorTokensFor(MeloberryThemeMode.FollowSystem, systemDark = true).background)
        assertEquals(light.background, meloberryColorTokensFor(MeloberryThemeMode.FollowSystem, systemDark = false).background)
    }
}
