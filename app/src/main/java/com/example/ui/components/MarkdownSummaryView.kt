package com.example.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.example.ui.theme.RecruitTapeTokens

private sealed interface MdBlock {
    data class Heading1(val text: String) : MdBlock
    data class Heading2(val text: String) : MdBlock
    data class Heading3(val text: String) : MdBlock
    data class Bullet(val text: String, val marker: String = "•") : MdBlock
    data class Paragraph(val text: String) : MdBlock
    data object Divider : MdBlock
}

/**
 * Crisp editorial Markdown renderer for Meetily-style section-wise meeting summaries.
 */
@Composable
fun MarkdownSummaryView(
    markdown: String,
    modifier: Modifier = Modifier
) {
    val blocks = remember(markdown) { parseMarkdownBlocks(markdown) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        blocks.forEachIndexed { idx, block ->
            when (block) {
                is MdBlock.Heading1 -> {
                    if (idx > 0) Spacer(Modifier.height(4.dp))
                    Text(
                        text = renderInlineMarkdown(block.text),
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                is MdBlock.Heading2 -> {
                    if (idx > 0) {
                        Spacer(Modifier.height(6.dp))
                        HorizontalDivider(thickness = 1.dp, color = RecruitTapeTokens.colors.hairline)
                        Spacer(Modifier.height(2.dp))
                    }
                    Text(
                        text = renderInlineMarkdown(block.text),
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = RecruitTapeTokens.colors.studioAccent
                    )
                }

                is MdBlock.Heading3 -> {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = renderInlineMarkdown(block.text),
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                is MdBlock.Bullet -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(start = 4.dp),
                        verticalAlignment = Alignment.Top
                    ) {
                        Text(
                            text = block.marker,
                            style = MaterialTheme.typography.bodyLarge.copy(fontWeight = FontWeight.Bold),
                            color = RecruitTapeTokens.colors.studioAccent
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = renderInlineMarkdown(block.text),
                            style = MaterialTheme.typography.bodyLarge,
                            color = MaterialTheme.colorScheme.onBackground,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                is MdBlock.Paragraph -> {
                    Text(
                        text = renderInlineMarkdown(block.text),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                }

                MdBlock.Divider -> {
                    HorizontalDivider(
                        thickness = 1.dp,
                        color = RecruitTapeTokens.colors.hairline,
                        modifier = Modifier.padding(vertical = 4.dp)
                    )
                }
            }
        }
    }
}

private fun parseMarkdownBlocks(markdown: String): List<MdBlock> {
    val result = mutableListOf<MdBlock>()
    val numberedRegex = Regex("^(\\d+\\.)\\s+(.*)$")
    for (rawLine in markdown.lines()) {
        val line = rawLine.trim()
        if (line.isEmpty()) continue
        when {
            line == "---" || line == "***" -> result.add(MdBlock.Divider)
            line.startsWith("### ") -> result.add(MdBlock.Heading3(line.removePrefix("### ").trim()))
            line.startsWith("## ") -> result.add(MdBlock.Heading2(line.removePrefix("## ").trim()))
            line.startsWith("# ") -> result.add(MdBlock.Heading1(line.removePrefix("# ").trim()))
            line.startsWith("- [ ] ") -> result.add(MdBlock.Bullet(line.removePrefix("- [ ] ").trim(), "☐"))
            line.startsWith("- [x] ") || line.startsWith("- [X] ") ->
                result.add(MdBlock.Bullet(line.substring(6).trim(), "☑"))
            line.startsWith("- ") || line.startsWith("* ") || line.startsWith("• ") ->
                result.add(MdBlock.Bullet(line.substring(2).trim(), "•"))
            numberedRegex.matches(line) -> {
                val match = numberedRegex.matchEntire(line)!!
                result.add(MdBlock.Bullet(match.groupValues[2].trim(), match.groupValues[1]))
            }
            else -> result.add(MdBlock.Paragraph(line))
        }
    }
    return result
}

private fun renderInlineMarkdown(text: String): AnnotatedString = buildAnnotatedString {
    var i = 0
    while (i < text.length) {
        if (i + 1 < text.length && text[i] == '*' && text[i + 1] == '*') {
            val end = text.indexOf("**", i + 2)
            if (end != -1) {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(text.substring(i + 2, end))
                }
                i = end + 2
                continue
            }
        }
        if (text[i] == '*' && (i + 1 >= text.length || text[i + 1] != '*')) {
            val end = text.indexOf('*', i + 1)
            if (end != -1 && end > i + 1) {
                withStyle(SpanStyle(fontStyle = FontStyle.Italic)) {
                    append(text.substring(i + 1, end))
                }
                i = end + 1
                continue
            }
        }
        append(text[i])
        i++
    }
}
