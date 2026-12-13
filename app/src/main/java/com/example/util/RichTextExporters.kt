package com.example.util

import android.content.Context
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.AbsoluteSizeSpan
import android.text.style.AlignmentSpan
import android.text.style.BackgroundColorSpan
import android.text.style.ForegroundColorSpan
import android.text.style.StrikethroughSpan
import android.text.style.StyleSpan
import android.text.style.TypefaceSpan
import android.text.style.UnderlineSpan
import com.example.data.model.PageFormatOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class RichExportResult(
    val file: File,
    val pageCount: Int,
    val verificationDetail: String
)

object RichTextExporters {

    suspend fun exportToPdf(
        context: Context,
        title: String,
        doc: RichDocument,
        options: PageFormatOptions,
        outputFile: File
    ): RichExportResult = withContext(Dispatchers.IO) {
        val textContent = doc.text.ifBlank { title.ifBlank { "Untitled Document" } }
        val effectiveDoc = if (doc.text.isBlank()) doc.copy(text = textContent) else doc

        val (pageWidth, pageHeight) = PdfEngine.getPageDimensions(options.pageSizeName, options.isLandscape)
        val margin = options.marginPt.coerceIn(0, 108)
        val printableWidth = (pageWidth - 2 * margin).coerceAtLeast(200)
        val printableHeight = (pageHeight - 2 * margin - 60).coerceAtLeast(300)

        val defaultTextColor = try {
            Color.parseColor(options.textColorHex)
        } catch (_: Exception) {
            Color.BLACK
        }

        val spannable = buildAndroidSpannable(effectiveDoc, options, defaultTextColor)
        val basePaint = TextPaint().apply {
            isAntiAlias = true
            textSize = options.fontSize
            color = defaultTextColor
            typeface = when (options.fontFamily) {
                "Serif" -> Typeface.SERIF
                "Monospace" -> Typeface.MONOSPACE
                else -> Typeface.SANS_SERIF
            }
        }

        val defaultAlign = when (options.textAlignment) {
            "Center" -> Layout.Alignment.ALIGN_CENTER
            "Right" -> Layout.Alignment.ALIGN_OPPOSITE
            else -> Layout.Alignment.ALIGN_NORMAL
        }

        val staticLayout = StaticLayout.Builder.obtain(
            spannable,
            0,
            spannable.length,
            basePaint,
            printableWidth
        ).setAlignment(defaultAlign)
            .setLineSpacing(0f, options.lineSpacingMultiplier)
            .setIncludePad(true)
            .build()

        val lineCount = staticLayout.lineCount
        val pageLines = mutableListOf<Pair<Int, Int>>()
        var currentY = 0
        var startLine = 0
        for (i in 0 until lineCount) {
            val lineBottom = staticLayout.getLineBottom(i)
            if (lineBottom - currentY > printableHeight && i > startLine) {
                pageLines.add(Pair(startLine, i - 1))
                startLine = i
                currentY = staticLayout.getLineTop(i)
            }
        }
        if (startLine < lineCount) {
            pageLines.add(Pair(startLine, lineCount - 1))
        }
        val totalPages = pageLines.size.coerceAtLeast(1)
        val pdfDocument = PdfDocument()

        for (pageIndex in 0 until totalPages) {
            val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageIndex + 1).create()
            val page = pdfDocument.startPage(pageInfo)
            val canvas = page.canvas

            PdfEngine.drawPaperBackground(canvas, pageWidth, pageHeight, options)

            if (options.watermarkText.isNotBlank()) {
                PdfEngine.drawWatermark(
                    canvas = canvas,
                    width = pageWidth,
                    height = pageHeight,
                    text = options.watermarkText,
                    opacity = options.watermarkOpacity,
                    fontSize = options.watermarkFontSize,
                    colorHex = options.watermarkColorHex,
                    isTiled = options.watermarkTiled
                )
            }

            if (options.headerText.isNotBlank()) {
                val headerPaint = Paint().apply {
                    isAntiAlias = true
                    textSize = 10f
                    color = defaultTextColor
                    alpha = 150
                }
                canvas.drawText(options.headerText, margin.toFloat(), (margin / 2 + 10).toFloat(), headerPaint)
                canvas.drawLine(
                    margin.toFloat(),
                    (margin / 2 + 18).toFloat(),
                    (pageWidth - margin).toFloat(),
                    (margin / 2 + 18).toFloat(),
                    headerPaint
                )
            }

            canvas.save()
            val topOffset = margin.toFloat() + 20f
            canvas.translate(margin.toFloat(), topOffset)
            if (pageLines.isNotEmpty() && pageIndex < pageLines.size) {
                val (lineStart, lineEnd) = pageLines[pageIndex]
                val startY = staticLayout.getLineTop(lineStart)
                val endY = staticLayout.getLineBottom(lineEnd)
                canvas.clipRect(0, 0, printableWidth, endY - startY + 10)
                canvas.translate(0f, -startY.toFloat())
                staticLayout.draw(canvas)
            }
            canvas.restore()

            val footerText = options.footerText
                .replace("{page}", "${pageIndex + 1}")
                .replace("{total}", "$totalPages")
            if (footerText.isNotBlank()) {
                val footerPaint = Paint().apply {
                    isAntiAlias = true
                    textSize = 10f
                    color = defaultTextColor
                    alpha = 180
                }
                val bounds = Rect()
                footerPaint.getTextBounds(footerText, 0, footerText.length, bounds)
                canvas.drawText(
                    footerText,
                    (pageWidth - margin - bounds.width()).toFloat(),
                    (pageHeight - margin / 2).toFloat(),
                    footerPaint
                )
            }

            pdfDocument.finishPage(page)
        }

        FileOutputStream(outputFile).use { out ->
            pdfDocument.writeTo(out)
        }
        pdfDocument.close()
        PdfEngine.scanMediaFile(context, outputFile)

        val check = OutputVerificationHelper.verifyFile(outputFile, "pdf")
        if (!check.isValid) {
            try { outputFile.delete() } catch (_: Exception) {}
            throw IllegalStateException(check.errorMessage)
        }
        RichExportResult(outputFile, totalPages, check.detail)
    }

    private fun buildAndroidSpannable(
        doc: RichDocument,
        options: PageFormatOptions,
        defaultTextColor: Int
    ): SpannableStringBuilder {
        val sb = SpannableStringBuilder(doc.text)
        val ranges = doc.paragraphRanges()

        for ((pIdx, range) in ranges.withIndex()) {
            val start = range.first
            val end = (range.last + 1).coerceAtMost(sb.length)
            if (end <= start) continue
            val fmt = doc.paragraphFormats[pIdx]
            val align = when (fmt?.alignment) {
                RichAlignment.CENTER -> Layout.Alignment.ALIGN_CENTER
                RichAlignment.RIGHT -> Layout.Alignment.ALIGN_OPPOSITE
                RichAlignment.LEFT, RichAlignment.JUSTIFY -> Layout.Alignment.ALIGN_NORMAL
                null -> when (options.textAlignment) {
                    "Center" -> Layout.Alignment.ALIGN_CENTER
                    "Right" -> Layout.Alignment.ALIGN_OPPOSITE
                    else -> Layout.Alignment.ALIGN_NORMAL
                }
            }
            sb.setSpan(AlignmentSpan.Standard(align), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            if (fmt != null && fmt.heading != HeadingLevel.BODY) {
                sb.setSpan(StyleSpan(Typeface.BOLD), start, end, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                sb.setSpan(
                    AbsoluteSizeSpan((options.fontSize * fmt.heading.scale).toInt(), true),
                    start,
                    end,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        }

        for (span in doc.spans) {
            val s = span.start.coerceIn(0, sb.length)
            val e = span.end.coerceIn(0, sb.length)
            if (e <= s) continue
            val style = when {
                span.bold && span.italic -> Typeface.BOLD_ITALIC
                span.bold -> Typeface.BOLD
                span.italic -> Typeface.ITALIC
                else -> Typeface.NORMAL
            }
            if (style != Typeface.NORMAL) {
                sb.setSpan(StyleSpan(style), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (span.underline) {
                sb.setSpan(UnderlineSpan(), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            if (span.strikethrough) {
                sb.setSpan(StrikethroughSpan(), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            span.fontFamily?.let { fam ->
                val androidFam = when (fam) {
                    "Serif" -> "serif"
                    "Monospace" -> "monospace"
                    else -> "sans-serif"
                }
                sb.setSpan(TypefaceSpan(androidFam), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            span.fontSizePt?.let { sz ->
                sb.setSpan(AbsoluteSizeSpan(sz.toInt(), true), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            sb.setSpan(
                ForegroundColorSpan(span.textColorArgb ?: defaultTextColor),
                s,
                e,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
            span.highlightColorArgb?.let { hl ->
                sb.setSpan(BackgroundColorSpan(hl), s, e, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
        }
        return sb
    }

    fun exportToDocx(
        title: String,
        doc: RichDocument,
        options: PageFormatOptions,
        outputFile: File
    ): RichExportResult {
        val effectiveText = doc.text.ifBlank { title.ifBlank { "Untitled Document" } }
        val effectiveDoc = if (doc.text.isBlank()) doc.copy(text = effectiveText) else doc
        val paragraphs = effectiveDoc.paragraphRanges()

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { zipOut ->
            writeZipEntry(
                zipOut,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-officedocument.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>"""
            )
            writeZipEntry(
                zipOut,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>"""
            )
            writeZipEntry(
                zipOut,
                "word/_rels/document.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>"""
            )
            writeZipEntry(
                zipOut,
                "word/styles.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri"/><w:sz w:val="24"/></w:rPr></w:rPrDefault></w:docDefaults>
  <w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:rPr><w:b/><w:sz w:val="40"/></w:rPr></w:style>
  <w:style w:type="paragraph" w:styleId="Heading2"><w:name w:val="heading 2"/><w:rPr><w:b/><w:sz w:val="32"/></w:rPr></w:style>
  <w:style w:type="paragraph" w:styleId="Heading3"><w:name w:val="heading 3"/><w:rPr><w:b/><w:sz w:val="26"/></w:rPr></w:style>
</w:styles>"""
            )

            val body = StringBuilder()
            for ((pIdx, range) in paragraphs.withIndex()) {
                val pStart = range.first
                val pEnd = (range.last + 1).coerceAtMost(effectiveDoc.text.length)
                val pFmt = effectiveDoc.paragraphFormats[pIdx] ?: RichParagraphFormat()
                val jc = when (pFmt.alignment) {
                    RichAlignment.CENTER -> "center"
                    RichAlignment.RIGHT -> "right"
                    RichAlignment.JUSTIFY -> "both"
                    RichAlignment.LEFT -> "left"
                }
                val styleTag = when (pFmt.heading) {
                    HeadingLevel.H1 -> "<w:pStyle w:val=\"Heading1\"/>"
                    HeadingLevel.H2 -> "<w:pStyle w:val=\"Heading2\"/>"
                    HeadingLevel.H3 -> "<w:pStyle w:val=\"Heading3\"/>"
                    HeadingLevel.BODY -> ""
                }

                body.append("<w:p><w:pPr>$styleTag<w:jc w:val=\"$jc\"/><w:spacing w:after=\"120\"/></w:pPr>")
                if (pEnd <= pStart) {
                    body.append("</w:p>\n")
                    continue
                }

                // Collect boundary points inside [pStart, pEnd]
                val boundaries = sortedSetOf(pStart, pEnd)
                for (span in effectiveDoc.spans) {
                    if (span.end > pStart && span.start < pEnd) {
                        boundaries += maxOf(span.start, pStart)
                        boundaries += minOf(span.end, pEnd)
                    }
                }
                val pts = boundaries.toList()
                for (k in 0 until pts.size - 1) {
                    val segStart = pts[k]
                    val segEnd = pts[k + 1]
                    if (segEnd <= segStart) continue
                    val segText = effectiveDoc.text.substring(segStart, segEnd)
                    val activeSpans = effectiveDoc.spans.filter { it.start <= segStart && it.end >= segEnd }

                    val isBold = (pFmt.heading != HeadingLevel.BODY) || activeSpans.any { it.bold }
                    val isItalic = activeSpans.any { it.italic }
                    val isUnderline = activeSpans.any { it.underline }
                    val isStrike = activeSpans.any { it.strikethrough }
                    val fontFam = activeSpans.lastOrNull { it.fontFamily != null }?.fontFamily ?: options.fontFamily
                    val fontSize = activeSpans.lastOrNull { it.fontSizePt != null }?.fontSizePt
                        ?: (options.fontSize * pFmt.heading.scale)
                    val textColor = activeSpans.lastOrNull { it.textColorArgb != null }?.textColorArgb
                    val hlColor = activeSpans.lastOrNull { it.highlightColorArgb != null }?.highlightColorArgb

                    val rPr = StringBuilder("<w:rPr>")
                    val wordFont = when (fontFam) {
                        "Serif" -> "Georgia"
                        "Monospace" -> "Courier New"
                        else -> "Calibri"
                    }
                    rPr.append("<w:rFonts w:ascii=\"$wordFont\" w:hAnsi=\"$wordFont\"/>")
                    if (isBold) rPr.append("<w:b/>")
                    if (isItalic) rPr.append("<w:i/>")
                    if (isUnderline) rPr.append("<w:u w:val=\"single\"/>")
                    if (isStrike) rPr.append("<w:strike/>")
                    rPr.append("<w:sz w:val=\"${(fontSize * 2).toInt()}\"/>")
                    textColor?.let { argb ->
                        val hex = String.format("%06X", argb and 0xFFFFFF)
                        rPr.append("<w:color w:val=\"$hex\"/>")
                    }
                    hlColor?.let { argb ->
                        val hex = String.format("%06X", argb and 0xFFFFFF)
                        rPr.append("<w:shd w:val=\"clear\" w:color=\"auto\" w:fill=\"$hex\"/>")
                    }
                    rPr.append("</w:rPr>")

                    body.append("<w:r>$rPr<w:t xml:space=\"preserve\">${escapeXml(segText)}</w:t></w:r>")
                }
                body.append("</w:p>\n")
            }

            val docXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
$body
    <w:sectPr><w:pgSz w:w="11906" w:h="16838"/><w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440"/></w:sectPr>
  </w:body>
</w:document>"""
            writeZipEntry(zipOut, "word/document.xml", docXml)
        }

        val check = OutputVerificationHelper.verifyFile(outputFile, "docx")
        if (!check.isValid) {
            try { outputFile.delete() } catch (_: Exception) {}
            throw IllegalStateException(check.errorMessage)
        }
        return RichExportResult(outputFile, paragraphs.size.coerceAtLeast(1), check.detail)
    }

    fun exportToTxt(
        title: String,
        doc: RichDocument,
        outputFile: File
    ): RichExportResult {
        val text = doc.text.ifBlank { title.ifBlank { "Untitled Document" } }
        outputFile.writeText(text, StandardCharsets.UTF_8)
        val check = OutputVerificationHelper.verifyFile(outputFile, "txt")
        if (!check.isValid) {
            try { outputFile.delete() } catch (_: Exception) {}
            throw IllegalStateException(check.errorMessage)
        }
        return RichExportResult(outputFile, 1, check.detail)
    }

    private fun writeZipEntry(zipOut: ZipOutputStream, entryName: String, content: String) {
        val entry = ZipEntry(entryName)
        zipOut.putNextEntry(entry)
        zipOut.write(content.toByteArray(StandardCharsets.UTF_8))
        zipOut.closeEntry()
    }

    private fun escapeXml(str: String): String {
        return str.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
