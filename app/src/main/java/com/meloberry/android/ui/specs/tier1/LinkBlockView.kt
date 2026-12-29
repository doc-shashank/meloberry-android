package com.meloberry.android.ui.specs.tier1

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Link
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.ArticleLinkCardDto
import com.meloberry.android.domain.logic.LinkTargetResolver
import com.meloberry.android.domain.model.PlayableSlide
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors

@Composable
fun LinkBlockView(
    cards: List<ArticleLinkCardDto>,
    allSlides: List<PlayableSlide>,
    onJumpToSlide: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        cards.forEach { card ->
            val targetIdx = LinkTargetResolver.resolveSlideIndex(card, allSlides)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(enabled = targetIdx != null) {
                        targetIdx?.let(onJumpToSlide)
                    },
                shape = RoundedCornerShape(12.dp),
                colors = CardDefaults.cardColors(containerColor = tokens.surface),
                border = BorderStroke(1.dp, if (targetIdx != null) tokens.select.copy(alpha = 0.5f) else tokens.border)
            ) {
                Row(
                    modifier = Modifier.padding(12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.Link,
                        contentDescription = null,
                        tint = if (targetIdx != null) tokens.select else tokens.muted,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = card.title.ifBlank { card.id },
                            style = MaterialTheme.typography.titleMedium,
                            color = tokens.text
                        )
                        if (card.text.isNotBlank()) {
                            MeloberryMarkdownText(
                                markdown = card.text,
                                textColor = tokens.muted,
                                baseStyle = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }
                    if (targetIdx != null) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Jump to slide ${targetIdx + 1}",
                            tint = tokens.select
                        )
                    } else {
                        Surface(color = tokens.background, shape = RoundedCornerShape(999.dp)) {
                            Text(
                                text = "External",
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                style = MaterialTheme.typography.labelMedium,
                                color = tokens.muted
                            )
                        }
                    }
                }
            }
        }
    }
}
