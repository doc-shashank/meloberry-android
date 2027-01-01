package com.meloberry.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.meloberry.android.ui.theme.LocalMeloberryColors

/**
 * Signature solid-accent rounded square "M" emblem matching Desktop's .brand-logo / .mby-brand-mark.
 */
@Composable
fun MbyBrandMark(
    modifier: Modifier = Modifier,
    size: Dp = 28.dp,
    cornerRadius: Dp = 8.dp
) {
    val tokens = LocalMeloberryColors.current
    Box(
        modifier = modifier
            .size(size)
            .clip(RoundedCornerShape(cornerRadius))
            .background(tokens.accent),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "M",
            color = Color.White,
            fontWeight = FontWeight.Black,
            fontSize = (size.value * 0.54f).sp,
            lineHeight = (size.value * 0.54f).sp
        )
    }
}

/**
 * Crisp 1dp-bordered square icon action button matching Desktop's .tb-btn / .mby-icon-btn,
 * wrapped in an Android-ergonomic 44dp hit zone.
 */
@Composable
fun MbyIconActionButton(
    painter: Painter,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    active: Boolean = false,
    enabled: Boolean = true,
    tint: Color? = null
) {
    val tokens = LocalMeloberryColors.current
    val bgColor = when {
        active -> tokens.accentSoft
        else -> tokens.background
    }
    val borderColor = when {
        active -> tokens.accent
        else -> tokens.border
    }
    val iconTint = tint ?: if (active) tokens.accent else tokens.text

    Box(
        modifier = modifier
            .size(44.dp)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            modifier = Modifier.size(36.dp),
            shape = RoundedCornerShape(9.dp),
            color = if (enabled) bgColor else bgColor.copy(alpha = 0.5f),
            border = BorderStroke(1.dp, if (enabled) borderColor else borderColor.copy(alpha = 0.5f))
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    painter = painter,
                    contentDescription = contentDescription,
                    tint = if (enabled) iconTint else iconTint.copy(alpha = 0.4f),
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

/**
 * Flat hairline-framed top bar echoing Desktop's 50-54px chrome while adapting cleanly
 * to Android status-bar insets and touch spacing.
 */
@Composable
fun MbyTopBar(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    showBrandMark: Boolean = false,
    navigationIcon: (@Composable () -> Unit)? = null,
    titleContent: (@Composable () -> Unit)? = null,
    bottomProgressFraction: Float? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    val tokens = LocalMeloberryColors.current
    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(tokens.surface)
            .windowInsetsPadding(WindowInsets.statusBars)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(56.dp)
                .padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (navigationIcon != null) {
                navigationIcon()
            } else if (showBrandMark) {
                MbyBrandMark(size = 28.dp, cornerRadius = 8.dp)
            }

            Box(modifier = Modifier.weight(1f)) {
                if (titleContent != null) {
                    titleContent()
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                        Text(
                            text = title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = tokens.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.muted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                content = actions
            )
        }

        if (bottomProgressFraction != null) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(2.dp)
                    .background(tokens.border)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(bottomProgressFraction.coerceIn(0f, 1f))
                        .height(2.dp)
                        .background(tokens.accent)
                )
            }
        } else {
            HorizontalDivider(thickness = 1.dp, color = tokens.border)
        }
    }
}
