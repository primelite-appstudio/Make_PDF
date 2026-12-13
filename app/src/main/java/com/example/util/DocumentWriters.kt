package com.example.util

import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writers for OpenDocument (ODT/ODS/ODP), OpenXML (DOCX/XLSX/PPTX), RTF, HTML, MD, TXT, and CSV.
 * PDF and Bitmap image writers are handled via Android canvas/PdfDocument in UniversalConverterEngine.
 */
object DocumentWriters {

    fun writeTxt(doc: ParsedDocument, outputFile: File): File {
        val text = doc.asPlainText().ifBlank { doc.title }
        outputFile.writeText(text, StandardCharsets.UTF_8)
        return outputFile
    }

    fun writeMarkdown(doc: ParsedDocument, outputFile: File): File {
        val sb = StringBuilder()
        if (doc.sheets.isNotEmpty()) {
            sb.append("# ").append(doc.title).append("\n\n")
            for (sheet in doc.sheets) {
                if (doc.sheets.size > 1) sb.append("## ").append(sheet.name).append("\n\n")
                appendMarkdownTable(sb, sheet.rows)
                sb.append("\n")
            }
        } else if (doc.slides.isNotEmpty()) {
            sb.append("# ").append(doc.title).append("\n\n")
            for (slide in doc.slides) {
                sb.append("## Slide ").append(slide.slideNumber).append(": ").append(slide.title).append("\n\n")
                for (line in slide.bodyLines) {
                    sb.append("- ").append(line).append("\n")
                }
                sb.append("\n---\n\n")
            }
        } else {
            for (block in doc.blocks) {
                when (block) {
                    is ParsedBlock.Heading -> sb.append("#".repeat(block.level.coerceIn(1, 3))).append(" ").append(block.text).append("\n\n")
                    is ParsedBlock.Paragraph -> sb.append(block.text).append("\n\n")
                    is ParsedBlock.BulletItem -> {
                        val prefix = if (block.numberedIndex != null) "${block.numberedIndex}. " else "- "
                        sb.append(prefix).append(block.text).append("\n")
                    }
                    is ParsedBlock.TableBlock -> {
                        appendMarkdownTable(sb, block.rows)
                        sb.append("\n")
                    }
                    ParsedBlock.PageBreak -> sb.append("\n---\n\n")
                }
            }
        }
        outputFile.writeText(sb.toString().ifBlank { "# ${doc.title}\n" }, StandardCharsets.UTF_8)
        return outputFile
    }

    private fun appendMarkdownTable(sb: StringBuilder, rows: List<List<String>>) {
        if (rows.isEmpty()) return
        val maxCols = rows.maxOf { it.size }.coerceAtLeast(1)
        val header = rows.first()
        sb.append("| ")
        for (c in 0 until maxCols) sb.append(header.getOrElse(c) { "" }.replace("|", "\\|")).append(" | ")
        sb.append("\n| ")
        for (c in 0 until maxCols) sb.append("--- | ")
        sb.append("\n")
        for (row in rows.drop(1)) {
            sb.append("| ")
            for (c in 0 until maxCols) sb.append(row.getOrElse(c) { "" }.replace("|", "\\|")).append(" | ")
            sb.append("\n")
        }
    }

    fun writeHtml(doc: ParsedDocument, outputFile: File): File {
        val sb = StringBuilder()
        sb.append(
            """<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="UTF-8">
<meta name="viewport" content="width=device-width, initial-scale=1.0">
<title>${escapeXml(doc.title)}</title>
<style>
  body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; max-width: 860px; margin: 24px auto; padding: 0 16px; line-height: 1.6; color: #1E293B; background: #F8FAFC; }
  .card { background: #FFFFFF; padding: 24px; border-radius: 12px; border: 1px solid #E2E8F0; margin-bottom: 16px; }
  table { width: 100%; border-collapse: collapse; margin: 16px 0; }
  th, td { border: 1px solid #CBD5E1; padding: 8px 10px; text-align: left; font-size: 14px; }
  th { background: #F1F5F9; font-weight: 600; }
  h1, h2, h3 { color: #0F172A; }
</style>
</head>
<body>
"""
        )
        if (doc.sheets.isNotEmpty()) {
            sb.append("<h1>").append(escapeXml(doc.title)).append("</h1>\n")
            for (sheet in doc.sheets) {
                sb.append("<div class=\"card\"><h2>").append(escapeXml(sheet.name)).append("</h2>\n")
                appendHtmlTable(sb, sheet.rows)
                sb.append("</div>\n")
            }
        } else if (doc.slides.isNotEmpty()) {
            sb.append("<h1>").append(escapeXml(doc.title)).append("</h1>\n")
            for (slide in doc.slides) {
                sb.append("<div class=\"card\"><h2>Slide ${slide.slideNumber}: ").append(escapeXml(slide.title)).append("</h2><ul>\n")
                for (line in slide.bodyLines) {
                    sb.append("<li>").append(escapeXml(line)).append("</li>\n")
                }
                sb.append("</ul></div>\n")
            }
        } else {
            sb.append("<div class=\"card\">\n")
            for (block in doc.blocks) {
                when (block) {
                    is ParsedBlock.Heading -> {
                        val tag = "h${block.level.coerceIn(1, 3)}"
                        sb.append("<$tag>").append(escapeXml(block.text)).append("</$tag>\n")
                    }
                    is ParsedBlock.Paragraph -> sb.append("<p>").append(escapeXml(block.text)).append("</p>\n")
                    is ParsedBlock.BulletItem -> sb.append("<ul><li>").append(escapeXml(block.text)).append("</li></ul>\n")
                    is ParsedBlock.TableBlock -> appendHtmlTable(sb, block.rows)
                    ParsedBlock.PageBreak -> sb.append("<hr/>\n")
                }
            }
            sb.append("</div>\n")
        }
        sb.append("</body>\n</html>")
        outputFile.writeText(sb.toString(), StandardCharsets.UTF_8)
        return outputFile
    }

    private fun appendHtmlTable(sb: StringBuilder, rows: List<List<String>>) {
        if (rows.isEmpty()) return
        sb.append("<table><thead><tr>")
        for (cell in rows.first()) sb.append("<th>").append(escapeXml(cell)).append("</th>")
        sb.append("</tr></thead><tbody>\n")
        for (row in rows.drop(1)) {
            sb.append("<tr>")
            for (cell in row) sb.append("<td>").append(escapeXml(cell)).append("</td>")
            sb.append("</tr>\n")
        }
        sb.append("</tbody></table>\n")
    }

    fun writeRtf(doc: ParsedDocument, outputFile: File): File {
        val sb = StringBuilder()
        sb.append("{\\rtf1\\ansi\\deff0{\\fonttbl{\\f0 Calibri;}}\\fs24 ")
        val blocksToWrite = if (doc.blocks.isNotEmpty()) doc.blocks else listOf(ParsedBlock.Paragraph(doc.asPlainText()))
        for (block in blocksToWrite) {
            when (block) {
                is ParsedBlock.Heading -> {
                    val fs = when (block.level) {
                        1 -> 36
                        2 -> 30
                        else -> 26
                    }
                    sb.append("\\pard\\b\\fs$fs ").append(escapeRtf(block.text)).append("\\b0\\fs24\\par\n")
                }
                is ParsedBlock.Paragraph -> {
                    sb.append("\\pard ").append(escapeRtf(block.text)).append("\\par\n")
                }
                is ParsedBlock.BulletItem -> {
                    val prefix = if (block.numberedIndex != null) "${block.numberedIndex}. " else "\\bullet  "
                    sb.append("\\pard\\li360 ").append(prefix).append(escapeRtf(block.text)).append("\\par\n")
                }
                is ParsedBlock.TableBlock -> {
                    for (row in block.rows) {
                        sb.append("\\pard ").append(escapeRtf(row.joinToString(" | "))).append("\\par\n")
                    }
                }
                ParsedBlock.PageBreak -> sb.append("\\page\n")
            }
        }
        sb.append("}")
        outputFile.writeText(sb.toString(), StandardCharsets.UTF_8)
        return outputFile
    }

    private fun escapeRtf(text: String): String {
        val sb = StringBuilder()
        for (ch in text) {
            when {
                ch == '\\' -> sb.append("\\\\")
                ch == '{' -> sb.append("\\{")
                ch == '}' -> sb.append("\\}")
                ch == '\n' -> sb.append("\\line ")
                ch == '\t' -> sb.append("\\tab ")
                ch.code > 127 -> sb.append("\\u${ch.code}?")
                else -> sb.append(ch)
            }
        }
        return sb.toString()
    }

    fun writeCsv(doc: ParsedDocument, outputFile: File): File {
        val rows = when {
            doc.sheets.isNotEmpty() -> doc.sheets.first().rows
            doc.blocks.any { it is ParsedBlock.TableBlock } ->
                doc.blocks.filterIsInstance<ParsedBlock.TableBlock>().first().rows
            else -> {
                val out = mutableListOf(listOf("Section", "Content"))
                var section = doc.title
                for (block in doc.blocks) {
                    when (block) {
                        is ParsedBlock.Heading -> section = block.text
                        is ParsedBlock.Paragraph -> block.text.lines().filter { it.isNotBlank() }.forEach {
                            out += listOf(section, it.trim())
                        }
                        is ParsedBlock.BulletItem -> out += listOf(section, block.text)
                        else -> Unit
                    }
                }
                out
            }
        }
        val csvText = rows.joinToString("\n") { row ->
            row.joinToString(",") { cell -> "\"${cell.replace("\"", "\"\"")}\"" }
        }.ifBlank { "\"Document\"\n\"${doc.title.replace("\"", "\"\"")}\"" }
        outputFile.writeText(csvText, StandardCharsets.UTF_8)
        return outputFile
    }

    fun writeDocx(doc: ParsedDocument, outputFile: File): File {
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
  <w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Calibri" w:hAnsi="Calibri"/><w:sz w:val="22"/></w:rPr></w:rPrDefault></w:docDefaults>
  <w:style w:type="paragraph" w:styleId="Heading1"><w:name w:val="heading 1"/><w:rPr><w:b/><w:sz w:val="36"/></w:rPr></w:style>
  <w:style w:type="paragraph" w:styleId="Heading2"><w:name w:val="heading 2"/><w:rPr><w:b/><w:sz w:val="30"/></w:rPr></w:style>
  <w:style w:type="paragraph" w:styleId="Heading3"><w:name w:val="heading 3"/><w:rPr><w:b/><w:sz w:val="26"/></w:rPr></w:style>
</w:styles>"""
            )

            val body = StringBuilder()
            val blocks = effectiveBlocks(doc)
            for (block in blocks) {
                when (block) {
                    is ParsedBlock.Heading -> {
                        val sz = when (block.level) { 1 -> 36; 2 -> 30; else -> 26 }
                        val styleId = "Heading${block.level.coerceIn(1, 3)}"
                        body.append("<w:p><w:pPr><w:pStyle w:val=\"$styleId\"/><w:spacing w:before=\"160\" w:after=\"80\"/></w:pPr><w:r><w:rPr><w:b/><w:sz w:val=\"$sz\"/></w:rPr><w:t xml:space=\"preserve\">${escapeXml(block.text)}</w:t></w:r></w:p>\n")
                    }
                    is ParsedBlock.Paragraph -> {
                        body.append("<w:p><w:pPr><w:spacing w:after=\"120\"/></w:pPr><w:r><w:t xml:space=\"preserve\">${escapeXml(block.text)}</w:t></w:r></w:p>\n")
                    }
                    is ParsedBlock.BulletItem -> {
                        val prefix = if (block.numberedIndex != null) "${block.numberedIndex}. " else "• "
                        body.append("<w:p><w:pPr><w:ind w:left=\"420\"/><w:spacing w:after=\"80\"/></w:pPr><w:r><w:t xml:space=\"preserve\">${escapeXml(prefix + block.text)}</w:t></w:r></w:p>\n")
                    }
                    is ParsedBlock.TableBlock -> {
                        body.append("<w:tbl><w:tblPr><w:tblBorders><w:top w:val=\"single\" w:sz=\"4\" w:color=\"CCCCCC\"/><w:bottom w:val=\"single\" w:sz=\"4\" w:color=\"CCCCCC\"/><w:left w:val=\"single\" w:sz=\"4\" w:color=\"CCCCCC\"/><w:right w:val=\"single\" w:sz=\"4\" w:color=\"CCCCCC\"/><w:insideH w:val=\"single\" w:sz=\"4\" w:color=\"CCCCCC\"/><w:insideV w:val=\"single\" w:sz=\"4\" w:color=\"CCCCCC\"/></w:tblBorders></w:tblPr>")
                        for (row in block.rows) {
                            body.append("<w:tr>")
                            for (cell in row) {
                                body.append("<w:tc><w:p><w:r><w:t xml:space=\"preserve\">${escapeXml(cell)}</w:t></w:r></w:p></w:tc>")
                            }
                            body.append("</w:tr>")
                        }
                        body.append("</w:tbl>\n")
                    }
                    ParsedBlock.PageBreak -> {
                        body.append("<w:p><w:r><w:br w:type=\"page\"/></w:r></w:p>\n")
                    }
                }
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
        return outputFile
    }

    fun writeOdt(doc: ParsedDocument, outputFile: File): File {
        val mimetype = "application/vnd.oasis.opendocument.text"
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { zipOut ->
            writeStoredZipEntry(zipOut, "mimetype", mimetype)
            writeZipEntry(
                zipOut,
                "META-INF/manifest.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.2">
  <manifest:file-entry manifest:full-path="/" manifest:version="1.2" manifest:media-type="$mimetype"/>
  <manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/>
  <manifest:file-entry manifest:full-path="styles.xml" manifest:media-type="text/xml"/>
</manifest:manifest>"""
            )
            writeZipEntry(
                zipOut,
                "styles.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<office:document-styles xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" office:version="1.2"/>"""
            )
            val body = StringBuilder()
            for (block in effectiveBlocks(doc)) {
                when (block) {
                    is ParsedBlock.Heading -> {
                        body.append("<text:h text:outline-level=\"${block.level.coerceIn(1, 3)}\">${escapeXml(block.text)}</text:h>\n")
                    }
                    is ParsedBlock.Paragraph -> {
                        body.append("<text:p>${escapeXml(block.text)}</text:p>\n")
                    }
                    is ParsedBlock.BulletItem -> {
                        val prefix = if (block.numberedIndex != null) "${block.numberedIndex}. " else "• "
                        body.append("<text:list><text:list-item><text:p>${escapeXml(prefix + block.text)}</text:p></text:list-item></text:list>\n")
                    }
                    is ParsedBlock.TableBlock -> {
                        val maxCols = block.rows.maxOfOrNull { it.size } ?: 1
                        body.append("<table:table><table:table-column table:number-columns-repeated=\"$maxCols\"/>")
                        for (row in block.rows) {
                            body.append("<table:table-row>")
                            for (cell in row) {
                                body.append("<table:table-cell office:value-type=\"string\"><text:p>${escapeXml(cell)}</text:p></table:table-cell>")
                            }
                            body.append("</table:table-row>")
                        }
                        body.append("</table:table>\n")
                    }
                    ParsedBlock.PageBreak -> body.append("<text:p>---</text:p>\n")
                }
            }
            val contentXml = """<?xml version="1.0" encoding="UTF-8"?>
<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
  xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
  xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0"
  office:version="1.2">
  <office:body>
    <office:text>
$body
    </office:text>
  </office:body>
</office:document-content>"""
            writeZipEntry(zipOut, "content.xml", contentXml)
        }
        return outputFile
    }

    fun writeXlsx(doc: ParsedDocument, outputFile: File): File {
        val sheets = if (doc.sheets.isNotEmpty()) {
            doc.sheets
        } else {
            val rows = doc.blocks.filterIsInstance<ParsedBlock.TableBlock>().firstOrNull()?.rows
                ?: listOf(listOf("Document", "Content")) + doc.asPlainText().lines()
                    .filter { it.isNotBlank() }
                    .mapIndexed { idx, line -> listOf("Line ${idx + 1}", line) }
            listOf(ParsedSheet(doc.title.take(28).ifBlank { "Sheet1" }, rows))
        }

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { zipOut ->
            val sheetOverrides = sheets.indices.joinToString("\n") { i ->
                """  <Override PartName="/xl/worksheets/sheet${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>"""
            }
            writeZipEntry(
                zipOut,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-officedocument.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>
$sheetOverrides
</Types>"""
            )
            writeZipEntry(
                zipOut,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>
</Relationships>"""
            )
            val wbRels = sheets.indices.joinToString("\n") { i ->
                """  <Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet${i + 1}.xml"/>"""
            }
            writeZipEntry(
                zipOut,
                "xl/_rels/workbook.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
$wbRels
</Relationships>"""
            )
            val sheetDefs = sheets.mapIndexed { i, s ->
                val cleanName = escapeXml(s.name.replace(Regex("[\\\\/?*\\[\\]:]"), "_").take(31).ifBlank { "Sheet${i + 1}" })
                """    <sheet name="$cleanName" sheetId="${i + 1}" r:id="rId${i + 1}"/>"""
            }.joinToString("\n")
            writeZipEntry(
                zipOut,
                "xl/workbook.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">
  <sheets>
$sheetDefs
  </sheets>
</workbook>"""
            )
            for ((sheetIdx, sheet) in sheets.withIndex()) {
                val sheetBody = StringBuilder()
                for ((rowIdx, row) in sheet.rows.withIndex()) {
                    sheetBody.append("<row r=\"${rowIdx + 1}\">")
                    for ((colIdx, cellValue) in row.withIndex()) {
                        val ref = "${columnLetters(colIdx)}${rowIdx + 1}"
                        val numVal = cellValue.toDoubleOrNull()
                        if (numVal != null && cellValue.isNotBlank() && !cellValue.startsWith("0")) {
                            sheetBody.append("<c r=\"$ref\"><v>${escapeXml(cellValue)}</v></c>")
                        } else {
                            sheetBody.append("<c r=\"$ref\" t=\"inlineStr\"><is><t>${escapeXml(cellValue)}</t></is></c>")
                        }
                    }
                    sheetBody.append("</row>\n")
                }
                writeZipEntry(
                    zipOut,
                    "xl/worksheets/sheet${sheetIdx + 1}.xml",
                    """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">
  <sheetData>
$sheetBody
  </sheetData>
</worksheet>"""
                )
            }
        }
        return outputFile
    }

    fun writeOds(doc: ParsedDocument, outputFile: File): File {
        val mimetype = "application/vnd.oasis.opendocument.spreadsheet"
        val sheets = if (doc.sheets.isNotEmpty()) {
            doc.sheets
        } else {
            val rows = doc.blocks.filterIsInstance<ParsedBlock.TableBlock>().firstOrNull()?.rows
                ?: listOf(listOf("Document", "Content")) + doc.asPlainText().lines()
                    .filter { it.isNotBlank() }
                    .mapIndexed { idx, line -> listOf("Line ${idx + 1}", line) }
            listOf(ParsedSheet(doc.title.take(28).ifBlank { "Sheet1" }, rows))
        }

        ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { zipOut ->
            writeStoredZipEntry(zipOut, "mimetype", mimetype)
            writeZipEntry(
                zipOut,
                "META-INF/manifest.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.2">
  <manifest:file-entry manifest:full-path="/" manifest:version="1.2" manifest:media-type="$mimetype"/>
  <manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/>
  <manifest:file-entry manifest:full-path="styles.xml" manifest:media-type="text/xml"/>
</manifest:manifest>"""
            )
            writeZipEntry(
                zipOut,
                "styles.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<office:document-styles xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" office:version="1.2"/>"""
            )
            val tablesXml = StringBuilder()
            for (sheet in sheets) {
                val maxCols = sheet.rows.maxOfOrNull { it.size }?.coerceAtLeast(1) ?: 1
                tablesXml.append("<table:table table:name=\"${escapeXml(sheet.name)}\">\n")
                tablesXml.append("  <table:table-column table:number-columns-repeated=\"$maxCols\"/>\n")
                for (row in sheet.rows) {
                    tablesXml.append("  <table:table-row>")
                    for (cell in row) {
                        val num = cell.toDoubleOrNull()
                        if (num != null && cell.isNotBlank() && !cell.startsWith("0")) {
                            tablesXml.append("<table:table-cell office:value-type=\"float\" office:value=\"${escapeXml(cell)}\"><text:p>${escapeXml(cell)}</text:p></table:table-cell>")
                        } else {
                            tablesXml.append("<table:table-cell office:value-type=\"string\"><text:p>${escapeXml(cell)}</text:p></table:table-cell>")
                        }
                    }
                    tablesXml.append("</table:table-row>\n")
                }
                tablesXml.append("</table:table>\n")
            }
            writeZipEntry(
                zipOut,
                "content.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
  xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
  xmlns:table="urn:oasis:names:tc:opendocument:xmlns:table:1.0"
  office:version="1.2">
  <office:body>
    <office:spreadsheet>
$tablesXml
    </office:spreadsheet>
  </office:body>
</office:document-content>"""
            )
        }
        return outputFile
    }

    fun writePptx(doc: ParsedDocument, outputFile: File): File {
        val slides = effectiveSlides(doc)
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { zipOut ->
            val slideOverrides = slides.indices.joinToString("\n") { i ->
                """  <Override PartName="/ppt/slides/slide${i + 1}.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.slide+xml"/>"""
            }
            writeZipEntry(
                zipOut,
                "[Content_Types].xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">
  <Default Extension="rels" ContentType="application/vnd.openxmlformats-officedocument.relationships+xml"/>
  <Default Extension="xml" ContentType="application/xml"/>
  <Override PartName="/ppt/presentation.xml" ContentType="application/vnd.openxmlformats-officedocument.presentationml.presentation.main+xml"/>
$slideOverrides
</Types>"""
            )
            writeZipEntry(
                zipOut,
                "_rels/.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
  <Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="ppt/presentation.xml"/>
</Relationships>"""
            )
            val presRels = slides.indices.joinToString("\n") { i ->
                """  <Relationship Id="rId${i + 1}" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/slide" Target="slides/slide${i + 1}.xml"/>"""
            }
            writeZipEntry(
                zipOut,
                "ppt/_rels/presentation.xml.rels",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">
$presRels
</Relationships>"""
            )
            val sldIdLst = slides.indices.joinToString("\n") { i ->
                """    <p:sldId id="${256 + i}" r:id="rId${i + 1}"/>"""
            }
            writeZipEntry(
                zipOut,
                "ppt/presentation.xml",
                """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:presentation xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
  xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships"
  xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:sldIdLst>
$sldIdLst
  </p:sldIdLst>
  <p:sldSz cx="9144000" cy="6858000" type="screen4x3"/>
  <p:notesSz cx="6858000" cy="9144000"/>
</p:presentation>"""
            )
            for ((idx, slide) in slides.withIndex()) {
                val bodyParagraphs = if (slide.bodyLines.isEmpty()) {
                    "<a:p><a:r><a:rPr lang=\"en-US\" sz=\"1800\"/><a:t> </a:t></a:r></a:p>"
                } else {
                    slide.bodyLines.joinToString("\n") { line ->
                        "<a:p><a:r><a:rPr lang=\"en-US\" sz=\"1800\"/><a:t>${escapeXml(line)}</a:t></a:r></a:p>"
                    }
                }
                val slideXml = """<?xml version="1.0" encoding="UTF-8" standalone="yes"?>
<p:sld xmlns:a="http://schemas.openxmlformats.org/drawingml/2006/main"
  xmlns:p="http://schemas.openxmlformats.org/presentationml/2006/main">
  <p:cSld>
    <p:spTree>
      <p:nvGrpSpPr><p:cNvPr id="1" name=""/><p:cNvGrpSpPr/><p:nvPr/></p:nvGrpSpPr>
      <p:grpSpPr/>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="2" name="Title"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
        <p:spPr><a:xfrm><a:off x="457200" y="365760"/><a:ext cx="8229600" cy="914400"/></a:xfrm></p:spPr>
        <p:txBody><a:bodyPr/><a:lstStyle/><a:p><a:r><a:rPr lang="en-US" sz="2800" b="1"/><a:t>${escapeXml(slide.title)}</a:t></a:r></a:p></p:txBody>
      </p:sp>
      <p:sp>
        <p:nvSpPr><p:cNvPr id="3" name="Content"/><p:cNvSpPr/><p:nvPr/></p:nvSpPr>
        <p:spPr><a:xfrm><a:off x="457200" y="1463040"/><a:ext cx="8229600" cy="4800000"/></a:xfrm></p:spPr>
        <p:txBody><a:bodyPr wrap="square"/>$bodyParagraphs</p:txBody>
      </p:sp>
    </p:spTree>
  </p:cSld>
</p:sld>"""
                writeZipEntry(zipOut, "ppt/slides/slide${idx + 1}.xml", slideXml)
            }
        }
        return outputFile
    }

    fun writeOdp(doc: ParsedDocument, outputFile: File): File {
        val mimetype = "application/vnd.oasis.opendocument.presentation"
        val slides = effectiveSlides(doc)
        ZipOutputStream(BufferedOutputStream(FileOutputStream(outputFile))).use { zipOut ->
            writeStoredZipEntry(zipOut, "mimetype", mimetype)
            writeZipEntry(
                zipOut,
                "META-INF/manifest.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0" manifest:version="1.2">
  <manifest:file-entry manifest:full-path="/" manifest:version="1.2" manifest:media-type="$mimetype"/>
  <manifest:file-entry manifest:full-path="content.xml" manifest:media-type="text/xml"/>
  <manifest:file-entry manifest:full-path="styles.xml" manifest:media-type="text/xml"/>
</manifest:manifest>"""
            )
            writeZipEntry(
                zipOut,
                "styles.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<office:document-styles xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" office:version="1.2"/>"""
            )
            val pagesXml = StringBuilder()
            for (slide in slides) {
                val bodyParas = slide.bodyLines.joinToString("\n") {
                    "        <text:p>${escapeXml(it)}</text:p>"
                }
                pagesXml.append(
                    """    <draw:page draw:name="Slide${slide.slideNumber}">
      <draw:frame svg:width="24cm" svg:height="3cm" svg:x="2cm" svg:y="1.5cm">
        <draw:text-box><text:h text:outline-level="1">${escapeXml(slide.title)}</text:h></draw:text-box>
      </draw:frame>
      <draw:frame svg:width="24cm" svg:height="14cm" svg:x="2cm" svg:y="5cm">
        <draw:text-box>
$bodyParas
        </draw:text-box>
      </draw:frame>
    </draw:page>
"""
                )
            }
            writeZipEntry(
                zipOut,
                "content.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<office:document-content xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
  xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
  xmlns:draw="urn:oasis:names:tc:opendocument:xmlns:drawing:1.0"
  xmlns:svg="urn:oasis:names:tc:opendocument:xmlns:svg-compatible:1.0"
  office:version="1.2">
  <office:body>
    <office:presentation>
$pagesXml
    </office:presentation>
  </office:body>
</office:document-content>"""
            )
        }
        return outputFile
    }

    private fun effectiveBlocks(doc: ParsedDocument): List<ParsedBlock> {
        if (doc.blocks.isNotEmpty()) return doc.blocks
        val plain = doc.asPlainText().ifBlank { doc.title }
        return listOf(ParsedBlock.Paragraph(plain))
    }

    private fun effectiveSlides(doc: ParsedDocument): List<ParsedSlide> {
        if (doc.slides.isNotEmpty()) return doc.slides
        val lines = doc.asPlainText().lines().map { it.trim() }.filter { it.isNotBlank() }
        if (lines.isEmpty()) return listOf(ParsedSlide(1, doc.title, emptyList()))
        val chunks = lines.chunked(8)
        return chunks.mapIndexed { idx, chunk ->
            ParsedSlide(
                slideNumber = idx + 1,
                title = if (idx == 0) doc.title else "${doc.title} (${idx + 1})",
                bodyLines = chunk
            )
        }
    }

    private fun columnLetters(index: Int): String {
        var n = index + 1
        val sb = StringBuilder()
        while (n > 0) {
            val rem = (n - 1) % 26
            sb.append(('A'.code + rem).toChar())
            n = (n - 1) / 26
        }
        return sb.reverse().toString()
    }

    private fun writeStoredZipEntry(zipOut: ZipOutputStream, name: String, content: String) {
        val bytes = content.toByteArray(StandardCharsets.UTF_8)
        val crc = CRC32().apply { update(bytes) }.value
        val entry = ZipEntry(name).apply {
            method = ZipEntry.STORED
            size = bytes.size.toLong()
            compressedSize = bytes.size.toLong()
            this.crc = crc
        }
        zipOut.putNextEntry(entry)
        zipOut.write(bytes)
        zipOut.closeEntry()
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
