package com.gymlog.app.ui.common

import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp

// The coach's answers are Markdown. This reads the same subset as the web page's md(): headings,
// lists, tables, quotes, rules and paragraphs; **bold** and `code` inside them.

sealed interface MdBlock {
    data class Heading(val level: Int, val text: String) : MdBlock
    data object Rule : MdBlock
    data class Table(val head: List<String>, val rows: List<List<String>>) : MdBlock
    data class Items(val ordered: Boolean, val items: List<String>) : MdBlock
    data class Quote(val lines: List<String>) : MdBlock
    data class Para(val lines: List<String>) : MdBlock
}

private val UL = Regex("^\\s*[-*+•]\\s+")
private val OL = Regex("^\\s*\\d+[.)]\\s+")
private val HD = Regex("^\\s*(#{1,6})\\s+(.+?)\\s*#*\\s*$")
private val HR = Regex("^\\s*([-*_])(\\s*\\1){2,}\\s*$")
private val ROW = Regex("^\\s*\\|.*\\|\\s*$")
private val SEP = Regex("^\\s*\\|?\\s*:?-{2,}:?\\s*(\\|\\s*:?-{2,}:?\\s*)*\\|?\\s*$")
private val QUOTE = Regex("^\\s*>\\s?")

private fun cells(l: String) = l.trim().removePrefix("|").removeSuffix("|").split("|").map { it.trim() }

/** [src] as blocks, the way the web page splits it (md). */
fun parseMarkdown(src: String): List<MdBlock> {
    val lines = src.replace(Regex("\r\n?"), "\n").split("\n")
    val out = mutableListOf<MdBlock>()
    var i = 0
    while (i < lines.size) {
        val l = lines[i]
        if (l.isBlank()) { i++; continue }
        val hd = HD.find(l)
        if (hd != null) {
            out += MdBlock.Heading(hd.groupValues[1].length, hd.groupValues[2])
            i++
            continue
        }
        if (HR.matches(l)) { out += MdBlock.Rule; i++; continue }
        if (ROW.matches(l) && i + 1 < lines.size && SEP.matches(lines[i + 1])) {
            val head = cells(l)
            i += 2
            val rows = mutableListOf<List<String>>()
            while (i < lines.size && ROW.matches(lines[i])) { rows += cells(lines[i]); i++ }
            out += MdBlock.Table(head, rows)
            continue
        }
        if (UL.containsMatchIn(l) || OL.containsMatchIn(l)) {
            val re = if (UL.containsMatchIn(l)) UL else OL
            val items = mutableListOf<String>()
            while (i < lines.size && re.containsMatchIn(lines[i])) {
                items += lines[i].replaceFirst(re, "")
                i++
                // Continuation lines, indented, belong to the item.
                while (i < lines.size && Regex("^\\s{2,}\\S").containsMatchIn(lines[i]) &&
                    !UL.containsMatchIn(lines[i]) && !OL.containsMatchIn(lines[i])
                ) {
                    items[items.lastIndex] = items.last() + " " + lines[i].trim()
                    i++
                }
            }
            out += MdBlock.Items(re === OL, items)
            continue
        }
        if (QUOTE.containsMatchIn(l)) {
            val q = mutableListOf<String>()
            while (i < lines.size && QUOTE.containsMatchIn(lines[i])) { q += lines[i].replaceFirst(QUOTE, ""); i++ }
            out += MdBlock.Quote(q)
            continue
        }
        val p = mutableListOf<String>()
        while (i < lines.size && lines[i].isNotBlank() && !HD.containsMatchIn(lines[i]) && !UL.containsMatchIn(lines[i]) &&
            !OL.containsMatchIn(lines[i]) && !ROW.matches(lines[i]) && !QUOTE.containsMatchIn(lines[i])
        ) { p += lines[i].trim(); i++ }
        if (p.isEmpty()) { p += lines[i].trim(); i++ }
        out += MdBlock.Para(p)
    }
    return out
}

/** **bold** and `code` inside a line; also the page's own <b> marks. */
fun inlineMarkdown(s: String): AnnotatedString = buildAnnotatedString {
    val re = Regex("\\*\\*([^*]+?)\\*\\*|`([^`]+)`|<b>(.*?)</b>")
    var at = 0
    for (m in re.findAll(s)) {
        append(s.substring(at, m.range.first))
        when {
            m.groupValues[1].isNotEmpty() -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.groupValues[1]) }
            m.groupValues[2].isNotEmpty() -> withStyle(SpanStyle(fontFamily = FontFamily.Monospace)) { append(m.groupValues[2]) }
            else -> withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(m.groupValues[3]) }
        }
        at = m.range.last + 1
    }
    append(s.substring(at))
}

@Composable
fun MarkdownText(src: String, modifier: Modifier = Modifier) {
    val body = MaterialTheme.typography.bodyMedium
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        for (b in parseMarkdown(src)) {
            when (b) {
                is MdBlock.Heading -> Text(
                    inlineMarkdown(b.text),
                    style = if (b.level <= 2) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
                MdBlock.Rule -> HorizontalDivider()
                is MdBlock.Items -> Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    b.items.forEachIndexed { n, item ->
                        Row {
                            Text(if (b.ordered) "${n + 1}." else "•", style = body, modifier = Modifier.width(22.dp))
                            Text(inlineMarkdown(item), style = body)
                        }
                    }
                }
                is MdBlock.Quote -> Text(
                    inlineMarkdown(b.lines.joinToString("\n")),
                    style = body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(start = 10.dp),
                )
                is MdBlock.Para -> Text(inlineMarkdown(b.lines.joinToString("\n")), style = body)
                is MdBlock.Table -> Column(Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant)) {
                    (listOf(b.head) + b.rows).forEachIndexed { r, row ->
                        Row(Modifier.fillMaxWidth()) {
                            b.head.indices.forEach { c ->
                                Text(
                                    inlineMarkdown(row.getOrElse(c) { "" }),
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = if (r == 0) FontWeight.Bold else null,
                                    modifier = Modifier.weight(1f).padding(4.dp),
                                )
                            }
                        }
                        if (r < b.rows.size) HorizontalDivider()
                    }
                }
            }
        }
    }
}
