package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.StyleSpan
import com.example.data.model.PageFormatOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DetectedFileInfo(
    val sourceFile: File,
    val displayName: String,
    val detectedFormat: DocFormat,
    val sizeBytes: Long,
    val pdfPageCount: Int = 0,
    val supportedTargets: List<ConversionTargetOption> = emptyList()
) {
    val isSupported: Boolean get() = detectedFormat != DocFormat.UNSUPPORTED && supportedTargets.isNotEmpty()
}

sealed class ConversionHubResult {
    data class Success(
        val primaryFile: File,
        val allFiles: List<File>,
        val sourceFormat: DocFormat,
        val targetFormat: DocFormat,
        val fidelity: ConversionFidelity,
        val verificationDetail: String,
        val fidelityNote: String
    ) : ConversionHubResult()

    data class Error(val message: String) : ConversionHubResult()
}

object UniversalConverterEngine {

    suspend fun inspectPickedFile(
        context: Context,
        cachedFile: File,
        originalDisplayName: String
    ): DetectedFileInfo = withContext(Dispatchers.IO) {
        val detected = DocumentParsers.detectFormat(cachedFile, originalDisplayName)
        val pdfPages = if (detected == DocFormat.PDF) readPdfPageCount(cachedFile) else 0
        val targets = DocumentFormatRegistry.getSupportedTargets(detected)
        DetectedFileInfo(
            sourceFile = cachedFile,
            displayName = originalDisplayName,
            detectedFormat = detected,
            sizeBytes = cachedFile.length(),
            pdfPageCount = pdfPages,
            supportedTargets = targets
        )
    }

    private fun readPdfPageCount(file: File): Int {
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        return try {
            pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            renderer.pageCount
        } catch (_: Exception) {
            0
        } finally {
            try { renderer?.close() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
        }
    }

    suspend fun convertFile(
        context: Context,
        sourceInfo: DetectedFileInfo,
        targetFormat: DocFormat,
        pdfImagePageIndex: Int? = 0, // null = all pages (for PDF -> JPG/PNG)
        onProgress: (Float, String) -> Unit = { _, _ -> }
    ): ConversionHubResult = withContext(Dispatchers.IO) {
        val option = DocumentFormatRegistry.getConversionOption(sourceInfo.detectedFormat, targetFormat)
            ?: return@withContext ConversionHubResult.Error("Not supported yet")

        val exportDir = PdfEngine.getPublicExportDir(context)
        val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
        val baseTitle = sourceInfo.displayName.substringBeforeLast('.').ifBlank { "Converted" }
        val safeBase = baseTitle.replace(Regex("[^a-zA-Z0-9._-]"), "_")

        try {
            // Fast binary / direct raster paths
            if ((sourceInfo.detectedFormat == DocFormat.JPG || sourceInfo.detectedFormat == DocFormat.PNG) &&
                targetFormat == DocFormat.PDF
            ) {
                onProgress(0.35f, "Creating borderless PDF from image...")
                val outFile = File(exportDir, "${safeBase}_$timestamp.pdf")
                PdfEngine.generatePdfFromImages(
                    context = context,
                    imageUris = listOf(Uri.fromFile(sourceInfo.sourceFile)),
                    options = PageFormatOptions(),
                    outputFile = outFile
                )
                return@withContext verifySingleOutput(outFile, sourceInfo.detectedFormat, targetFormat, option)
            }

            if ((sourceInfo.detectedFormat == DocFormat.JPG && targetFormat == DocFormat.PNG) ||
                (sourceInfo.detectedFormat == DocFormat.PNG && targetFormat == DocFormat.JPG)
            ) {
                onProgress(0.4f, "Converting image format...")
                val outFile = File(exportDir, "${safeBase}_$timestamp.${targetFormat.extension}")
                val bitmap = BitmapFactory.decodeFile(sourceInfo.sourceFile.absolutePath)
                    ?: return@withContext ConversionHubResult.Error("Could not decode source image.")
                try {
                    val compressFormat = if (targetFormat == DocFormat.PNG) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
                    FileOutputStream(outFile).use { out ->
                        bitmap.compress(compressFormat, 95, out)
                    }
                } finally {
                    bitmap.recycle()
                }
                PdfEngine.scanMediaFile(context, outFile)
                return@withContext verifySingleOutput(outFile, sourceInfo.detectedFormat, targetFormat, option)
            }

            if (sourceInfo.detectedFormat == DocFormat.PDF &&
                (targetFormat == DocFormat.JPG || targetFormat == DocFormat.PNG)
            ) {
                val imgFormat = if (targetFormat == DocFormat.PNG) ImageExportFormat.PNG else ImageExportFormat.JPEG
                val targetIndices = if (pdfImagePageIndex != null && pdfImagePageIndex >= 0) {
                    setOf(pdfImagePageIndex)
                } else {
                    emptySet()
                }
                val exported = PdfEngine.exportPdfPagesAsImages(
                    context = context,
                    pdfFile = sourceInfo.sourceFile,
                    targetPageIndices = targetIndices,
                    format = imgFormat,
                    resolution = ImageDpiResolution.HIGH,
                    quality = 94
                ) { cur, total ->
                    onProgress(cur.toFloat() / total.coerceAtLeast(1), "Rendering page $cur of $total...")
                }
                if (exported.isEmpty()) {
                    return@withContext ConversionHubResult.Error("Failed to render PDF pages.")
                }
                val verifications = exported.map { OutputVerificationHelper.verifyFile(it, targetFormat.extension) }
                val failed = verifications.firstOrNull { !it.isValid }
                if (failed != null) {
                    return@withContext ConversionHubResult.Error(failed.errorMessage)
                }
                val detail = if (exported.size == 1) {
                    verifications.first().detail
                } else {
                    "${exported.size} verified ${targetFormat.displayName} images"
                }
                return@withContext ConversionHubResult.Success(
                    primaryFile = exported.first(),
                    allFiles = exported,
                    sourceFormat = sourceInfo.detectedFormat,
                    targetFormat = targetFormat,
                    fidelity = option.fidelity,
                    verificationDetail = detail,
                    fidelityNote = option.note
                )
            }

            // Parse source document
            onProgress(0.2f, "Reading ${sourceInfo.detectedFormat.displayName} content...")
            val parsed = DocumentParsers.parseFile(
                context = context,
                file = sourceInfo.sourceFile,
                format = sourceInfo.detectedFormat,
                title = baseTitle
            ) { cur, total ->
                val frac = 0.2f + 0.5f * (cur.toFloat() / total.coerceAtLeast(1))
                onProgress(frac, "Extracting page $cur of $total...")
            }

            // Fail honestly if OCR from image yielded nothing
            if ((sourceInfo.detectedFormat == DocFormat.JPG || sourceInfo.detectedFormat == DocFormat.PNG) &&
                parsed.asPlainText().let { it == "No text recognized in image" || it.isBlank() }
            ) {
                return@withContext ConversionHubResult.Error("No readable text detected in this image to export as ${targetFormat.displayName}.")
            }

            val outFile = File(exportDir, "${safeBase}_$timestamp.${targetFormat.extension}")
            onProgress(0.8f, "Building ${targetFormat.displayName} output...")

            when (targetFormat) {
                DocFormat.PDF -> renderParsedDocumentToPdf(parsed, outFile)
                DocFormat.TXT -> DocumentWriters.writeTxt(parsed, outFile)
                DocFormat.MD -> DocumentWriters.writeMarkdown(parsed, outFile)
                DocFormat.HTML -> DocumentWriters.writeHtml(parsed, outFile)
                DocFormat.RTF -> DocumentWriters.writeRtf(parsed, outFile)
                DocFormat.CSV -> DocumentWriters.writeCsv(parsed, outFile)
                DocFormat.DOCX -> DocumentWriters.writeDocx(parsed, outFile)
                DocFormat.ODT -> DocumentWriters.writeOdt(parsed, outFile)
                DocFormat.XLSX -> DocumentWriters.writeXlsx(parsed, outFile)
                DocFormat.ODS -> DocumentWriters.writeOds(parsed, outFile)
                DocFormat.PPTX -> DocumentWriters.writePptx(parsed, outFile)
                DocFormat.ODP -> DocumentWriters.writeOdp(parsed, outFile)
                DocFormat.JPG, DocFormat.PNG, DocFormat.UNSUPPORTED -> {
                    return@withContext ConversionHubResult.Error("Not supported yet")
                }
            }

            onProgress(0.95f, "Verifying generated file...")
            PdfEngine.scanMediaFile(context, outFile)
            verifySingleOutput(outFile, sourceInfo.detectedFormat, targetFormat, option)
        } catch (t: Throwable) {
            ConversionHubResult.Error(t.message ?: "Conversion failed.")
        }
    }

    private fun verifySingleOutput(
        outFile: File,
        sourceFormat: DocFormat,
        targetFormat: DocFormat,
        option: ConversionTargetOption
    ): ConversionHubResult {
        val check = OutputVerificationHelper.verifyFile(outFile, targetFormat.extension)
        return if (check.isValid) {
            ConversionHubResult.Success(
                primaryFile = outFile,
                allFiles = listOf(outFile),
                sourceFormat = sourceFormat,
                targetFormat = targetFormat,
                fidelity = option.fidelity,
                verificationDetail = check.detail,
                fidelityNote = option.note
            )
        } else {
            try {
                if (outFile.exists()) outFile.delete()
            } catch (_: Exception) {}
            ConversionHubResult.Error(check.errorMessage.ifBlank { "Output file failed verification." })
        }
    }

    private fun renderParsedDocumentToPdf(doc: ParsedDocument, outputFile: File) {
        when {
            doc.slides.isNotEmpty() -> renderSlidesToPdf(doc, outputFile)
            doc.sheets.isNotEmpty() -> renderSheetsToPdf(doc, outputFile)
            else -> renderBlocksToPdf(doc, outputFile)
        }
    }

    private fun renderBlocksToPdf(doc: ParsedDocument, outputFile: File) {
        val pdfDocument = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val margin = 48f
        val contentWidth = (pageWidth - 2 * margin).toInt()
        val maxContentBottom = pageHeight - margin - 24f

        var pageNum = 1
        var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        canvas.drawColor(Color.WHITE)
        var cursorY = margin

        fun nextPage() {
            drawPageFooter(canvas, pageWidth, pageHeight, margin, pageNum)
            pdfDocument.finishPage(page)
            pageNum++
            page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            cursorY = margin
        }

        val blocks = if (doc.blocks.isNotEmpty()) doc.blocks else listOf(ParsedBlock.Paragraph(doc.title))

        for (block in blocks) {
            when (block) {
                ParsedBlock.PageBreak -> nextPage()
                is ParsedBlock.TableBlock -> {
                    cursorY = drawTableRowsOnPdf(
                        pdfDocument = pdfDocument,
                        rows = block.rows,
                        startPage = page,
                        startY = cursorY,
                        pageWidth = pageWidth,
                        pageHeight = pageHeight,
                        margin = margin,
                        pageCounterStart = pageNum
                    ) { newPage, newCanvas, newNum ->
                        page = newPage
                        canvas = newCanvas
                        pageNum = newNum
                    }
                    cursorY += 12f
                }
                else -> {
                    val (text, sizePt, isBold, indentPx) = when (block) {
                        is ParsedBlock.Heading -> {
                            val sz = when (block.level) { 1 -> 20f; 2 -> 16f; else -> 13.5f }
                            Quad(block.text, sz, true, 0f)
                        }
                        is ParsedBlock.BulletItem -> {
                            val prefix = if (block.numberedIndex != null) "${block.numberedIndex}. " else "• "
                            Quad(prefix + block.text, 11.5f, false, 14f)
                        }
                        is ParsedBlock.Paragraph -> Quad(block.text, 11.5f, false, 0f)
                        else -> Quad("", 11.5f, false, 0f)
                    }
                    if (text.isBlank()) continue

                    val paint = TextPaint().apply {
                        isAntiAlias = true
                        textSize = sizePt
                        color = Color.parseColor("#111827")
                        typeface = Typeface.create(Typeface.SANS_SERIF, if (isBold) Typeface.BOLD else Typeface.NORMAL)
                    }
                    val layout = StaticLayout.Builder.obtain(
                        text, 0, text.length, paint, (contentWidth - indentPx).toInt().coerceAtLeast(100)
                    ).setAlignment(Layout.Alignment.ALIGN_NORMAL)
                        .setLineSpacing(2f, 1.15f)
                        .build()

                    if (cursorY + layout.height > maxContentBottom && cursorY > margin + 20f) {
                        nextPage()
                    }

                    // Draw line-by-line if a huge paragraph spans multiple pages
                    var startLine = 0
                    while (startLine < layout.lineCount) {
                        val availableH = (maxContentBottom - cursorY).toInt()
                        if (availableH < 24) {
                            nextPage()
                            continue
                        }
                        val baseLineTop = layout.getLineTop(startLine)
                        var endLine = startLine
                        while (endLine < layout.lineCount && layout.getLineBottom(endLine) - baseLineTop <= availableH) {
                            endLine++
                        }
                        if (endLine == startLine) endLine = startLine + 1
                        val sliceBottom = layout.getLineBottom(endLine - 1)
                        canvas.save()
                        canvas.translate(margin + indentPx, cursorY)
                        canvas.clipRect(0, 0, contentWidth, sliceBottom - baseLineTop + 4)
                        canvas.translate(0f, -baseLineTop.toFloat())
                        layout.draw(canvas)
                        canvas.restore()

                        cursorY += (sliceBottom - baseLineTop).toFloat()
                        startLine = endLine
                        if (startLine < layout.lineCount) {
                            nextPage()
                        }
                    }
                    cursorY += if (isBold) 8f else 10f
                }
            }
        }

        drawPageFooter(canvas, pageWidth, pageHeight, margin, pageNum)
        pdfDocument.finishPage(page)
        FileOutputStream(outputFile).use { pdfDocument.writeTo(it) }
        pdfDocument.close()
    }

    private fun renderSheetsToPdf(doc: ParsedDocument, outputFile: File) {
        val pdfDocument = PdfDocument()
        val pageWidth = 842
        val pageHeight = 595
        val margin = 36f
        var pageNum = 1

        for (sheet in doc.sheets) {
            var page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            var canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            var y = margin

            val titlePaint = Paint().apply {
                isAntiAlias = true
                textSize = 15f
                color = Color.parseColor("#0F172A")
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            canvas.drawText(sheet.name, margin, y + 14f, titlePaint)
            y += 28f

            drawTableRowsOnPdf(
                pdfDocument = pdfDocument,
                rows = sheet.rows,
                startPage = page,
                startY = y,
                pageWidth = pageWidth,
                pageHeight = pageHeight,
                margin = margin,
                pageCounterStart = pageNum
            ) { newPage, newCanvas, newNum ->
                page = newPage
                canvas = newCanvas
                pageNum = newNum
            }
            drawPageFooter(canvas, pageWidth, pageHeight, margin, pageNum)
            pdfDocument.finishPage(page)
            pageNum++
        }

        if (doc.sheets.isEmpty()) {
            val emptyPage = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
            emptyPage.canvas.drawColor(Color.WHITE)
            pdfDocument.finishPage(emptyPage)
        }
        FileOutputStream(outputFile).use { pdfDocument.writeTo(it) }
        pdfDocument.close()
    }

    private fun drawTableRowsOnPdf(
        pdfDocument: PdfDocument,
        rows: List<List<String>>,
        startPage: PdfDocument.Page,
        startY: Float,
        pageWidth: Int,
        pageHeight: Int,
        margin: Float,
        pageCounterStart: Int,
        onNewPage: (PdfDocument.Page, Canvas, Int) -> Unit
    ): Float {
        if (rows.isEmpty()) return startY
        var page = startPage
        var canvas = page.canvas
        var pageNum = pageCounterStart
        var y = startY
        val maxCols = rows.maxOf { it.size }.coerceIn(1, 10)
        val tableWidth = pageWidth - 2 * margin
        val colWidth = tableWidth / maxCols
        val rowHeight = 24f

        val borderPaint = Paint().apply {
            color = Color.parseColor("#CBD5E1")
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        val headerBgPaint = Paint().apply {
            color = Color.parseColor("#E2E8F0")
            style = Paint.Style.FILL
        }
        val cellPaint = TextPaint().apply {
            isAntiAlias = true
            textSize = 9.5f
            color = Color.parseColor("#1E293B")
        }
        val headerTextPaint = TextPaint(cellPaint).apply {
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }

        for ((rowIdx, row) in rows.withIndex()) {
            if (y + rowHeight > pageHeight - margin - 20f) {
                drawPageFooter(canvas, pageWidth, pageHeight, margin, pageNum)
                pdfDocument.finishPage(page)
                pageNum++
                page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
                canvas = page.canvas
                canvas.drawColor(Color.WHITE)
                onNewPage(page, canvas, pageNum)
                y = margin
            }
            if (rowIdx == 0) {
                canvas.drawRect(margin, y, margin + tableWidth, y + rowHeight, headerBgPaint)
            }
            for (c in 0 until maxCols) {
                val x = margin + c * colWidth
                canvas.drawRect(x, y, x + colWidth, y + rowHeight, borderPaint)
                val valStr = row.getOrElse(c) { "" }.take(40)
                val tp = if (rowIdx == 0) headerTextPaint else cellPaint
                val clipped = android.text.TextUtils.ellipsize(valStr, tp, colWidth - 8f, android.text.TextUtils.TruncateAt.END).toString()
                canvas.drawText(clipped, x + 4f, y + 15f, tp)
            }
            y += rowHeight
        }
        return y
    }

    private fun renderSlidesToPdf(doc: ParsedDocument, outputFile: File) {
        val pdfDocument = PdfDocument()
        val slideWidth = 842
        val slideHeight = 595
        val margin = 48f

        val slides = doc.slides.ifEmpty { listOf(ParsedSlide(1, doc.title, emptyList())) }
        for ((idx, slide) in slides.withIndex()) {
            val page = pdfDocument.startPage(PdfDocument.PageInfo.Builder(slideWidth, slideHeight, idx + 1).create())
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            // Subtle header accent bar
            val barPaint = Paint().apply { color = Color.parseColor("#2563EB") }
            canvas.drawRect(0f, 0f, slideWidth.toFloat(), 10f, barPaint)

            val titlePaint = TextPaint().apply {
                isAntiAlias = true
                textSize = 24f
                color = Color.parseColor("#0F172A")
                typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            }
            val titleLayout = StaticLayout.Builder.obtain(
                slide.title, 0, slide.title.length, titlePaint, (slideWidth - 2 * margin).toInt()
            ).build()
            canvas.save()
            canvas.translate(margin, 44f)
            titleLayout.draw(canvas)
            canvas.restore()

            val dividerPaint = Paint().apply {
                color = Color.parseColor("#CBD5E1")
                strokeWidth = 1.5f
            }
            val bodyStartY = 44f + titleLayout.height + 16f
            canvas.drawLine(margin, bodyStartY, slideWidth - margin, bodyStartY, dividerPaint)

            val bodyText = SpannableStringBuilder()
            for (line in slide.bodyLines) {
                val start = bodyText.length
                bodyText.append("• ").append(line).append("\n\n")
                bodyText.setSpan(StyleSpan(Typeface.BOLD), start, start + 1, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            val bodyPaint = TextPaint().apply {
                isAntiAlias = true
                textSize = 15f
                color = Color.parseColor("#334155")
            }
            if (bodyText.isNotEmpty()) {
                val bodyLayout = StaticLayout.Builder.obtain(
                    bodyText, 0, bodyText.length, bodyPaint, (slideWidth - 2 * margin).toInt()
                ).setLineSpacing(4f, 1.15f).build()
                canvas.save()
                canvas.translate(margin, bodyStartY + 20f)
                bodyLayout.draw(canvas)
                canvas.restore()
            }

            drawPageFooter(canvas, slideWidth, slideHeight, margin, idx + 1)
            pdfDocument.finishPage(page)
        }
        FileOutputStream(outputFile).use { pdfDocument.writeTo(it) }
        pdfDocument.close()
    }

    private fun drawPageFooter(canvas: Canvas, pageWidth: Int, pageHeight: Int, margin: Float, pageNum: Int) {
        val paint = Paint().apply {
            isAntiAlias = true
            textSize = 9.5f
            color = Color.parseColor("#64748B")
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("Page $pageNum", pageWidth - margin, pageHeight - 16f, paint)
    }

    private data class Quad(val text: String, val sizePt: Float, val isBold: Boolean, val indentPx: Float)
}
