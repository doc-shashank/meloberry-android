package com.meloberry.android.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.dp
import com.meloberry.android.ui.theme.LocalMeloberryColors
import com.meloberry.android.ui.theme.LocalMeloberryTextStyles
import com.meloberry.android.ui.theme.MeloberryShapeTokens

/**
 * Meloberry's iconic study card container (.mby-card) with a docked top-edge
 * uppercase type tab (.mby-type-tab) and optional right-edge status badge,
 * scaled comfortably for Android phones and tablets.
 */
@Composable
fun MbyStudyCard(
    typeLabel: String,
    modifier: Modifier = Modifier,
    trailingEdgeContent: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val tokens = LocalMeloberryColors.current
    val textStyles = LocalMeloberryTextStyles.current
    val shape = MeloberryShapeTokens.StudyCard

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(tokens.surface)
            .border(1.dp, tokens.border, shape)
    ) {
        // Top-edge bar with docked type tab
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            val borderColor = tokens.border
            Box(
                modifier = Modifier
                    .clip(MeloberryShapeTokens.TopEdgeTab)
                    .background(tokens.accentSoft)
                    .drawBehind {
                        val stroke = 1.dp.toPx()
                        // Left, bottom, right hairlines (open at top so it hangs seamlessly from the card edge)
                        drawLine(borderColor, Offset(stroke / 2f, 0f), Offset(stroke / 2f, size.height), stroke)
                        drawLine(borderColor, Offset(size.width - stroke / 2f, 0f), Offset(size.width - stroke / 2f, size.height), stroke)
                        drawLine(borderColor, Offset(0f, size.height - stroke / 2f), Offset(size.width, size.height - stroke / 2f), stroke)
                    }
                    .padding(horizontal = 12.dp, vertical = 5.dp)
            ) {
                Text(
                    text = typeLabel.uppercase(),
                    style = textStyles.microHeader,
                    color = tokens.accent
                )
            }

            if (trailingEdgeContent != null) {
                Box(modifier = Modifier.padding(top = 6.dp)) {
                    trailingEdgeContent()
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 18.dp, end = 18.dp, top = 14.dp, bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}
