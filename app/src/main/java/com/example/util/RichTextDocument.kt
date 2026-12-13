package com.example.util

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.sp

enum class HeadingLevel(val label: String, val scale: Float, val pdfPt: Float) {
    BODY("Body", 1.0f, 12f),
    H1("H1", 1.65f, 22f),
    H2("H2", 1.35f, 17f),
    H3("H3", 1.15f, 14f)
}

enum class ListStyle(val label: String) {
    NONE("None"),
    BULLET("Bullet"),
    NUMBERED("Numbered")
}

enum class RichAlignment(val label: String) {
    LEFT("Left"),
    CENTER("Center"),
    RIGHT("Right"),
    JUSTIFY("Justify")
}

data class RichTextSpan(
    val start: Int,
    val end: Int,
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val fontFamily: String? = null,
    val fontSizePt: Float? = null,
    val textColorArgb: Int? = null,
    val highlightColorArgb: Int? = null
) {
    fun isEmptyFormatting(): Boolean {
        return !bold && !italic && !underline && !strikethrough &&
            fontFamily == null && fontSizePt == null &&
            textColorArgb == null && highlightColorArgb == null
    }
}

data class RichParagraphFormat(
    val heading: HeadingLevel = HeadingLevel.BODY,
    val alignment: RichAlignment = RichAlignment.LEFT
)

data class ActiveTypingStyle(
    val bold: Boolean = false,
    val italic: Boolean = false,
    val underline: Boolean = false,
    val strikethrough: Boolean = false,
    val fontFamily: String? = null,
    val fontSizePt: Float? = null,
    val textColorArgb: Int? = null,
    val highlightColorArgb: Int? = null
) {
    fun hasAnyOverride(): Boolean {
        return bold || italic || underline || strikethrough ||
            fontFamily != null || fontSizePt != null ||
            textColorArgb != null || highlightColorArgb != null
    }
}

data class RichDocument(
    val text: String = "",
    val spans: List<RichTextSpan> = emptyList(),
    val paragraphFormats: Map<Int, RichParagraphFormat> = emptyMap()
) {
    fun wordCount(): Int {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return 0
        return trimmed.split(Regex("\\s+")).count { it.isNotBlank() }
    }

    fun charCount(): Int = text.length

    fun paragraphRanges(): List<IntRange> {
        if (text.isEmpty()) return listOf(0..0)
        val ranges = mutableListOf<IntRange>()
        var start = 0
        for (i in text.indices) {
            if (text[i] == '\n') {
                ranges += start until i
                start = i + 1
            }
        }
        ranges += start until text.length
        return ranges
    }

    fun paragraphIndexAt(cursorOffset: Int): Int {
        val clamped = cursorOffset.coerceIn(0, text.length)
        var count = 0
        for (i in 0 until clamped) {
            if (text[i] == '\n') count++
        }
        return count
    }

    fun paragraphRangeSelection(selStart: Int, selEnd: Int): IntRange {
        val a = minOf(selStart, selEnd).coerceIn(0, text.length)
        val b = maxOf(selStart, selEnd).coerceIn(0, text.length)
        val firstPara = paragraphIndexAt(a)
        val lastPara = paragraphIndexAt(if (b > a && b > 0 && text[b - 1] == '\n') b - 1 else b)
        return firstPara..maxOf(firstPara, lastPara)
    }

    fun toAnnotatedString(
        defaultTextColor: Color,
        defaultFontSizeSp: Float,
        defaultFontFamily: String
    ): AnnotatedString {
        val builder = AnnotatedString.Builder(text)

        // Paragraph styles (strictly disjoint and non-empty ranges)
        val ranges = paragraphRanges()
        for ((pIdx, range) in ranges.withIndex()) {
            val start = range.first
            val end = (range.last + 1).coerceAtMost(text.length)
            if (end <= start) continue
            val fmt = paragraphFormats[pIdx] ?: continue
            val textAlign = when (fmt.alignment) {
                RichAlignment.LEFT -> TextAlign.Left
                RichAlignment.CENTER -> TextAlign.Center
                RichAlignment.RIGHT -> TextAlign.Right
                RichAlignment.JUSTIFY -> TextAlign.Justify
            }
            builder.addStyle(ParagraphStyle(textAlign = textAlign), start, end)
            if (fmt.heading != HeadingLevel.BODY) {
                builder.addStyle(
                    SpanStyle(
                        fontWeight = FontWeight.Bold,
                        fontSize = (defaultFontSizeSp * fmt.heading.scale).sp
                    ),
                    start,
                    end
                )
            }
        }

        // Inline spans
        for (span in spans) {
            val s = span.start.coerceIn(0, text.length)
            val e = span.end.coerceIn(0, text.length)
            if (e <= s) continue
            val decorations = buildList {
                if (span.underline) add(TextDecoration.Underline)
                if (span.strikethrough) add(TextDecoration.LineThrough)
            }
            val combinedDecoration = when {
                decorations.isEmpty() -> null
                decorations.size == 1 -> decorations.first()
                else -> TextDecoration.combine(decorations)
            }
            builder.addStyle(
                SpanStyle(
                    fontWeight = if (span.bold) FontWeight.Bold else null,
                    fontStyle = if (span.italic) FontStyle.Italic else null,
                    textDecoration = combinedDecoration,
                    fontFamily = (span.fontFamily ?: defaultFontFamily).let(::composeFontFamily),
                    fontSize = (span.fontSizePt ?: defaultFontSizeSp).sp,
                    color = span.textColorArgb?.let { Color(it) } ?: defaultTextColor,
                    background = span.highlightColorArgb?.let { Color(it) } ?: Color.Unspecified
                ),
                s,
                e
            )
        }

        return builder.toAnnotatedString()
    }

    companion object {
        fun composeFontFamily(name: String): FontFamily {
            return when (name) {
                "Serif" -> FontFamily.Serif
                "Monospace" -> FontFamily.Monospace
                "Cursive" -> FontFamily.Cursive
                else -> FontFamily.SansSerif
            }
        }
    }
}

object RichDocumentMutator {

    fun applyTextChange(
        oldDoc: RichDocument,
        newText: String,
        activeStyle: ActiveTypingStyle
    ): RichDocument {
        val oldText = oldDoc.text
        if (oldText == newText) return oldDoc

        // Find common prefix and suffix
        var prefix = 0
        val minLen = minOf(oldText.length, newText.length)
        while (prefix < minLen && oldText[prefix] == newText[prefix]) {
            prefix++
        }
        var oldSuffix = oldText.length
        var newSuffix = newText.length
        while (oldSuffix > prefix && newSuffix > prefix && oldText[oldSuffix - 1] == newText[newSuffix - 1]) {
            oldSuffix--
            newSuffix--
        }

        val removedLen = oldSuffix - prefix
        val insertedLen = newSuffix - prefix
        val delta = insertedLen - removedLen

        val adjustedSpans = mutableListOf<RichTextSpan>()
        for (span in oldDoc.spans) {
            val s = span.start
            val e = span.end
            when {
                e <= prefix -> adjustedSpans += span
                s >= oldSuffix -> adjustedSpans += span.copy(start = s + delta, end = e + delta)
                else -> {
                    // Overlap with edited region
                    val newS = minOf(s, prefix)
                    val newE = if (e <= oldSuffix) prefix else e + delta
                    if (newE > newS) {
                        adjustedSpans += span.copy(start = newS, end = newE)
                    }
                }
            }
        }

        if (insertedLen > 0 && activeStyle.hasAnyOverride()) {
            adjustedSpans += RichTextSpan(
                start = prefix,
                end = prefix + insertedLen,
                bold = activeStyle.bold,
                italic = activeStyle.italic,
                underline = activeStyle.underline,
                strikethrough = activeStyle.strikethrough,
                fontFamily = activeStyle.fontFamily,
                fontSizePt = activeStyle.fontSizePt,
                textColorArgb = activeStyle.textColorArgb,
                highlightColorArgb = activeStyle.highlightColorArgb
            )
        }

        // Shift paragraph formats when newlines are inserted or removed
        val removedNewlines = oldText.substring(prefix, oldSuffix).count { it == '\n' }
        val insertedNewlines = newText.substring(prefix, newSuffix).count { it == '\n' }
        val paraDelta = insertedNewlines - removedNewlines
        val editedParaIdx = oldDoc.paragraphIndexAt(prefix)

        val newParagraphFormats = if (paraDelta == 0) {
            oldDoc.paragraphFormats
        } else {
            val mapped = linkedMapOf<Int, RichParagraphFormat>()
            for ((idx, fmt) in oldDoc.paragraphFormats) {
                when {
                    idx < editedParaIdx -> mapped[idx] = fmt
                    idx == editedParaIdx -> {
                        mapped[idx] = fmt
                        if (paraDelta > 0) {
                            // Inherit alignment/non-heading formatting for newly split lines? Keep clean Body for H1..H3
                            for (offset in 1..paraDelta) {
                                mapped[idx + offset] = fmt.copy(heading = HeadingLevel.BODY)
                            }
                        }
                    }
                    else -> {
                        val shifted = idx + paraDelta
                        if (shifted > editedParaIdx) mapped[shifted] = fmt
                    }
                }
            }
            mapped
        }

        return RichDocument(
            text = newText,
            spans = normalizeSpans(adjustedSpans, newText.length),
            paragraphFormats = newParagraphFormats
        )
    }

    fun applyStyleToSelection(
        doc: RichDocument,
        selStart: Int,
        selEnd: Int,
        transform: (RichTextSpan) -> RichTextSpan
    ): RichDocument {
        val a = minOf(selStart, selEnd).coerceIn(0, doc.text.length)
        val b = maxOf(selStart, selEnd).coerceIn(0, doc.text.length)
        if (b <= a) return doc

        val out = mutableListOf<RichTextSpan>()
        var coveredAny = false
        for (span in doc.spans) {
            if (span.end <= a || span.start >= b) {
                out += span
            } else {
                coveredAny = true
                if (span.start < a) out += span.copy(end = a)
                val mid = transform(span.copy(start = maxOf(span.start, a), end = minOf(span.end, b)))
                if (!mid.isEmptyFormatting() && mid.end > mid.start) out += mid
                if (span.end > b) out += span.copy(start = b)
            }
        }
        // Also style uncovered sub-gaps inside [a, b)
        val existingCoverage = doc.spans
            .filter { it.end > a && it.start < b }
            .map { maxOf(it.start, a) to minOf(it.end, b) }
            .sortedBy { it.first }

        var cursor = a
        for ((cs, ce) in existingCoverage) {
            if (cs > cursor) {
                val created = transform(RichTextSpan(start = cursor, end = cs))
                if (!created.isEmptyFormatting()) out += created
            }
            cursor = maxOf(cursor, ce)
        }
        if (!coveredAny || cursor < b) {
            val tailStart = if (coveredAny) cursor else a
            if (b > tailStart) {
                val created = transform(RichTextSpan(start = tailStart, end = b))
                if (!created.isEmptyFormatting()) out += created
            }
        }

        return doc.copy(spans = normalizeSpans(out, doc.text.length))
    }

    fun setHeadingForSelection(
        doc: RichDocument,
        selStart: Int,
        selEnd: Int,
        heading: HeadingLevel
    ): RichDocument {
        val paraRange = doc.paragraphRangeSelection(selStart, selEnd)
        val updated = doc.paragraphFormats.toMutableMap()
        for (pIdx in paraRange) {
            val current = updated[pIdx] ?: RichParagraphFormat()
            updated[pIdx] = current.copy(heading = heading)
        }
        return doc.copy(paragraphFormats = updated)
    }

    fun setAlignmentForSelection(
        doc: RichDocument,
        selStart: Int,
        selEnd: Int,
        alignment: RichAlignment
    ): RichDocument {
        val paraRange = doc.paragraphRangeSelection(selStart, selEnd)
        val updated = doc.paragraphFormats.toMutableMap()
        for (pIdx in paraRange) {
            val current = updated[pIdx] ?: RichParagraphFormat()
            updated[pIdx] = current.copy(alignment = alignment)
        }
        return doc.copy(paragraphFormats = updated)
    }

    fun toggleListForSelection(
        doc: RichDocument,
        selStart: Int,
        selEnd: Int,
        style: ListStyle
    ): Pair<RichDocument, Int> {
        val paraRange = doc.paragraphRangeSelection(selStart, selEnd)
        val lines = if (doc.text.isEmpty()) mutableListOf("") else doc.text.split('\n').toMutableList()
        var counter = 1
        val allAlreadyStyled = paraRange.all { idx ->
            val line = lines.getOrElse(idx) { "" }
            when (style) {
                ListStyle.BULLET -> line.startsWith("• ")
                ListStyle.NUMBERED -> line.matches(Regex("^\\d+\\.\\s+.*"))
                ListStyle.NONE -> true
            }
        }
        for (idx in paraRange) {
            if (idx !in lines.indices) continue
            val stripped = lines[idx]
                .removePrefix("• ")
                .replaceFirst(Regex("^\\d+\\.\\s+"), "")
            lines[idx] = if (allAlreadyStyled || style == ListStyle.NONE) {
                stripped
            } else {
                when (style) {
                    ListStyle.BULLET -> "• $stripped"
                    ListStyle.NUMBERED -> "${counter++}. $stripped"
                    ListStyle.NONE -> stripped
                }
            }
        }
        val rebuilt = lines.joinToString("\n")
        val updatedDoc = applyTextChange(doc, rebuilt, ActiveTypingStyle())
        return updatedDoc to rebuilt.length
    }

    fun findMatches(text: String, query: String, ignoreCase: Boolean = true): List<IntRange> {
        if (query.isEmpty() || text.isEmpty()) return emptyList()
        val matches = mutableListOf<IntRange>()
        var startIdx = 0
        while (startIdx <= text.length - query.length) {
            val found = text.indexOf(query, startIdx, ignoreCase = ignoreCase)
            if (found < 0) break
            matches += found until (found + query.length)
            startIdx = found + query.length.coerceAtLeast(1)
        }
        return matches
    }

    fun replaceRange(doc: RichDocument, range: IntRange, replacement: String): RichDocument {
        val s = range.first.coerceIn(0, doc.text.length)
        val e = (range.last + 1).coerceIn(s, doc.text.length)
        val newText = doc.text.substring(0, s) + replacement + doc.text.substring(e)
        return applyTextChange(doc, newText, ActiveTypingStyle())
    }

    fun replaceAll(
        doc: RichDocument,
        query: String,
        replacement: String,
        ignoreCase: Boolean = true
    ): Pair<RichDocument, Int> {
        val matches = findMatches(doc.text, query, ignoreCase)
        if (matches.isEmpty()) return doc to 0
        var current = doc
        // Replace from back to front so earlier indices stay valid
        for (range in matches.asReversed()) {
            current = replaceRange(current, range, replacement)
        }
        return current to matches.size
    }

    private fun normalizeSpans(spans: List<RichTextSpan>, maxLen: Int): List<RichTextSpan> {
        return spans
            .mapNotNull { span ->
                val s = span.start.coerceIn(0, maxLen)
                val e = span.end.coerceIn(0, maxLen)
                if (e <= s || span.isEmptyFormatting()) null else span.copy(start = s, end = e)
            }
            .sortedWith(compareBy<RichTextSpan> { it.start }.thenBy { it.end })
    }
}

class RichUndoRedoHistory(private val maxHistory: Int = 60) {
    private val undoStack = ArrayDeque<RichDocument>()
    private val redoStack = ArrayDeque<RichDocument>()

    val canUndo: Boolean get() = undoStack.isNotEmpty()
    val canRedo: Boolean get() = redoStack.isNotEmpty()

    fun recordBeforeChange(snapshot: RichDocument) {
        if (undoStack.lastOrNull() == snapshot) return
        undoStack.addLast(snapshot)
        while (undoStack.size > maxHistory) {
            undoStack.removeFirst()
        }
        redoStack.clear()
    }

    fun undo(current: RichDocument): RichDocument? {
        if (undoStack.isEmpty()) return null
        val prev = undoStack.removeLast()
        redoStack.addLast(current)
        return prev
    }

    fun redo(current: RichDocument): RichDocument? {
        if (redoStack.isEmpty()) return null
        val next = redoStack.removeLast()
        undoStack.addLast(current)
        return next
    }

    fun clear() {
        undoStack.clear()
        redoStack.clear()
    }
}
