package com.meloberry.android.ui.specs.tier1

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.meloberry.android.data.model.ArticleBlockPackageDto
import com.meloberry.android.ui.richtext.MeloberryMarkdownText
import com.meloberry.android.ui.theme.LocalMeloberryColors

@Composable
fun TextBlockView(
    block: ArticleBlockPackageDto,
    modifier: Modifier = Modifier
) {
    val tokens = LocalMeloberryColors.current
    Surface(modifier = modifier.fillMaxWidth(), color = tokens.background) {
        MeloberryMarkdownText(
            markdown = block.textContent.orEmpty(),
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 2.dp)
        )
    }
}
