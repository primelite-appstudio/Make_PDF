package com.example.util

import android.content.Context
import android.graphics.BitmapFactory
import com.example.data.model.DocumentPage
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class PageTextContent(
    val pageIndex: Int,
    val text: String,
    val paragraphs: List<String>
)

object FormatConverter {

    /**
     * Extracts text page-by-page using ML Kit OCR from a PDF file.
     */
    suspend fun extractTextByPages(
        context: Context,
        pdfFile: File,
        targetPageIndices: Set<Int> = emptySet(),
        onProgress: (Int, Int) -> Unit = { _, _ -> }
    ): List<PageTextContent> = withContext(Dispatchers.IO) {
        val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
        val renderedPages = PdfEngine.renderPdfPagesToBitmaps(context, pdfFile, scaleFactor = 2.0f)
        val results = mutableListOf<PageTextContent>()

        val totalPages = renderedPages.size
        for ((index, page) in renderedPages.withIndex()) {
            if (targetPageIndices.isNotEmpty() && !targetPageIndices.contains(index)) {
                continue
            }
            onProgress(index + 1, totalPages)

            var extractedText = ""
            val paragraphs = mutableListOf<String>()

            if (page.bitmapPath != null) {
                val bitmapFile = File(page.bitmapPath)
                if (bitmapFile.exists()) {
                    try {
                        val bitmap = BitmapFactory.decodeFile(bitmapFile.absolutePath)
                        if (bitmap != null) {
                            val image = InputImage.fromBitmap(bitmap, 0)
                            val visionText = Tasks.await(recognizer.process(image))
                            extractedText = visionText.text
                            for (block in visionText.textBlocks) {
                                val blockText = block.text.trim()
                                if (blockText.isNotBlank()) {
                                    paragraphs.add(blockText)
                                }
                            }
                            bitmap.recycle()
                        }
                    } catch (e: Exception) {
                        e.printStackTrace()
                        extractedText = "[Page ${index + 1} extraction note: ${e.message}]"
                    }
                }
            }

            if (paragraphs.isEmpty()) {
                if (extractedText.isNotBlank()) {
                    paragraphs.addAll(extractedText.split("\n\n").filter { it.isNotBlank() })
                } else {
                    paragraphs.add("Page ${index + 1}")
                }
            }

            results.add(
                PageTextContent(
                    pageIndex = index,
                    text = extractedText,
                    paragraphs = paragraphs
                )
            )
        }

        recognizer.close()
        results
    }

    /**
     * Builds a standard Microsoft Word OpenXML (.docx) file natively.
     */
    fun createDocx(
        title: String,
        pages: List<PageTextContent>,
        outputFile: File
    ): File {
        val zipOut = ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile)))

        // 1. [Content_Types].xml
        val contentTypesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>
  <Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>
</Types>""".trimIndent()
        writeZipEntry(zipOut, "[Content_Types].xml", contentTypesXml)

        // 2. _rels/.rels
        val packageRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>
</Relationships>""".trimIndent()
        writeZipEntry(zipOut, "_rels/.rels", packageRelsXml)

        // 3. word/_rels/document.xml.rels
        val docRelsXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>
</Relationships>""".trimIndent()
        writeZipEntry(zipOut, "word/_rels/document.xml.rels", docRelsXml)

        // 4. word/styles.xml
        val stylesXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:docDefaults>
    <w:rPrDefault>
      <w:rPr>
        <w:rFonts w:ascii="Calibri" w:hAnsi="Calibri"/>
        <w:sz w:val="24"/>
      </w:rPr>
    </w:rPrDefault>
  </w:docDefaults>
</w:styles>""".trimIndent()
        writeZipEntry(zipOut, "word/styles.xml", stylesXml)

        // 5. word/document.xml
        val docXml = StringBuilder()
        docXml.append("""<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">
  <w:body>
""")

        // Title Paragraph
        val safeTitle = escapeXml(title)
        docXml.append("""
    <w:p>
      <w:pPr>
        <w:jc w:val="center"/>
      </w:pPr>
      <w:r>
        <w:rPr>
          <w:b/>
          <w:sz w:val="36"/>
          <w:color w:val="1E293B"/>
        </w:rPr>
        <w:t>$safeTitle</w:t>
      </w:r>
    </w:p>
    <w:p/>
""")

        for ((idx, page) in pages.withIndex()) {
            if (idx > 0) {
                // Page break before subsequent pages
                docXml.append("""
    <w:p>
      <w:r>
        <w:br w:type="page"/>
      </w:r>
    </w:p>
""")
            }

            // Page heading
            docXml.append("""
    <w:p>
      <w:pPr>
        <w:spacing w:before="120" w:after="80"/>
      </w:pPr>
      <w:r>
        <w:rPr>
          <w:b/>
          <w:sz w:val="26"/>
          <w:color w:val="2563EB"/>
        </w:rPr>
        <w:t>Page ${page.pageIndex + 1}</w:t>
      </w:r>
    </w:p>
""")

            for (paragraph in page.paragraphs) {
                val safeText = escapeXml(paragraph)
                docXml.append("""
    <w:p>
      <w:pPr>
        <w:spacing w:after="120" w:line="276" w:lineRule="auto"/>
      </w:pPr>
      <w:r>
        <w:t>$safeText</w:t>
      </w:r>
    </w:p>
""")
            }
        }

        docXml.append("""
    <w:sectPr>
      <w:pgSz w:w="11906" w:h="16838"/>
      <w:pgMar w:top="1440" w:right="1440" w:bottom="1440" w:left="1440"/>
    </w:sectPr>
  </w:body>
</w:document>""")

        writeZipEntry(zipOut, "word/document.xml", docXml.toString())
        zipOut.close()
        return outputFile
    }

    /**
     * Converts pages into clean plain text (.txt).
     */
    fun createPlainText(
        title: String,
        pages: List<PageTextContent>,
        outputFile: File
    ): File {
        val builder = StringBuilder()
        builder.append("========================================\n")
        builder.append(title.uppercase()).append("\n")
        builder.append("Converted: ").append(SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())).append("\n")
        builder.append("Total Pages: ").append(pages.size).append("\n")
        builder.append("========================================\n\n")

        for (page in pages) {
            builder.append("----------------------------------------\n")
            builder.append("PAGE ").append(page.pageIndex + 1).append("\n")
            builder.append("----------------------------------------\n\n")
            for (p in page.paragraphs) {
                builder.append(p).append("\n\n")
            }
            builder.append("\n")
        }

        outputFile.writeText(builder.toString(), StandardCharsets.UTF_8)
        return outputFile
    }

    /**
     * Converts pages into formatted Markdown (.md).
     */
    fun createMarkdown(
        title: String,
        pages: List<PageTextContent>,
        outputFile: File
    ): File {
        val builder = StringBuilder()
        builder.append("# ").append(title).append("\n\n")
        builder.append("> *Document converted from PDF on ").append(SimpleDateFormat("MMM dd, yyyy HH:mm", Locale.getDefault()).format(Date())).append("*\n\n")
        builder.append("---\n\n")

        for (page in pages) {
            builder.append("## Page ").append(page.pageIndex + 1).append("\n\n")
            for (p in page.paragraphs) {
                if (p.startsWith("- ") || p.startsWith("* ") || p.startsWith("#")) {
                    builder.append(p).append("\n\n")
                } else {
                    builder.append(p).append("\n\n")
                }
            }
            builder.append("---\n\n")
        }

        outputFile.writeText(builder.toString(), StandardCharsets.UTF_8)
        return outputFile
    }

    /**
     * Converts pages into a responsive, beautifully styled HTML document (.html).
     */
    fun createHtml(
        title: String,
        pages: List<PageTextContent>,
        outputFile: File
    ): File {
        val safeTitle = escapeXml(title)
        val dateStr = SimpleDateFormat("MMM dd, yyyy", Locale.getDefault()).format(Date())

        val builder = StringBuilder()
        builder.append("""<!DOCTYPE html>
<html lang="en">
<head>
  <meta charset="UTF-8">
  <meta name="viewport" content="width=device-width, initial-scale=1.0">
  <title>$safeTitle</title>
  <style>
    :root {
      --bg: #F8FAFC;
      --card-bg: #FFFFFF;
      --text: #0F172A;
      --accent: #2563EB;
      --muted: #64748B;
      --border: #E2E8F0;
    }
    @media (prefers-color-scheme: dark) {
      :root {
        --bg: #0F172A;
        --card-bg: #1E293B;
        --text: #F8FAFC;
        --accent: #3B82F6;
        --muted: #94A3B8;
        --border: #334155;
      }
    }
    body {
      font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
      background-color: var(--bg);
      color: var(--text);
      line-height: 1.6;
      margin: 0;
      padding: 24px 16px;
    }
    .container {
      max-width: 800px;
      margin: 0 auto;
    }
    header {
      text-align: center;
      margin-bottom: 32px;
      padding: 24px;
      background: var(--card-bg);
      border-radius: 16px;
      border: 1px solid var(--border);
      box-shadow: 0 4px 6px -1px rgba(0, 0, 0, 0.05);
    }
    h1 {
      margin: 0 0 8px 0;
      color: var(--accent);
      font-size: 26px;
    }
    .meta {
      color: var(--muted);
      font-size: 14px;
    }
    .page-card {
      background: var(--card-bg);
      border-radius: 12px;
      border: 1px solid var(--border);
      padding: 28px;
      margin-bottom: 24px;
      box-shadow: 0 2px 4px rgba(0,0,0,0.03);
    }
    .page-badge {
      display: inline-block;
      padding: 4px 12px;
      background: rgba(37, 99, 235, 0.1);
      color: var(--accent);
      border-radius: 999px;
      font-size: 12px;
      font-weight: 700;
      margin-bottom: 16px;
      text-transform: uppercase;
    }
    p {
      margin: 0 0 16px 0;
      font-size: 15px;
      white-space: pre-wrap;
    }
    footer {
      text-align: center;
      color: var(--muted);
      font-size: 13px;
      margin-top: 32px;
    }
  </style>
</head>
<body>
  <div class="container">
    <header>
      <h1>$safeTitle</h1>
      <div class="meta">Converted from PDF • $dateStr • ${pages.size} Page(s)</div>
    </header>
""")

        for (page in pages) {
            builder.append("""
    <article class="page-card">
      <span class="page-badge">Page ${page.pageIndex + 1}</span>
""")
            for (p in page.paragraphs) {
                builder.append("      <p>").append(escapeXml(p)).append("</p>\n")
            }
            builder.append("    </article>\n")
        }

        builder.append("""
    <footer>Generated with PDF Converter Pro & Editor v1.3.0</footer>
  </div>
</body>
</html>""")

        outputFile.writeText(builder.toString(), StandardCharsets.UTF_8)
        return outputFile
    }

    /**
     * Converts tabular or structured text into CSV format (.csv).
     */
    fun createCsv(
        title: String,
        pages: List<PageTextContent>,
        outputFile: File
    ): File {
        val builder = StringBuilder()
        builder.append("\"Page\",\"Paragraph Index\",\"Extracted Text\"\n")

        for (page in pages) {
            val pageNum = page.pageIndex + 1
            for ((pIdx, p) in page.paragraphs.withIndex()) {
                val escaped = p.replace("\"", "\"\"")
                builder.append("$pageNum,${pIdx + 1},\"$escaped\"\n")
            }
        }

        outputFile.writeText(builder.toString(), StandardCharsets.UTF_8)
        return outputFile
    }

    /**
     * Converts extracted page data into structured JSON (.json).
     */
    fun createJson(
        title: String,
        pages: List<PageTextContent>,
        outputFile: File
    ): File {
        val builder = StringBuilder()
        builder.append("{\n")
        builder.append("  \"title\": \"").append(escapeJson(title)).append("\",\n")
        builder.append("  \"convertedAt\": \"").append(SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).format(Date())).append("\",\n")
        builder.append("  \"totalPages\": ").append(pages.size).append(",\n")
        builder.append("  \"pages\": [\n")

        for ((idx, page) in pages.withIndex()) {
            builder.append("    {\n")
            builder.append("      \"pageNumber\": ").append(page.pageIndex + 1).append(",\n")
            builder.append("      \"paragraphs\": [\n")
            for ((pIdx, p) in page.paragraphs.withIndex()) {
                builder.append("        \"").append(escapeJson(p)).append("\"")
                if (pIdx < page.paragraphs.size - 1) builder.append(",")
                builder.append("\n")
            }
            builder.append("      ]\n")
            builder.append("    }")
            if (idx < pages.size - 1) builder.append(",")
            builder.append("\n")
        }

        builder.append("  ]\n")
        builder.append("}\n")

        outputFile.writeText(builder.toString(), StandardCharsets.UTF_8)
        return outputFile
    }

    /**
     * Packages a collection of files into a single .zip archive.
     */
    fun createZipArchive(
        files: List<File>,
        zipOutputFile: File
    ): File {
        val zipOut = ZipOutputStream(BufferedOutputStream(FileOutputStream(zipOutputFile)))
        for (file in files) {
            if (file.exists() && file.isFile) {
                val entry = ZipEntry(file.name)
                zipOut.putNextEntry(entry)
                file.inputStream().use { input ->
                    input.copyTo(zipOut)
                }
                zipOut.closeEntry()
            }
        }
        zipOut.close()
        return zipOutputFile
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

    private fun escapeJson(str: String): String {
        return str.replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\b", "\\b")
            .replace("\u000C", "\\f")
            .replace("\n", "\\n")
            .replace("\r", "\\r")
            .replace("\t", "\\t")
    }
}
