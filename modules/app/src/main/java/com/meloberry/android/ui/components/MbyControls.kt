package com.meloberry.android.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.MeloberryMotion
import com.meloberry.android.ui.theme.MeloberryShapeTokens

enum class MbyButtonVariant {
    Primary,
    SoftAccent,
    Secondary,
    Ghost,
    Ok,
    DangerGhost
}

/**
 * Crisp Meloberry-styled button replacing stock pill Material 3 buttons,
 * tuned for comfortable Android touch ergonomics (42dp default / 36dp compact).
 */
@Composable
fun MbyButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    variant: MbyButtonVariant = MbyButtonVariant.Primary,
    enabled: Boolean = true,
    compact: Boolean = false,
    contentPadding: PaddingValues = if (compact) {
        PaddingValues(horizontal = 12.dp, vertical = 6.dp)
    } else {
        PaddingValues(horizontal = 16.dp, vertical = 10.dp)
    },
    content: @Composable RowScope.() -> Unit
) {
    val tokens = LocalMeloberryColors.current
    val (bg, fg, border) = when (variant) {
        MbyButtonVariant.Primary -> Triple(tokens.accent, Color.White, tokens.accent)
        MbyButtonVariant.SoftAccent -> Triple(tokens.accentSoft, tokens.accent, tokens.accentBorder)
        MbyButtonVariant.Secondary -> Triple(tokens.surface, tokens.text, tokens.border)
        MbyButtonVariant.Ghost -> Triple(tokens.background, tokens.text, tokens.border)
        MbyButtonVariant.Ok -> Triple(tokens.ok, Color.White, tokens.ok)
        MbyButtonVariant.DangerGhost -> Triple(Color.Transparent, tokens.bad, tokens.badBorder)
    }
    val effectiveAlpha = if (enabled) 1f else 0.45f
    val minHeight = if (compact) 36.dp else 44.dp

    Surface(
        modifier = modifier
            .defaultMinSize(minHeight = minHeight)
            .clip(MeloberryShapeTokens.Control)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        shape = MeloberryShapeTokens.Control,
        color = bg.copy(alpha = bg.alpha * effectiveAlpha),
        border = BorderStroke(1.dp, border.copy(alpha = border.alpha * effectiveAlpha))
    ) {
        CompositionLocalProvider(LocalContentColor provides fg.copy(alpha = effectiveAlpha)) {
            Row(
                modifier = Modifier.padding(contentPadding),
                horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
                content = content
            )
        }
    }
}

enum class MbyPillTone {
    Neutral,
    Accent,
    Select,
    Ok,
    Warn,
    Bad
}

/**
 * Compact hairline-bordered pill matching Desktop's .pill / .mby-status-pill.
 */
@Composable
fun MbyPill(
    text: String,
    modifier: Modifier = Modifier,
    tone: MbyPillTone = MbyPillTone.Neutral,
    leadingIcon: (@Composable () -> Unit)? = null
) {
    val tokens = LocalMeloberryColors.current
    val (bg, fg, border) = when (tone) {
        MbyPillTone.Neutral -> Triple(tokens.background, tokens.muted, tokens.border)
        MbyPillTone.Accent -> Triple(tokens.accentSoft, tokens.accent, tokens.accentBorder)
        MbyPillTone.Select -> Triple(tokens.selectSoft, tokens.select, tokens.select.copy(alpha = 0.35f))
        MbyPillTone.Ok -> Triple(tokens.okSoft, tokens.ok, tokens.okBorder)
        MbyPillTone.Warn -> Triple(tokens.warnSoft, tokens.warn, tokens.warnBorder)
        MbyPillTone.Bad -> Triple(tokens.badSoft, tokens.bad, tokens.badBorder)
    }

    Surface(
        modifier = modifier,
        shape = MeloberryShapeTokens.Pill,
        color = bg,
        border = BorderStroke(1.dp, border)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            if (leadingIcon != null) {
                CompositionLocalProvider(LocalContentColor provides fg) {
                    leadingIcon()
                }
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Hairline segmented control mirroring Desktop's .segmented / .an-seg,
 * adapted with generous touch height (40dp) and optional horizontal scroll on narrow screens.
 */
@Composable
fun <T> MbySegmentedControl(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    labelFor: (T) -> String,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false
) {
    val tokens = LocalMeloberryColors.current
    val trackModifier = modifier
        .clip(MeloberryShapeTokens.SegmentedTrack)
        .background(tokens.surface)
        .border(1.dp, tokens.border, MeloberryShapeTokens.SegmentedTrack)
        .padding(3.dp)

    val rowModifier = if (fillWidth) {
        trackModifier.fillMaxWidth()
    } else {
        trackModifier.horizontalScroll(rememberScrollState())
    }

    Row(
        modifier = rowModifier,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            val bgColor by animateColorAsState(
                targetValue = if (isSelected) tokens.accent else Color.Transparent,
                animationSpec = MeloberryMotion.fastTween(),
                label = "seg_bg"
            )
            val textColor by animateColorAsState(
                targetValue = if (isSelected) Color.White else tokens.muted,
                animationSpec = MeloberryMotion.fastTween(),
                label = "seg_fg"
            )

            Box(
                modifier = (if (fillWidth) Modifier.weight(1f) else Modifier)
                    .defaultMinSize(minHeight = 34.dp)
                    .clip(MeloberryShapeTokens.SegmentedItem)
                    .background(bgColor)
                    .clickable(role = Role.Tab) { onSelect(option) }
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = labelFor(option),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    color = textColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

/**
 * Clean hairline-bordered Meloberry input field matching Desktop's .input / .mby-search-input
 * without oversized Material3 floating label chrome.
 */
@Composable
fun MbyTextField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    placeholder: String = "",
    label: String? = null,
    enabled: Boolean = true,
    singleLine: Boolean = true,
    leadingIcon: (@Composable () -> Unit)? = null,
    trailingIcon: (@Composable () -> Unit)? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default
) {
    val tokens = LocalMeloberryColors.current
    var isFocused by remember { mutableStateOf(false) }
    val borderColor by animateColorAsState(
        targetValue = if (isFocused) tokens.accent else tokens.border,
        animationSpec = MeloberryMotion.fastTween(),
        label = "field_border"
    )

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        if (!label.isNullOrBlank()) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = tokens.muted
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 44.dp)
                .clip(MeloberryShapeTokens.Control)
                .background(if (enabled) tokens.surface else tokens.background.copy(alpha = 0.7f))
                .border(
                    width = if (isFocused) 1.5.dp else 1.dp,
                    color = borderColor,
                    shape = MeloberryShapeTokens.Control
                )
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (leadingIcon != null) {
                CompositionLocalProvider(LocalContentColor provides tokens.muted) {
                    leadingIcon()
                }
            }

            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.CenterStart) {
                if (value.isEmpty() && placeholder.isNotEmpty()) {
                    Text(
                        text = placeholder,
                        style = MaterialTheme.typography.bodyMedium,
                        color = tokens.muted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                BasicTextField(
                    value = value,
                    onValueChange = onValueChange,
                    modifier = Modifier
                        .fillMaxWidth()
                        .onFocusChanged { isFocused = it.isFocused },
                    enabled = enabled,
                    singleLine = singleLine,
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = tokens.text),
                    cursorBrush = SolidColor(tokens.accent),
                    keyboardOptions = keyboardOptions,
                    keyboardActions = keyboardActions
                )
            }

            if (trailingIcon != null) {
                CompositionLocalProvider(LocalContentColor provides tokens.muted) {
                    trailingIcon()
                }
            }
        }
    }
}

/**
 * Flat 1dp hairline card matching Meloberry Desktop's .card and .home-action-btn.is-primary.
 */
@Composable
fun MbySurfaceCard(
    modifier: Modifier = Modifier,
    primaryWash: Boolean = false,
    accentBorder: Boolean = false,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalMeloberryColors.current
    val shape = MeloberryShapeTokens.Card
    val borderColor = if (primaryWash || accentBorder) tokens.accentBorder else tokens.border

    val bgModifier = if (primaryWash) {
        Modifier.background(
            brush = Brush.linearGradient(
                colors = listOf(tokens.primaryWashStart, tokens.surface)
            ),
            shape = shape
        )
    } else {
        Modifier.background(tokens.surface, shape)
    }

    val clickableModifier = if (onClick != null) {
        Modifier.clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }

    Column(
        modifier = modifier
            .clip(shape)
            .then(bgModifier)
            .border(1.dp, borderColor, shape)
            .then(clickableModifier)
            .padding(contentPadding),
        content = content
    )
}

/**
 * Slim hairline-framed progress bar matching Desktop's .progress-wrap / .an-bar-track.
 */
@Composable
fun MbyProgressBar(
    progress: Float,
    modifier: Modifier = Modifier,
    fillColor: Color = LocalMeloberryColors.current.accent,
    height: Dp = 7.dp
) {
    val tokens = LocalMeloberryColors.current
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(MeloberryShapeTokens.Pill)
            .background(tokens.background)
            .border(1.dp, tokens.border, MeloberryShapeTokens.Pill)
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped)
                    .height(height)
                    .clip(MeloberryShapeTokens.Pill)
                    .background(fillColor)
            )
        }
    }
}
