package com.meloberry.android.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.meloberry.android.domain.model.ReaderScale
import com.meloberry.android.domain.model.ThemeMode
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles
import com.meloberry.android.ui.theme.MeloberryShapeTokens
import com.meloberry.android.ui.theme.meloberryColorTokensFor

private val SwatchThemes = listOf(
    ThemeMode.Berry,
    ThemeMode.Light,
    ThemeMode.Dark,
    ThemeMode.Paper
)

/**
 * 4-column visual swatch selector mirroring Desktop's .mby-theme-swatches,
 * paired with a clean Follow System toggle row.
 */
@Composable
fun MbyThemeSwatchStrip(
    themeMode: ThemeMode,
    onSelectTheme: (ThemeMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SwatchThemes.forEach { mode ->
                val preview = meloberryColorTokensFor(mode, systemDark = mode == ThemeMode.Dark)
                val selected = themeMode == mode
                Surface(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(role = Role.RadioButton) { onSelectTheme(mode) },
                    shape = RoundedCornerShape(10.dp),
                    color = if (selected) tokens.accentSoft else tokens.background,
                    border = BorderStroke(
                        width = if (selected) 1.5.dp else 1.dp,
                        color = if (selected) tokens.accent else tokens.border
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(vertical = 10.dp, horizontal = 4.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(22.dp)
                                .clip(CircleShape)
                                .background(preview.background)
                                .border(1.dp, preview.border, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(10.dp)
                                    .clip(CircleShape)
                                    .background(preview.accent)
                            )
                        }
                        Text(
                            text = mode.displayName,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
                            color = if (selected) tokens.accent else tokens.text,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        // Follow System option
        val followingSystem = themeMode == ThemeMode.FollowSystem
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable {
                    onSelectTheme(if (followingSystem) ThemeMode.Berry else ThemeMode.FollowSystem)
                },
            shape = RoundedCornerShape(10.dp),
            color = if (followingSystem) tokens.accentSoft else tokens.background,
            border = BorderStroke(1.dp, if (followingSystem) tokens.accent else tokens.border)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Follow System Theme",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = tokens.text
                    )
                    Text(
                        text = "Automatically switches between Light and Dark",
                        style = MaterialTheme.typography.bodySmall,
                        color = tokens.muted
                    )
                }
                Switch(
                    checked = followingSystem,
                    onCheckedChange = { checked ->
                        onSelectTheme(if (checked) ThemeMode.FollowSystem else ThemeMode.Berry)
                    },
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = Color.White,
                        checkedTrackColor = tokens.accent,
                        uncheckedThumbColor = tokens.muted,
                        uncheckedTrackColor = tokens.surface,
                        uncheckedBorderColor = tokens.border
                    )
                )
            }
        }
    }
}

/**
 * Android-ergonomic bottom sheet combining Meloberry's Theme Swatches,
 * Reading Scale control, and optional tablet Reading Width toggle.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MbyAppearanceSheet(
    themeMode: ThemeMode,
    readerScale: ReaderScale,
    onSelectTheme: (ThemeMode) -> Unit,
    onSelectReaderScale: (ReaderScale) -> Unit,
    onDismiss: () -> Unit,
    showWideToggle: Boolean = false,
    wideReading: Boolean = false,
    onToggleWideReading: ((Boolean) -> Unit)? = null
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = tokens.surface,
        contentColor = tokens.text,
        shape = MeloberryShapeTokens.Sheet
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Appearance & Reading",
                    style = MaterialTheme.typography.titleLarge,
                    color = tokens.text
                )
                Text(
                    text = "Customize theme palette and study text size",
                    style = MaterialTheme.typography.bodySmall,
                    color = tokens.muted
                )
            }

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "THEME",
                    style = textStyles.microHeader,
                    color = tokens.muted
                )
                MbyThemeSwatchStrip(
                    themeMode = themeMode,
                    onSelectTheme = onSelectTheme
                )
            }

            HorizontalDivider(thickness = 1.dp, color = tokens.border)

            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "TEXT SIZE",
                    style = textStyles.microHeader,
                    color = tokens.muted
                )
                MbySegmentedControl(
                    options = ReaderScale.entries,
                    selected = readerScale,
                    onSelect = onSelectReaderScale,
                    labelFor = { it.label },
                    fillWidth = true
                )
            }

            if (showWideToggle && onToggleWideReading != null) {
                HorizontalDivider(thickness = 1.dp, color = tokens.border)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "READING WIDTH",
                        style = textStyles.microHeader,
                        color = tokens.muted
                    )
                    MbySegmentedControl(
                        options = listOf(false, true),
                        selected = wideReading,
                        onSelect = onToggleWideReading,
                        labelFor = { if (it) "Wide" else "Focused" },
                        fillWidth = true
                    )
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
        }
    }
}
