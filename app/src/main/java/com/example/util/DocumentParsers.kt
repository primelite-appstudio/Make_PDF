package com.example.util

import android.content.Context
import android.graphics.BitmapFactory
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.File
import java.io.InputStream
import java.io.StringReader
import java.nio.charset.StandardCharsets
import java.util.zip.ZipFile

sealed class ParsedBlock {
    data class Heading(val level: Int, val text: String) : ParsedBlock()
    data class Paragraph(val text: String) : ParsedBlock()
    data class BulletItem(val text: String, val numberedIndex: Int? = null) : ParsedBlock()
    data class TableBlock(val rows: List<List<String>>) : ParsedBlock()
    data object PageBreak : ParsedBlock()
}

data class ParsedSheet(
    val name: String,
    val rows: List<List<String>>
)

data class ParsedSlide(
    val slideNumber: Int,
    val title: String,
    val bodyLines: List<String>
)

data class ParsedDocument(
    val sourceFormat: DocFormat,
    val title: String,
    val blocks: List<ParsedBlock> = emptyList(),
    val sheets: List<ParsedSheet> = emptyList(),
    val slides: List<ParsedSlide> = emptyList(),
    val sourceImagePath: String? = null
) {
    fun asPlainText(): String {
        val sb = StringBuilder()
        if (sheets.isNotEmpty()) {
            for ((idx, sheet) in sheets.withIndex()) {
                if (idx > 0) sb.append("\n\n")
                if (sheets.size > 1) sb.append("=== ${sheet.name} ===\n")
                for (row in sheet.rows) {
                    sb.append(row.joinToString("\t")).append("\n")
                }
            }
            return sb.toString().trim()
        }
        if (slides.isNotEmpty()) {
            for (slide in slides) {
                sb.append("Slide ${slide.slideNumber}: ${slide.title}\n")
                for (line in slide.bodyLines) {
                    sb.append("• ").append(line).append("\n")
                }
                sb.append("\n")
            }
            return sb.toString().trim()
        }
        for (block in blocks) {
            when (block) {
                is ParsedBlock.Heading -> sb.append(block.text).append("\n\n")
                is ParsedBlock.Paragraph -> sb.append(block.text).append("\n\n")
                is ParsedBlock.BulletItem -> {
                    val prefix = if (block.numberedIndex != null) "${block.numberedIndex}. " else "• "
                    sb.append(prefix).append(block.text).append("\n")
                }
                is ParsedBlock.TableBlock -> {
                    for (row in block.rows) {
                        sb.append(row.joinToString("\t")).append("\n")
                    }
                    sb.append("\n")
                }
                ParsedBlock.PageBreak -> sb.append("\n--- Page Break ---\n\n")
            }
        }
        return sb.toString().trim()
    }
}

object DocumentParsers {

    fun detectFormat(file: File, originalFileName: String? = null): DocFormat {
        if (!file.exists() || !file.isFile || file.length() == 0L) {
            return DocFormat.UNSUPPORTED
        }

        val header = ByteArray(16)
        val bytesRead = file.inputStream().use { it.read(header) }
        if (bytesRead <= 0) return DocFormat.UNSUPPORTED

        // 1. Binary magic bytes
        if (bytesRead >= 4 &&
            header[0] == '%'.code.toByte() &&
            header[1] == 'P'.code.toByte() &&
            header[2] == 'D'.code.toByte() &&
            header[3] == 'F'.code.toByte()
        ) {
            return DocFormat.PDF
        }
        if (bytesRead >= 8 &&
            header[0] == 0x89.toByte() &&
            header[1] == 0x50.toByte() &&
            header[2] == 0x4E.toByte() &&
            header[3] == 0x47.toByte()
        ) {
            return DocFormat.PNG
        }
        if (bytesRead >= 3 &&
            header[0] == 0xFF.toByte() &&
            header[1] == 0xD8.toByte() &&
            header[2] == 0xFF.toByte()
        ) {
            return DocFormat.JPG
        }

        // 2. ZIP-based Office / OpenDocument formats (PK\x03\x04)
        if (bytesRead >= 4 &&
            header[0] == 0x50.toByte() &&
            header[1] == 0x4B.toByte() &&
            header[2] == 0x03.toByte() &&
            header[3] == 0x04.toByte()
        ) {
            val zipDetected = detectZipContainerFormat(file)
            if (zipDetected != DocFormat.UNSUPPORTED) return zipDetected
            return DocFormat.UNSUPPORTED
        }

        // 3. Text-based detection
        val sampleText = file.inputStream().use { input ->
            val buf = ByteArray(minOf(file.length(), 4096L).toInt())
            val read = input.read(buf)
            if (read <= 0) "" else String(buf, 0, read, StandardCharsets.UTF_8)
        }

        // Reject binary garbage masquerading as text
        val nonPrintableCount = sampleText.count { ch ->
            ch.code < 0x20 && ch != '\n' && ch != '\r' && ch != '\t'
        }
        if (sampleText.isNotEmpty() && nonPrintableCount.toFloat() / sampleText.length > 0.08f) {
            // Check bitmap decode fallback for images without standard headers
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                return when (bounds.outMimeType?.lowercase()) {
                    "image/png" -> DocFormat.PNG
                    "image/jpeg" -> DocFormat.JPG
                    else -> DocFormat.UNSUPPORTED
                }
            }
            return DocFormat.UNSUPPORTED
        }

        val trimmed = sampleText.trimStart()
        if (trimmed.startsWith("{\\rtf", ignoreCase = true)) {
            return DocFormat.RTF
        }
        if (trimmed.startsWith("<!DOCTYPE html", ignoreCase = true) ||
            trimmed.startsWith("<html", ignoreCase = true) ||
            Regex("<(head|body|div|p|h1|h2|table|ul|ol)\\b", RegexOption.IGNORE_CASE).containsMatchIn(trimmed.take(1200))
        ) {
            return DocFormat.HTML
        }

        val extHint = DocFormat.fromExtension(
            originalFileName?.substringAfterLast('.', "") ?: file.extension
        )
        if (extHint in setOf(DocFormat.CSV, DocFormat.MD, DocFormat.TXT, DocFormat.HTML, DocFormat.RTF)) {
            return extHint
        }

        // Heuristic fallback for text files without extension
        return when {
            looksLikeCsv(sampleText) -> DocFormat.CSV
            looksLikeMarkdown(sampleText) -> DocFormat.MD
            else -> DocFormat.TXT
        }
    }

    private fun detectZipContainerFormat(file: File): DocFormat {
        return try {
            ZipFile(file).use { zip ->
                when {
                    zip.getEntry("word/document.xml") != null -> DocFormat.DOCX
                    zip.getEntry("xl/workbook.xml") != null -> DocFormat.XLSX
                    zip.getEntry("ppt/presentation.xml") != null -> DocFormat.PPTX
                    zip.getEntry("mimetype") != null && zip.getEntry("content.xml") != null -> {
                        val mime = zip.getInputStream(zip.getEntry("mimetype"))
                            .bufferedReader(StandardCharsets.UTF_8)
                            .readText()
                            .trim()
                        when {
                            mime.contains("opendocument.text") -> DocFormat.ODT
                            mime.contains("opendocument.spreadsheet") -> DocFormat.ODS
                            mime.contains("opendocument.presentation") -> DocFormat.ODP
                            else -> DocFormat.UNSUPPORTED
                        }
                    }
                    zip.getEntry("content.xml") != null -> {
                        val xmlSnippet = zip.getInputStream(zip.getEntry("content.xml"))
                            .bufferedReader(StandardCharsets.UTF_8)
                            .readText()
                            .take(2048)
                        when {
                            xmlSnippet.contains("office:spreadsheet") -> DocFormat.ODS
                            xmlSnippet.contains("office:presentation") -> DocFormat.ODP
                            xmlSnippet.contains("office:text") -> DocFormat.ODT
                            else -> DocFormat.UNSUPPORTED
                        }
                    }
                    else -> DocFormat.UNSUPPORTED
                }
            }
        } catch (_: Exception) {
            DocFormat.UNSUPPORTED
        }
    }

    private fun looksLikeCsv(sample: String): Boolean {
        val lines = sample.lines().filter { it.isNotBlank() }.take(4)
        if (lines.size < 2) return false
        val counts = lines.map { parseCsvLine(it).size }
        return counts.first() >= 2 && counts.all { it == counts.first() }
    }

    private fun looksLikeMarkdown(sample: String): Boolean {
        val lines = sample.lines().take(20)
        return lines.any {
            it.startsWith("# ") || it.startsWith("## ") || it.startsWith("```") ||
                (it.contains("](") && it.contains("["))
        }
    }

    suspend fun parseFile(
        context: Context,
        file: File,
        format: DocFormat,
        title: String,
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): ParsedDocument {
        return when (format) {
            DocFormat.PDF -> parsePdfWithOcr(context, file, title, onProgress)
            DocFormat.DOCX -> parseDocx(file, title)
            DocFormat.ODT -> parseOdt(file, title)
            DocFormat.RTF -> parseRtf(file, title)
            DocFormat.TXT -> parseTxt(file, title)
            DocFormat.HTML -> parseHtml(file, title)
            DocFormat.MD -> parseMarkdown(file, title)
            DocFormat.XLSX -> parseXlsx(file, title)
            DocFormat.CSV -> parseCsv(file, title)
            DocFormat.ODS -> parseOds(file, title)
            DocFormat.PPTX -> parsePptx(file, title)
            DocFormat.ODP -> parseOdp(file, title)
            DocFormat.JPG, DocFormat.PNG -> parseImage(context, file, format, title)
            DocFormat.UNSUPPORTED -> throw IllegalArgumentException("Unsupported source format.")
        }
    }

    private suspend fun parsePdfWithOcr(
        context: Context,
        file: File,
        title: String,
        onProgress: (Int, Int) -> Unit
    ): ParsedDocument {
        val pages = FormatConverter.extractTextByPages(context, file, onProgress = onProgress)
        val blocks = mutableListOf<ParsedBlock>()
        for ((idx, page) in pages.withIndex()) {
            if (idx > 0) blocks += ParsedBlock.PageBreak
            blocks += ParsedBlock.Heading(2, "Page ${page.pageIndex + 1}")
            for (p in page.paragraphs) {
                if (p.isNotBlank()) blocks += ParsedBlock.Paragraph(p)
            }
        }
        val sheetRows = mutableListOf(listOf("Page", "Line", "Extracted Text"))
        for (page in pages) {
            page.paragraphs.flatMap { it.lines() }.filter { it.isNotBlank() }.forEachIndexed { idx, line ->
                sheetRows += listOf("${page.pageIndex + 1}", "${idx + 1}", line.trim())
            }
        }
        val slides = pages.map { page ->
            val lines = page.paragraphs.flatMap { it.lines() }.map { it.trim() }.filter { it.isNotBlank() }
            ParsedSlide(
                slideNumber = page.pageIndex + 1,
                title = lines.firstOrNull()?.take(80) ?: "Page ${page.pageIndex + 1}",
                bodyLines = if (lines.size > 1) lines.drop(1) else listOf("(No additional text on page)")
            )
        }
        return ParsedDocument(
            sourceFormat = DocFormat.PDF,
            title = title,
            blocks = blocks,
            sheets = listOf(ParsedSheet("Extracted PDF", sheetRows)),
            slides = slides
        )
    }

    private suspend fun parseImage(
        context: Context,
        file: File,
        format: DocFormat,
        title: String
    ): ParsedDocument {
        val ocr = PdfEngine.performOcrOnImageFile(context, file)
        val text = ocr.extractedText
        val blocks = if (text == "No text recognized in image" || text.startsWith("Error scanning image:")) {
            listOf(ParsedBlock.Paragraph(text))
        } else {
            text.split("\n\n").filter { it.isNotBlank() }.map { ParsedBlock.Paragraph(it.trim()) }
        }
        return ParsedDocument(
            sourceFormat = format,
            title = title,
            blocks = blocks,
            sourceImagePath = file.absolutePath
        )
    }

    fun parseTxt(file: File, title: String): ParsedDocument {
        val text = file.readText(StandardCharsets.UTF_8)
        val blocks = text.replace("\r\n", "\n")
            .split(Regex("\n\\s*\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { ParsedBlock.Paragraph(it) }
        return ParsedDocument(DocFormat.TXT, title, blocks)
    }

    fun parseMarkdown(file: File, title: String): ParsedDocument {
        val lines = file.readText(StandardCharsets.UTF_8).replace("\r\n", "\n").lines()
        val blocks = mutableListOf<ParsedBlock>()
        val paraBuffer = mutableListOf<String>()
        val tableBuffer = mutableListOf<List<String>>()
        var numberedCounter = 1

        fun flushPara() {
            if (paraBuffer.isNotEmpty()) {
                blocks += ParsedBlock.Paragraph(stripInlineMarkdown(paraBuffer.joinToString("\n")))
                paraBuffer.clear()
            }
        }
        fun flushTable() {
            if (tableBuffer.isNotEmpty()) {
                blocks += ParsedBlock.TableBlock(tableBuffer.toList())
                tableBuffer.clear()
            }
        }

        for (rawLine in lines) {
            val line = rawLine.trimEnd()
            val trimmed = line.trim()
            if (trimmed.startsWith("|") && trimmed.endsWith("|")) {
                flushPara()
                val cells = trimmed.trim('|').split("|").map { stripInlineMarkdown(it.trim()) }
                val isSeparator = cells.all { it.matches(Regex(":?-{2,}:?")) }
                if (!isSeparator) tableBuffer += cells
                continue
            } else {
                flushTable()
            }

            when {
                trimmed.isEmpty() -> {
                    flushPara()
                    numberedCounter = 1
                }
                trimmed == "---" || trimmed == "***" -> {
                    flushPara()
                }
                trimmed.startsWith("### ") -> {
                    flushPara()
                    blocks += ParsedBlock.Heading(3, stripInlineMarkdown(trimmed.removePrefix("### ").trim()))
                }
                trimmed.startsWith("## ") -> {
                    flushPara()
                    blocks += ParsedBlock.Heading(2, stripInlineMarkdown(trimmed.removePrefix("## ").trim()))
                }
                trimmed.startsWith("# ") -> {
                    flushPara()
                    blocks += ParsedBlock.Heading(1, stripInlineMarkdown(trimmed.removePrefix("# ").trim()))
                }
                trimmed.startsWith("- ") || trimmed.startsWith("* ") -> {
                    flushPara()
                    blocks += ParsedBlock.BulletItem(stripInlineMarkdown(trimmed.drop(2).trim()))
                }
                trimmed.matches(Regex("^\\d+\\.\\s+.*")) -> {
                    flushPara()
                    val body = trimmed.replaceFirst(Regex("^\\d+\\.\\s+"), "")
                    blocks += ParsedBlock.BulletItem(stripInlineMarkdown(body), numberedCounter++)
                }
                else -> {
                    paraBuffer += trimmed.removePrefix("> ").trim()
                }
            }
        }
        flushPara()
        flushTable()
        return ParsedDocument(DocFormat.MD, title, blocks)
    }

    private fun stripInlineMarkdown(input: String): String {
        return input
            .replace(Regex("\\*\\*(.+?)\\*\\*"), "$1")
            .replace(Regex("__(.+?)__"), "$1")
            .replace(Regex("\\*(.+?)\\*"), "$1")
            .replace(Regex("`([^`]+)`"), "$1")
            .replace(Regex("\\[([^]]+)]\\(([^)]+)\\)"), "$1 ($2)")
    }

    fun parseHtml(file: File, title: String): ParsedDocument {
        val raw = file.readText(StandardCharsets.UTF_8)
        val withoutHead = raw
            .replace(Regex("(?is)<script[^>]*>.*?</script>"), "")
            .replace(Regex("(?is)<style[^>]*>.*?</style>"), "")

        val docTitle = Regex("(?is)<title[^>]*>(.*?)</title>").find(raw)?.groupValues?.getOrNull(1)
            ?.let { decodeHtmlEntities(it).trim() }?.takeIf { it.isNotBlank() } ?: title

        val blocks = mutableListOf<ParsedBlock>()
        // Extract tables first or scan sequential block elements
        val blockRegex = Regex("(?is)<(h[1-6]|p|li|blockquote|tr)[^>]*>(.*?)</\\1>")
        val tableRows = mutableListOf<List<String>>()
        var insideTable = false

        for (match in blockRegex.findAll(withoutHead)) {
            val tag = match.groupValues[1].lowercase()
            val innerHtml = match.groupValues[2]
            if (tag == "tr") {
                insideTable = true
                val cells = Regex("(?is)<t[hd][^>]*>(.*?)</t[hd]>")
                    .findAll(innerHtml)
                    .map { cleanHtmlText(it.groupValues[1]) }
                    .toList()
                if (cells.isNotEmpty()) tableRows += cells
                continue
            } else if (insideTable && tableRows.isNotEmpty()) {
                blocks += ParsedBlock.TableBlock(tableRows.toList())
                tableRows.clear()
                insideTable = false
            }

            val clean = cleanHtmlText(innerHtml)
            if (clean.isBlank()) continue
            when {
                tag.startsWith("h") -> {
                    val lvl = tag.drop(1).toIntOrNull()?.coerceIn(1, 3) ?: 2
                    blocks += ParsedBlock.Heading(lvl, clean)
                }
                tag == "li" -> blocks += ParsedBlock.BulletItem(clean)
                else -> blocks += ParsedBlock.Paragraph(clean)
            }
        }
        if (tableRows.isNotEmpty()) {
            blocks += ParsedBlock.TableBlock(tableRows.toList())
        }
        if (blocks.isEmpty()) {
            val fallback = cleanHtmlText(withoutHead)
            if (fallback.isNotBlank()) {
                blocks += fallback.split(Regex("\n\\s*\n")).filter { it.isNotBlank() }
                    .map { ParsedBlock.Paragraph(it.trim()) }
            }
        }
        return ParsedDocument(DocFormat.HTML, docTitle, blocks)
    }

    private fun cleanHtmlText(html: String): String {
        val withBreaks = html.replace(Regex("(?i)<br\\s*/?>"), "\n")
        val noTags = withBreaks.replace(Regex("<[^>]+>"), "")
        return decodeHtmlEntities(noTags).replace(Regex("[ \\t]+"), " ").trim()
    }

    private fun decodeHtmlEntities(text: String): String {
        return text
            .replace("&nbsp;", " ")
            .replace("&amp;", "&")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
    }

    fun parseRtf(file: File, title: String): ParsedDocument {
        val rtf = file.readText(StandardCharsets.UTF_8)
        val plain = extractPlainTextFromRtf(rtf)
        val blocks = plain.replace("\r\n", "\n")
            .split(Regex("\n\\s*\n"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .map { line ->
                if (line.startsWith("• ")) ParsedBlock.BulletItem(line.removePrefix("• ").trim())
                else ParsedBlock.Paragraph(line)
            }
        return ParsedDocument(DocFormat.RTF, title, blocks)
    }

    private fun extractPlainTextFromRtf(rtf: String): String {
        val out = StringBuilder()
        var i = 0
        var depth = 0
        var skipDepth = Int.MAX_VALUE
        val skipDestinations = setOf("fonttbl", "colortbl", "stylesheet", "info", "pict", "object", "header", "footer")

        while (i < rtf.length) {
            val c = rtf[i]
            when (c) {
                '{' -> {
                    depth++
                    i++
                    if (i < rtf.length && rtf[i] == '\\' && i + 1 < rtf.length && rtf[i + 1] == '*') {
                        if (depth < skipDepth) skipDepth = depth
                    }
                }
                '}' -> {
                    if (depth == skipDepth) skipDepth = Int.MAX_VALUE
                    depth = (depth - 1).coerceAtLeast(0)
                    i++
                }
                '\\' -> {
                    i++
                    if (i >= rtf.length) break
                    val next = rtf[i]
                    when {
                        next == '\\' || next == '{' || next == '}' -> {
                            if (depth < skipDepth) out.append(next)
                            i++
                        }
                        next == '\'' -> {
                            if (i + 2 < rtf.length) {
                                val hex = rtf.substring(i + 1, i + 3)
                                val code = hex.toIntOrNull(16)
                                if (code != null && depth < skipDepth) {
                                    out.append(code.toChar())
                                }
                                i += 3
                            } else i++
                        }
                        next == '~' -> {
                            if (depth < skipDepth) out.append(' ')
                            i++
                        }
                        next == '\n' || next == '\r' -> {
                            if (depth < skipDepth) out.append('\n')
                            i++
                        }
                        next.isLetter() -> {
                            val wordStart = i
                            while (i < rtf.length && rtf[i].isLetter()) i++
                            val word = rtf.substring(wordStart, i)
                            var param: Int? = null
                            if (i < rtf.length && (rtf[i] == '-' || rtf[i].isDigit())) {
                                val paramStart = i
                                if (rtf[i] == '-') i++
                                while (i < rtf.length && rtf[i].isDigit()) i++
                                param = rtf.substring(paramStart, i).toIntOrNull()
                            }
                            if (i < rtf.length && rtf[i] == ' ') i++

                            if (word in skipDestinations && depth < skipDepth) {
                                skipDepth = depth
                            } else if (depth < skipDepth) {
                                when (word) {
                                    "par", "line" -> out.append("\n\n")
                                    "tab" -> out.append("\t")
                                    "u" -> {
                                        if (param != null) {
                                            val charCode = if (param < 0) param + 65536 else param
                                            out.append(charCode.toChar())
                                            // skip replacement char if present
                                            if (i < rtf.length && rtf[i] == '?') i++
                                        }
                                    }
                                    "bullet" -> out.append("• ")
                                    "emdash" -> out.append("—")
                                    "endash" -> out.append("–")
                                }
                            }
                        }
                        else -> i++
                    }
                }
                '\r', '\n' -> i++
                else -> {
                    if (depth < skipDepth) out.append(c)
                    i++
                }
            }
        }
        return out.toString()
    }

    fun parseDocx(file: File, title: String): ParsedDocument {
        val blocks = mutableListOf<ParsedBlock>()
        ZipFile(file).use { zip ->
            val docEntry = zip.getEntry("word/document.xml")
                ?: throw IllegalArgumentException("Invalid DOCX: missing word/document.xml")
            val parser = createXmlParser(zip.getInputStream(docEntry))

            var inParagraph = false
            var inTable = false
            var inRow = false
            var inCell = false
            var isListParagraph = false
            var headingLevel = 0
            val currentText = StringBuilder()
            val currentCellText = StringBuilder()
            val currentRow = mutableListOf<String>()
            val currentTable = mutableListOf<List<String>>()
            var event = parser.eventType

            while (event != XmlPullParser.END_DOCUMENT) {
                val name = parser.name?.substringAfter(':') ?: ""
                when (event) {
                    XmlPullParser.START_TAG -> {
                        when (name) {
                            "tbl" -> {
                                inTable = true
                                currentTable.clear()
                            }
                            "tr" -> if (inTable) {
                                inRow = true
                                currentRow.clear()
                            }
                            "tc" -> if (inRow) {
                                inCell = true
                                currentCellText.clear()
                            }
                            "p" -> {
                                inParagraph = true
                                headingLevel = 0
                                isListParagraph = false
                                currentText.clear()
                            }
                            "pStyle" -> if (inParagraph) {
                                val styleVal = parser.getAttributeValue(null, "w:val")
                                    ?: parser.getAttributeValue(null, "val") ?: ""
                                headingLevel = when {
                                    styleVal.contains("Heading1", true) || styleVal.equals("Title", true) -> 1
                                    styleVal.contains("Heading2", true) || styleVal.equals("Subtitle", true) -> 2
                                    styleVal.contains("Heading3", true) -> 3
                                    else -> 0
                                }
                            }
                            "numPr" -> if (inParagraph) isListParagraph = true
                            "br" -> {
                                val brType = parser.getAttributeValue(null, "w:type")
                                    ?: parser.getAttributeValue(null, "type")
                                if (brType == "page" && !inTable) {
                                    blocks += ParsedBlock.PageBreak
                                } else if (inParagraph) {
                                    currentText.append('\n')
                                }
                            }
                            "tab" -> if (inParagraph) currentText.append('\t')
                            "t" -> if (inParagraph) {
                                val txt = parser.nextText()
                                currentText.append(txt)
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        when (name) {
                            "p" -> if (inParagraph) {
                                val text = currentText.toString().trim()
                                if (inCell) {
                                    if (text.isNotEmpty()) {
                                        if (currentCellText.isNotEmpty()) currentCellText.append(" ")
                                        currentCellText.append(text)
                                    }
                                } else if (text.isNotEmpty()) {
                                    blocks += when {
                                        headingLevel > 0 -> ParsedBlock.Heading(headingLevel, text)
                                        isListParagraph -> ParsedBlock.BulletItem(text)
                                        else -> ParsedBlock.Paragraph(text)
                                    }
                                }
                                inParagraph = false
                            }
                            "tc" -> if (inCell) {
                                currentRow += currentCellText.toString().trim()
                                inCell = false
                            }
                            "tr" -> if (inRow) {
                                if (currentRow.any { it.isNotBlank() }) {
                                    currentTable += currentRow.toList()
                                }
                                inRow = false
                            }
                            "tbl" -> if (inTable) {
                                if (currentTable.isNotEmpty()) {
                                    blocks += ParsedBlock.TableBlock(currentTable.toList())
                                }
                                inTable = false
                            }
                        }
                    }
                }
                event = parser.next()
            }
        }
        return ParsedDocument(DocFormat.DOCX, title, blocks)
    }

    fun parseOdt(file: File, title: String): ParsedDocument {
        val blocks = mutableListOf<ParsedBlock>()
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("content.xml")
                ?: throw IllegalArgumentException("Invalid ODT: missing content.xml")
            val parser = createXmlParser(zip.getInputStream(entry))

            var inTextNode = false
            var isHeading = false
            var headingLevel = 1
            var listDepth = 0
            var inTable = false
            var inRow = false
            var inCell = false
            val textBuf = StringBuilder()
            val cellBuf = StringBuilder()
            val currentRow = mutableListOf<String>()
            val currentTable = mutableListOf<List<String>>()
            var event = parser.eventType

            while (event != XmlPullParser.END_DOCUMENT) {
                val localName = parser.name?.substringAfter(':') ?: ""
                when (event) {
                    XmlPullParser.START_TAG -> {
                        when (localName) {
                            "list" -> listDepth++
                            "table" -> {
                                inTable = true
                                currentTable.clear()
                            }
                            "table-row" -> if (inTable) {
                                inRow = true
                                currentRow.clear()
                            }
                            "table-cell" -> if (inRow) {
                                inCell = true
                                cellBuf.clear()
                            }
                            "h" -> {
                                inTextNode = true
                                isHeading = true
                                headingLevel = (getAttrByLocalName(parser, "outline-level")?.toIntOrNull() ?: 1).coerceIn(1, 3)
                                textBuf.clear()
                            }
                            "p" -> {
                                inTextNode = true
                                isHeading = false
                                textBuf.clear()
                            }
                            "s" -> if (inTextNode) textBuf.append(' ')
                            "tab" -> if (inTextNode) textBuf.append('\t')
                            "line-break" -> if (inTextNode) textBuf.append('\n')
                        }
                    }
                    XmlPullParser.TEXT -> {
                        if (inTextNode) textBuf.append(parser.text)
                    }
                    XmlPullParser.END_TAG -> {
                        when (localName) {
                            "h", "p" -> if (inTextNode) {
                                val text = textBuf.toString().trim()
                                if (inCell) {
                                    if (text.isNotEmpty()) {
                                        if (cellBuf.isNotEmpty()) cellBuf.append(" ")
                                        cellBuf.append(text)
                                    }
                                } else if (text.isNotEmpty()) {
                                    blocks += when {
                                        isHeading -> ParsedBlock.Heading(headingLevel, text)
                                        listDepth > 0 -> ParsedBlock.BulletItem(text)
                                        else -> ParsedBlock.Paragraph(text)
                                    }
                                }
                                inTextNode = false
                            }
                            "table-cell" -> if (inCell) {
                                currentRow += cellBuf.toString().trim()
                                inCell = false
                            }
                            "table-row" -> if (inRow) {
                                if (currentRow.any { it.isNotBlank() }) currentTable += currentRow.toList()
                                inRow = false
                            }
                            "table" -> if (inTable) {
                                if (currentTable.isNotEmpty()) blocks += ParsedBlock.TableBlock(currentTable.toList())
                                inTable = false
                            }
                            "list" -> listDepth = (listDepth - 1).coerceAtLeast(0)
                        }
                    }
                }
                event = parser.next()
            }
        }
        return ParsedDocument(DocFormat.ODT, title, blocks)
    }

    fun parseCsv(file: File, title: String): ParsedDocument {
        val lines = file.readText(StandardCharsets.UTF_8).replace("\r\n", "\n").lines()
            .filter { it.isNotBlank() }
        val rows = lines.map { parseCsvLine(it) }
        val blocks = if (rows.isNotEmpty()) listOf(ParsedBlock.TableBlock(rows)) else emptyList()
        return ParsedDocument(
            sourceFormat = DocFormat.CSV,
            title = title,
            blocks = blocks,
            sheets = listOf(ParsedSheet(title.take(31).ifBlank { "Sheet1" }, rows))
        )
    }

    fun parseCsvLine(line: String): List<String> {
        val cells = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val ch = line[i]
            when {
                ch == '"' -> {
                    if (inQuotes && i + 1 < line.length && line[i + 1] == '"') {
                        cur.append('"')
                        i++
                    } else {
                        inQuotes = !inQuotes
                    }
                }
                ch == ',' && !inQuotes -> {
                    cells += cur.toString().trim()
                    cur.clear()
                }
                else -> cur.append(ch)
            }
            i++
        }
        cells += cur.toString().trim()
        return cells
    }

    fun parseXlsx(file: File, title: String): ParsedDocument {
        val sheets = mutableListOf<ParsedSheet>()
        ZipFile(file).use { zip ->
            val sharedStrings = readXlsxSharedStrings(zip)
            val sheetEntries = readXlsxSheetTargets(zip)

            for ((sheetName, entryPath) in sheetEntries) {
                val entry = zip.getEntry(entryPath) ?: continue
                val rows = parseXlsxWorksheet(zip.getInputStream(entry), sharedStrings)
                if (rows.isNotEmpty()) {
                    sheets += ParsedSheet(sheetName, rows)
                }
            }
        }
        val blocks = sheets.flatMap { sheet ->
            listOf(ParsedBlock.Heading(2, sheet.name), ParsedBlock.TableBlock(sheet.rows))
        }
        return ParsedDocument(
            sourceFormat = DocFormat.XLSX,
            title = title,
            blocks = blocks,
            sheets = sheets
        )
    }

    private fun readXlsxSharedStrings(zip: ZipFile): List<String> {
        val entry = zip.getEntry("xl/sharedStrings.xml") ?: return emptyList()
        val list = mutableListOf<String>()
        val parser = createXmlParser(zip.getInputStream(entry))
        var inSi = false
        var inT = false
        val sb = StringBuilder()
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            val name = parser.name?.substringAfter(':') ?: ""
            when (event) {
                XmlPullParser.START_TAG -> when (name) {
                    "si" -> { inSi = true; sb.clear() }
                    "t" -> if (inSi) inT = true
                }
                XmlPullParser.TEXT -> if (inSi && inT) sb.append(parser.text)
                XmlPullParser.END_TAG -> when (name) {
                    "t" -> inT = false
                    "si" -> { list += sb.toString(); inSi = false }
                }
            }
            event = parser.next()
        }
        return list
    }

    private fun readXlsxSheetTargets(zip: ZipFile): List<Pair<String, String>> {
        val rels = mutableMapOf<String, String>()
        zip.getEntry("xl/_rels/workbook.xml.rels")?.let { relEntry ->
            val parser = createXmlParser(zip.getInputStream(relEntry))
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name?.substringAfter(':') == "Relationship") {
                    val id = parser.getAttributeValue(null, "Id") ?: ""
                    val target = parser.getAttributeValue(null, "Target") ?: ""
                    if (id.isNotBlank() && target.isNotBlank()) {
                        val normalized = if (target.startsWith("/")) target.drop(1) else if (target.startsWith("xl/")) target else "xl/$target"
                        rels[id] = normalized
                    }
                }
                event = parser.next()
            }
        }

        val result = mutableListOf<Pair<String, String>>()
        zip.getEntry("xl/workbook.xml")?.let { wbEntry ->
            val parser = createXmlParser(zip.getInputStream(wbEntry))
            var event = parser.eventType
            while (event != XmlPullParser.END_DOCUMENT) {
                if (event == XmlPullParser.START_TAG && parser.name?.substringAfter(':') == "sheet") {
                    val name = parser.getAttributeValue(null, "name") ?: "Sheet${result.size + 1}"
                    val rId = getAttrByLocalName(parser, "id") ?: ""
                    val target = rels[rId] ?: "xl/worksheets/sheet${result.size + 1}.xml"
                    result += name to target
                }
                event = parser.next()
            }
        }
        if (result.isEmpty()) {
            zip.entries().asSequence()
                .map { it.name }
                .filter { it.startsWith("xl/worksheets/sheet") && it.endsWith(".xml") }
                .sorted()
                .forEachIndexed { idx, path -> result += "Sheet${idx + 1}" to path }
        }
        return result
    }

    private fun parseXlsxWorksheet(stream: InputStream, sharedStrings: List<String>): List<List<String>> {
        val parser = createXmlParser(stream)
        val rows = mutableListOf<List<String>>()
        var currentRow = mutableListOf<String>()
        var cellType = ""
        var cellColIndex = -1
        var cellValue = ""
        var inV = false
        var inT = false
        var event = parser.eventType

        while (event != XmlPullParser.END_DOCUMENT) {
            val name = parser.name?.substringAfter(':') ?: ""
            when (event) {
                XmlPullParser.START_TAG -> when (name) {
                    "row" -> currentRow = mutableListOf()
                    "c" -> {
                        cellType = parser.getAttributeValue(null, "t") ?: ""
                        val ref = parser.getAttributeValue(null, "r") ?: ""
                        cellColIndex = columnIndexFromCellRef(ref)
                        cellValue = ""
                    }
                    "v" -> inV = true
                    "t" -> inT = true
                }
                XmlPullParser.TEXT -> {
                    if (inV || inT) cellValue += parser.text
                }
                XmlPullParser.END_TAG -> when (name) {
                    "v" -> inV = false
                    "t" -> inT = false
                    "c" -> {
                        val resolved = when (cellType) {
                            "s" -> sharedStrings.getOrNull(cellValue.trim().toIntOrNull() ?: -1) ?: cellValue
                            "b" -> if (cellValue.trim() == "1") "TRUE" else "FALSE"
                            else -> cellValue
                        }
                        if (cellColIndex >= 0) {
                            while (currentRow.size < cellColIndex) currentRow += ""
                            currentRow += resolved
                        } else {
                            currentRow += resolved
                        }
                    }
                    "row" -> if (currentRow.any { it.isNotBlank() }) rows += currentRow.toList()
                }
            }
            event = parser.next()
        }
        return rows
    }

    private fun columnIndexFromCellRef(ref: String): Int {
        val letters = ref.takeWhile { it.isLetter() }.uppercase()
        if (letters.isEmpty()) return -1
        var col = 0
        for (ch in letters) {
            col = col * 26 + (ch - 'A' + 1)
        }
        return col - 1
    }

    fun parseOds(file: File, title: String): ParsedDocument {
        val sheets = mutableListOf<ParsedSheet>()
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("content.xml")
                ?: throw IllegalArgumentException("Invalid ODS: missing content.xml")
            val parser = createXmlParser(zip.getInputStream(entry))
            var sheetName = "Sheet1"
            val currentRows = mutableListOf<List<String>>()
            val currentRow = mutableListOf<String>()
            var repeatCols = 1
            var inP = false
            val cellText = StringBuilder()
            var event = parser.eventType

            while (event != XmlPullParser.END_DOCUMENT) {
                val localName = parser.name?.substringAfter(':') ?: ""
                when (event) {
                    XmlPullParser.START_TAG -> when (localName) {
                        "table" -> {
                            sheetName = getAttrByLocalName(parser, "name") ?: "Sheet${sheets.size + 1}"
                            currentRows.clear()
                        }
                        "table-row" -> currentRow.clear()
                        "table-cell", "covered-table-cell" -> {
                            repeatCols = (getAttrByLocalName(parser, "number-columns-repeated")?.toIntOrNull() ?: 1)
                                .coerceIn(1, 32)
                            cellText.clear()
                        }
                        "p" -> inP = true
                    }
                    XmlPullParser.TEXT -> if (inP) cellText.append(parser.text)
                    XmlPullParser.END_TAG -> when (localName) {
                        "p" -> inP = false
                        "table-cell", "covered-table-cell" -> {
                            val value = cellText.toString().trim()
                            repeat(repeatCols) {
                                currentRow += value
                            }
                        }
                        "table-row" -> {
                            val trimmedRow = currentRow.dropLastWhile { it.isBlank() }
                            if (trimmedRow.isNotEmpty()) currentRows += trimmedRow
                        }
                        "table" -> {
                            if (currentRows.isNotEmpty()) {
                                sheets += ParsedSheet(sheetName, currentRows.toList())
                            }
                        }
                    }
                }
                event = parser.next()
            }
        }
        val blocks = sheets.flatMap { sheet ->
            listOf(ParsedBlock.Heading(2, sheet.name), ParsedBlock.TableBlock(sheet.rows))
        }
        return ParsedDocument(DocFormat.ODS, title, blocks, sheets = sheets)
    }

    fun parsePptx(file: File, title: String): ParsedDocument {
        val slides = mutableListOf<ParsedSlide>()
        ZipFile(file).use { zip ->
            val slideEntries = zip.entries().asSequence()
                .map { it.name }
                .filter { Regex("^ppt/slides/slide\\d+\\.xml$").matches(it) }
                .sortedBy { Regex("\\d+").find(it)?.value?.toIntOrNull() ?: Int.MAX_VALUE }
                .toList()

            for ((idx, entryName) in slideEntries.withIndex()) {
                val entry = zip.getEntry(entryName) ?: continue
                val parser = createXmlParser(zip.getInputStream(entry))
                val paragraphs = mutableListOf<String>()
                var inP = false
                val sb = StringBuilder()
                var event = parser.eventType
                while (event != XmlPullParser.END_DOCUMENT) {
                    val name = parser.name?.substringAfter(':') ?: ""
                    when (event) {
                        XmlPullParser.START_TAG -> when (name) {
                            "p" -> { inP = true; sb.clear() }
                            "t" -> if (inP) sb.append(parser.nextText())
                            "br" -> if (inP) sb.append(" ")
                        }
                        XmlPullParser.END_TAG -> if (name == "p" && inP) {
                            val txt = sb.toString().trim()
                            if (txt.isNotEmpty()) paragraphs += txt
                            inP = false
                        }
                    }
                    event = parser.next()
                }
                val slideTitle = paragraphs.firstOrNull() ?: "Slide ${idx + 1}"
                val body = if (paragraphs.size > 1) paragraphs.drop(1) else emptyList()
                slides += ParsedSlide(idx + 1, slideTitle, body)
            }
        }
        val blocks = slides.flatMapIndexed { index, slide ->
            buildList {
                if (index > 0) add(ParsedBlock.PageBreak)
                add(ParsedBlock.Heading(2, "Slide ${slide.slideNumber}: ${slide.title}"))
                slide.bodyLines.forEach { add(ParsedBlock.BulletItem(it)) }
            }
        }
        return ParsedDocument(DocFormat.PPTX, title, blocks, slides = slides)
    }

    fun parseOdp(file: File, title: String): ParsedDocument {
        val slides = mutableListOf<ParsedSlide>()
        ZipFile(file).use { zip ->
            val entry = zip.getEntry("content.xml")
                ?: throw IllegalArgumentException("Invalid ODP: missing content.xml")
            val parser = createXmlParser(zip.getInputStream(entry))
            var inPage = false
            var slideNum = 0
            var pageName = ""
            val paragraphs = mutableListOf<String>()
            var inText = false
            val sb = StringBuilder()
            var event = parser.eventType

            while (event != XmlPullParser.END_DOCUMENT) {
                val localName = parser.name?.substringAfter(':') ?: ""
                when (event) {
                    XmlPullParser.START_TAG -> when (localName) {
                        "page" -> {
                            inPage = true
                            slideNum++
                            pageName = getAttrByLocalName(parser, "name") ?: "Slide $slideNum"
                            paragraphs.clear()
                        }
                        "p", "h" -> if (inPage) {
                            inText = true
                            sb.clear()
                        }
                        "s" -> if (inText) sb.append(' ')
                        "tab" -> if (inText) sb.append(' ')
                    }
                    XmlPullParser.TEXT -> if (inText) sb.append(parser.text)
                    XmlPullParser.END_TAG -> when (localName) {
                        "p", "h" -> if (inText) {
                            val txt = sb.toString().trim()
                            if (txt.isNotEmpty()) paragraphs += txt
                            inText = false
                        }
                        "page" -> if (inPage) {
                            val sTitle = paragraphs.firstOrNull() ?: pageName
                            val body = if (paragraphs.size > 1) paragraphs.drop(1) else emptyList()
                            slides += ParsedSlide(slideNum, sTitle, body)
                            inPage = false
                        }
                    }
                }
                event = parser.next()
            }
        }
        val blocks = slides.flatMapIndexed { index, slide ->
            buildList {
                if (index > 0) add(ParsedBlock.PageBreak)
                add(ParsedBlock.Heading(2, "Slide ${slide.slideNumber}: ${slide.title}"))
                slide.bodyLines.forEach { add(ParsedBlock.BulletItem(it)) }
            }
        }
        return ParsedDocument(DocFormat.ODP, title, blocks, slides = slides)
    }

    private fun createXmlParser(stream: InputStream): XmlPullParser {
        val factory = XmlPullParserFactory.newInstance().apply {
            isNamespaceAware = false
        }
        val parser = factory.newPullParser()
        val xmlText = stream.bufferedReader(StandardCharsets.UTF_8).readText()
        parser.setInput(StringReader(xmlText))
        return parser
    }

    private fun getAttrByLocalName(parser: XmlPullParser, localName: String): String? {
        for (i in 0 until parser.attributeCount) {
            val attrName = parser.getAttributeName(i)
            if (attrName == localName || attrName.endsWith(":$localName")) {
                return parser.getAttributeValue(i)
            }
        }
        return null
    }
}
