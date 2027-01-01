package com.meloberry.android.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.meloberry.android.domain.model.ReaderScale
import com.meloberry.android.domain.model.ThemeMode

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
    val tableHideableBg: Color,
    val tableHideableText: Color,
    val calloutPearl: Color,
    val calloutPearlBg: Color,
    val calloutClinical: Color,
    val calloutClinicalBg: Color,
    val calloutWarning: Color,
    val calloutWarningBg: Color,
    val isDark: Boolean
) {
    val okSoft: Color get() = ok.copy(alpha = if (isDark) 0.18f else 0.12f)
    val okBorder: Color get() = ok.copy(alpha = if (isDark) 0.48f else 0.36f)
    val warnSoft: Color get() = warn.copy(alpha = if (isDark) 0.18f else 0.12f)
    val warnBorder: Color get() = warn.copy(alpha = if (isDark) 0.48f else 0.38f)
    val badSoft: Color get() = bad.copy(alpha = if (isDark) 0.18f else 0.11f)
    val badBorder: Color get() = bad.copy(alpha = if (isDark) 0.48f else 0.38f)
    val accentBorder: Color get() = lerp(border, accent, if (isDark) 0.45f else 0.38f)
    val primaryWashStart: Color get() = lerp(surface, accentSoft, if (isDark) 0.55f else 0.60f)
    val codeBlockBg: Color get() = if (isDark) lerp(surface, accentSoft, 0.45f) else accentSoft.copy(alpha = 0.72f)
}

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
    tableHideableBg = Color(0xFFEEF2FF),
    tableHideableText = Color(0xFF3730A3),
    calloutPearl = Color(0xFFB45309),
    calloutPearlBg = Color(0xFFFFFBEB),
    calloutClinical = Color(0xFF0369A1),
    calloutClinicalBg = Color(0xFFF0F9FF),
    calloutWarning = Color(0xFFDC2626),
    calloutWarningBg = Color(0xFFFEF2F2),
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
    tableHideableBg = Color(0xFFECFDF5),
    tableHideableText = Color(0xFF065F46),
    calloutPearl = Color(0xFFB45309),
    calloutPearlBg = Color(0xFFFFFBEB),
    calloutClinical = Color(0xFF0369A1),
    calloutClinicalBg = Color(0xFFF0F9FF),
    calloutWarning = Color(0xFFDC2626),
    calloutWarningBg = Color(0xFFFEF2F2),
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
    tableHideableBg = Color(0x386366F1),
    tableHideableText = Color(0xFFC7D2FE),
    calloutPearl = Color(0xFFFBBF24),
    calloutPearlBg = Color(0x1FF59E0B),
    calloutClinical = Color(0xFF38BDF8),
    calloutClinicalBg = Color(0x1F0EA5E9),
    calloutWarning = Color(0xFFF87171),
    calloutWarningBg = Color(0x21EF4444),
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
    tableHideableBg = Color(0xFFEEF2E6),
    tableHideableText = Color(0xFF3F6212),
    calloutPearl = Color(0xFFB45309),
    calloutPearlBg = Color(0xFFFEF7E0),
    calloutClinical = Color(0xFF0369A1),
    calloutClinicalBg = Color(0xFFEEF7FB),
    calloutWarning = Color(0xFFDC2626),
    calloutWarningBg = Color(0xFFFDF0ED),
    isDark = false
)

fun meloberryColorTokensFor(mode: ThemeMode, systemDark: Boolean): MeloberryColorTokens =
    when (mode) {
        ThemeMode.Berry -> BerryTokens
        ThemeMode.Light -> LightTokens
        ThemeMode.Dark -> DarkTokens
        ThemeMode.Paper -> PaperTokens
        ThemeMode.FollowSystem -> if (systemDark) DarkTokens else LightTokens
    }

val LocalMeloberryColors = staticCompositionLocalOf { BerryTokens }

private fun MeloberryColorTokens.toMaterialColorScheme(): ColorScheme =
    if (isDark) {
        darkColorScheme(
            primary = accent,
            onPrimary = Color.White,
            primaryContainer = accentSoft,
            onPrimaryContainer = accent,
            secondary = select,
            onSecondary = Color(0xFF0F172A),
            secondaryContainer = selectSoft,
            onSecondaryContainer = text,
            background = background,
            onBackground = text,
            surface = surface,
            onSurface = text,
            surfaceVariant = Color(0xFF202432),
            onSurfaceVariant = muted,
            surfaceTint = Color.Transparent,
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
            onPrimaryContainer = accent,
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
            surfaceTint = Color.Transparent,
            outline = border,
            outlineVariant = border,
            error = bad,
            onError = Color.White
        )
    }

@Composable
fun MeloberryTheme(
    mode: ThemeMode = ThemeMode.Berry,
    readerScale: ReaderScale = ReaderScale.Standard,
    content: @Composable () -> Unit
) {
    val systemDark = isSystemInDarkTheme()
    val tokens = meloberryColorTokensFor(mode, systemDark)
    CompositionLocalProvider(
        LocalMeloberryColors provides tokens,
        LocalMeloberryTextStyles provides MeloberryTextStyles(),
        LocalMeloberryReaderScale provides readerScale
    ) {
        MaterialTheme(
            colorScheme = tokens.toMaterialColorScheme(),
            typography = MeloberryTypography,
            shapes = MeloberryShapes,
            content = content
        )
    }
}
