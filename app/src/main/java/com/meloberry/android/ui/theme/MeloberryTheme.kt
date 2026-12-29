package com.meloberry.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

enum class MeloberryThemeMode(val displayName: String) {
    Berry("Berry"),
    Light("Light"),
    Dark("Dark"),
    Paper("Paper"),
    FollowSystem("Follow System")
}

@Immutable
data class MeloberryColorTokens(
    val background: Color,
    val surface: Color,
    val text: Color,
    val muted: Color,
    val accent: Color,
    val accentSoft: Color,
    val select: Color,
    val selectSoft: Color,
    val border: Color,
    val ok: Color,
    val warn: Color,
    val bad: Color,
    val isDark: Boolean
)

private val SemanticOk = Color(0xFF198754)
private val SemanticWarn = Color(0xFFD97706)
private val SemanticBad = Color(0xFFDC3545)

private val BerryTokens = MeloberryColorTokens(
    background = Color(0xFFFDF6F9),
    surface = Color(0xFFFFFFFF),
    text = Color(0xFF1F1722),
    muted = Color(0xFF6C5B70),
    accent = Color(0xFFB8295B),
    accentSoft = Color(0xFFFCE8EF),
    select = Color(0xFF2563EB),
    selectSoft = Color(0xFFE0E7FF),
    border = Color(0xFFECD7E0),
    ok = SemanticOk,
    warn = SemanticWarn,
    bad = SemanticBad,
    isDark = false
)

private val LightTokens = MeloberryColorTokens(
    background = Color(0xFFF6F8FA),
    surface = Color(0xFFFFFFFF),
    text = Color(0xFF0F172A),
    muted = Color(0xFF475569),
    accent = Color(0xFF2563EB),
    accentSoft = Color(0xFFDBEAFE),
    select = Color(0xFF7C3AED),
    selectSoft = Color(0xFFEDE9FE),
    border = Color(0xFFE2E8F0),
    ok = SemanticOk,
    warn = SemanticWarn,
    bad = SemanticBad,
    isDark = false
)

private val DarkTokens = MeloberryColorTokens(
    background = Color(0xFF0F1117),
    surface = Color(0xFF181B24),
    text = Color(0xFFF1F5F9),
    muted = Color(0xFF94A3B8),
    accent = Color(0xFFF43F5E),
    accentSoft = Color(0xFF311520),
    select = Color(0xFF38BDF8),
    selectSoft = Color(0x2938BDF8),
    border = Color(0xFF2A2F3D),
    ok = SemanticOk,
    warn = SemanticWarn,
    bad = SemanticBad,
    isDark = true
)

private val PaperTokens = MeloberryColorTokens(
    background = Color(0xFFF7F3E9),
    surface = Color(0xFFFFFDF8),
    text = Color(0xFF2C241B),
    muted = Color(0xFF6F6254),
    accent = Color(0xFF9A3412),
    accentSoft = Color(0xFFFFEDD5),
    select = Color(0xFF1D4ED8),
    selectSoft = Color(0xFFE0E7FF),
    border = Color(0xFFE7DCC8),
    ok = SemanticOk,
    warn = SemanticWarn,
    bad = SemanticBad,
    isDark = false
)

fun meloberryColorTokensFor(mode: MeloberryThemeMode, systemDark: Boolean): MeloberryColorTokens =
    when (mode) {
        MeloberryThemeMode.Berry -> BerryTokens
        MeloberryThemeMode.Light -> LightTokens
        MeloberryThemeMode.Dark -> DarkTokens
        MeloberryThemeMode.Paper -> PaperTokens
        MeloberryThemeMode.FollowSystem -> if (systemDark) DarkTokens else LightTokens
    }

val LocalMeloberryColors = staticCompositionLocalOf { BerryTokens }

private fun MeloberryColorTokens.toMaterialColorScheme(): ColorScheme =
    if (isDark) {
        darkColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accentSoft,
            onPrimaryContainer = text,
            secondary = select,
            onSecondary = Color(0xFF0F172A),
            secondaryContainer = selectSoft,
            onSecondaryContainer = text,
            background = background,
            onBackground = text,
            surface = surface,
            onSurface = text,
            surfaceVariant = Color(0xFF222634),
            onSurfaceVariant = muted,
            outline = border,
            outlineVariant = border,
            error = bad,
            onError = Color.White
        )
    } else {
        lightColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accentSoft,
            onPrimaryContainer = text,
            secondary = select,
            onSecondary = Color.White,
            secondaryContainer = selectSoft,
            onSecondaryContainer = text,
            background = background,
            onBackground = text,
            surface = surface,
            onSurface = text,
            surfaceVariant = background,
            onSurfaceVariant = muted,
            outline = border,
            outlineVariant = border,
            error = bad,
            onError = Color.White
        )
    }

private val MeloberryTypography = Typography(
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 24.sp,
        lineHeight = 30.sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 19.sp,
        lineHeight = 26.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.5.sp,
        lineHeight = 19.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Medium,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun MeloberryTheme(
    mode: MeloberryThemeMode = MeloberryThemeMode.Berry,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val tokens = meloberryColorTokensFor(mode, systemDark)
    CompositionLocalProvider(LocalMeloberryColors provides tokens) {
        MaterialTheme(
            colorScheme = tokens.toMaterialColorScheme(),
            typography = MeloberryTypography,
            content = content
        )
    }
}
