package com.example.util

enum class DocFormat(
    val extension: String,
    val displayName: String,
    val categoryLabel: String,
    val mimeType: String
) {
    PDF("pdf", "PDF", "Document", "application/pdf"),
    DOCX("docx", "DOCX", "Word Document", "application/vnd.openxmlformats-officedocument.wordprocessingml.document"),
    ODT("odt", "ODT", "OpenDocument Text", "application/vnd.oasis.opendocument.text"),
    RTF("rtf", "RTF", "Rich Text", "application/rtf"),
    TXT("txt", "TXT", "Plain Text", "text/plain"),
    HTML("html", "HTML", "Web Page", "text/html"),
    MD("md", "MD", "Markdown", "text/markdown"),
    XLSX("xlsx", "XLSX", "Excel Workbook", "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"),
    CSV("csv", "CSV", "CSV Table", "text/csv"),
    ODS("ods", "ODS", "OpenDocument Sheet", "application/vnd.oasis.opendocument.spreadsheet"),
    PPTX("pptx", "PPTX", "PowerPoint", "application/vnd.openxmlformats-officedocument.presentationml.presentation"),
    ODP("odp", "ODP", "OpenDocument Slides", "application/vnd.oasis.opendocument.presentation"),
    JPG("jpg", "JPG", "JPEG Image", "image/jpeg"),
    PNG("png", "PNG", "PNG Image", "image/png"),
    UNSUPPORTED("", "Unsupported", "Unsupported", "*/*");

    companion object {
        val allSupportedFormats: List<DocFormat> = entries.filter { it != UNSUPPORTED }

        fun fromExtension(ext: String?): DocFormat {
            return when (ext?.lowercase()?.trimStart('.')) {
                "pdf" -> PDF
                "docx" -> DOCX
                "odt" -> ODT
                "rtf" -> RTF
                "txt", "log" -> TXT
                "html", "htm" -> HTML
                "md", "markdown" -> MD
                "xlsx" -> XLSX
                "csv" -> CSV
                "ods" -> ODS
                "pptx" -> PPTX
                "odp" -> ODP
                "jpg", "jpeg" -> JPG
                "png" -> PNG
                else -> UNSUPPORTED
            }
        }
    }
}

enum class ConversionFidelity(val badgeLabel: String) {
    FULL("Full"),
    BASIC_LAYOUT("Basic layout"),
    TEXT_ONLY("Text only")
}

data class ConversionTargetOption(
    val source: DocFormat,
    val target: DocFormat,
    val fidelity: ConversionFidelity,
    val note: String
)

data class SupportedConversionSummaryRow(
    val source: DocFormat,
    val targets: List<ConversionTargetOption>
)

object DocumentFormatRegistry {

    private val matrix: Map<DocFormat, List<ConversionTargetOption>> = buildMatrix()

    fun getSupportedTargets(source: DocFormat): List<ConversionTargetOption> {
        if (source == DocFormat.UNSUPPORTED) return emptyList()
        return matrix[source].orEmpty()
    }

    fun getConversionOption(source: DocFormat, target: DocFormat): ConversionTargetOption? {
        return getSupportedTargets(source).firstOrNull { it.target == target }
    }

    fun isConversionSupported(source: DocFormat, target: DocFormat): Boolean {
        return getConversionOption(source, target) != null
    }

    fun getSupportedTableRows(): List<SupportedConversionSummaryRow> {
        return DocFormat.allSupportedFormats.map { src ->
            SupportedConversionSummaryRow(
                source = src,
                targets = getSupportedTargets(src)
            )
        }
    }

    private fun buildMatrix(): Map<DocFormat, List<ConversionTargetOption>> {
        val map = linkedMapOf<DocFormat, List<ConversionTargetOption>>()

        // 1. PDF -> All 13 other formats
        map[DocFormat.PDF] = listOf(
            ConversionTargetOption(DocFormat.PDF, DocFormat.JPG, ConversionFidelity.FULL, "Renders pages as JPEG images"),
            ConversionTargetOption(DocFormat.PDF, DocFormat.PNG, ConversionFidelity.FULL, "Renders pages as lossless PNG images"),
            ConversionTargetOption(DocFormat.PDF, DocFormat.DOCX, ConversionFidelity.BASIC_LAYOUT, "OCR text grouped by page"),
            ConversionTargetOption(DocFormat.PDF, DocFormat.ODT, ConversionFidelity.BASIC_LAYOUT, "OCR text grouped by page"),
            ConversionTargetOption(DocFormat.PDF, DocFormat.HTML, ConversionFidelity.BASIC_LAYOUT, "Page cards & paragraphs"),
            ConversionTargetOption(DocFormat.PDF, DocFormat.XLSX, ConversionFidelity.BASIC_LAYOUT, "Extracted rows per page"),
            ConversionTargetOption(DocFormat.PDF, DocFormat.ODS, ConversionFidelity.BASIC_LAYOUT, "Extracted rows per page"),
            ConversionTargetOption(DocFormat.PDF, DocFormat.PPTX, ConversionFidelity.BASIC_LAYOUT, "One slide per PDF page"),
            ConversionTargetOption(DocFormat.PDF, DocFormat.ODP, ConversionFidelity.BASIC_LAYOUT, "One slide per PDF page"),
            ConversionTargetOption(DocFormat.PDF, DocFormat.RTF, ConversionFidelity.TEXT_ONLY, "Plain/basic paragraphs from OCR"),
            ConversionTargetOption(DocFormat.PDF, DocFormat.TXT, ConversionFidelity.TEXT_ONLY, "Extracted page text"),
            ConversionTargetOption(DocFormat.PDF, DocFormat.MD, ConversionFidelity.TEXT_ONLY, "Extracted text with page headings"),
            ConversionTargetOption(DocFormat.PDF, DocFormat.CSV, ConversionFidelity.TEXT_ONLY, "Page & line text rows")
        )

        // 2. Document formats (DOCX, ODT, RTF, HTML, MD, TXT) -> PDF + Document family
        val richDocSources = listOf(DocFormat.DOCX, DocFormat.ODT, DocFormat.RTF, DocFormat.HTML, DocFormat.MD, DocFormat.TXT)
        for (src in richDocSources) {
            val targets = mutableListOf<ConversionTargetOption>()
            val toPdfFidelity = if (src == DocFormat.TXT) ConversionFidelity.FULL else ConversionFidelity.BASIC_LAYOUT
            targets += ConversionTargetOption(
                src,
                DocFormat.PDF,
                toPdfFidelity,
                if (src == DocFormat.TXT) "Paginated A4 PDF" else "Headings, lists & paragraphs to PDF"
            )
            for (dst in richDocSources) {
                if (dst == src) continue
                val fidelity = when {
                    dst == DocFormat.TXT || src == DocFormat.TXT -> ConversionFidelity.TEXT_ONLY
                    else -> ConversionFidelity.BASIC_LAYOUT
                }
                val note = when {
                    dst == DocFormat.TXT -> "Plain text content"
                    src == DocFormat.TXT -> "Wrapped into ${dst.displayName} structure"
                    else -> "Preserves headings, lists & paragraphs"
                }
                targets += ConversionTargetOption(src, dst, fidelity, note)
            }
            map[src] = targets
        }

        // 3. Spreadsheet / Tabular formats (XLSX, CSV, ODS)
        map[DocFormat.XLSX] = listOf(
            ConversionTargetOption(DocFormat.XLSX, DocFormat.PDF, ConversionFidelity.BASIC_LAYOUT, "Renders sheet cells into PDF grid"),
            ConversionTargetOption(DocFormat.XLSX, DocFormat.ODS, ConversionFidelity.BASIC_LAYOUT, "Transfers sheets & cell values"),
            ConversionTargetOption(DocFormat.XLSX, DocFormat.CSV, ConversionFidelity.TEXT_ONLY, "Exports first sheet values to CSV"),
            ConversionTargetOption(DocFormat.XLSX, DocFormat.HTML, ConversionFidelity.BASIC_LAYOUT, "HTML data tables"),
            ConversionTargetOption(DocFormat.XLSX, DocFormat.MD, ConversionFidelity.TEXT_ONLY, "Markdown tables"),
            ConversionTargetOption(DocFormat.XLSX, DocFormat.DOCX, ConversionFidelity.BASIC_LAYOUT, "Tabular rows in Word document"),
            ConversionTargetOption(DocFormat.XLSX, DocFormat.ODT, ConversionFidelity.BASIC_LAYOUT, "Tabular rows in OpenDocument"),
            ConversionTargetOption(DocFormat.XLSX, DocFormat.TXT, ConversionFidelity.TEXT_ONLY, "Tab-separated cell text")
        )
        map[DocFormat.ODS] = listOf(
            ConversionTargetOption(DocFormat.ODS, DocFormat.PDF, ConversionFidelity.BASIC_LAYOUT, "Renders sheet cells into PDF grid"),
            ConversionTargetOption(DocFormat.ODS, DocFormat.XLSX, ConversionFidelity.BASIC_LAYOUT, "Transfers sheets & cell values"),
            ConversionTargetOption(DocFormat.ODS, DocFormat.CSV, ConversionFidelity.TEXT_ONLY, "Exports first sheet values to CSV"),
            ConversionTargetOption(DocFormat.ODS, DocFormat.HTML, ConversionFidelity.BASIC_LAYOUT, "HTML data tables"),
            ConversionTargetOption(DocFormat.ODS, DocFormat.MD, ConversionFidelity.TEXT_ONLY, "Markdown tables"),
            ConversionTargetOption(DocFormat.ODS, DocFormat.DOCX, ConversionFidelity.BASIC_LAYOUT, "Tabular rows in Word document"),
            ConversionTargetOption(DocFormat.ODS, DocFormat.ODT, ConversionFidelity.BASIC_LAYOUT, "Tabular rows in OpenDocument"),
            ConversionTargetOption(DocFormat.ODS, DocFormat.TXT, ConversionFidelity.TEXT_ONLY, "Tab-separated cell text")
        )
        map[DocFormat.CSV] = listOf(
            ConversionTargetOption(DocFormat.CSV, DocFormat.PDF, ConversionFidelity.BASIC_LAYOUT, "Renders table rows into PDF grid"),
            ConversionTargetOption(DocFormat.CSV, DocFormat.XLSX, ConversionFidelity.FULL, "Builds Excel workbook from CSV"),
            ConversionTargetOption(DocFormat.CSV, DocFormat.ODS, ConversionFidelity.FULL, "Builds OpenDocument sheet from CSV"),
            ConversionTargetOption(DocFormat.CSV, DocFormat.HTML, ConversionFidelity.FULL, "HTML table"),
            ConversionTargetOption(DocFormat.CSV, DocFormat.MD, ConversionFidelity.FULL, "Markdown table"),
            ConversionTargetOption(DocFormat.CSV, DocFormat.DOCX, ConversionFidelity.BASIC_LAYOUT, "Table rows in Word document"),
            ConversionTargetOption(DocFormat.CSV, DocFormat.ODT, ConversionFidelity.BASIC_LAYOUT, "Table rows in OpenDocument"),
            ConversionTargetOption(DocFormat.CSV, DocFormat.TXT, ConversionFidelity.TEXT_ONLY, "Tab-delimited text rows")
        )

        // 4. Presentation formats (PPTX, ODP)
        map[DocFormat.PPTX] = listOf(
            ConversionTargetOption(DocFormat.PPTX, DocFormat.PDF, ConversionFidelity.BASIC_LAYOUT, "Landscape PDF slide deck"),
            ConversionTargetOption(DocFormat.PPTX, DocFormat.ODP, ConversionFidelity.BASIC_LAYOUT, "Transfers slides & text boxes"),
            ConversionTargetOption(DocFormat.PPTX, DocFormat.DOCX, ConversionFidelity.BASIC_LAYOUT, "Slide outline in Word document"),
            ConversionTargetOption(DocFormat.PPTX, DocFormat.ODT, ConversionFidelity.BASIC_LAYOUT, "Slide outline in OpenDocument"),
            ConversionTargetOption(DocFormat.PPTX, DocFormat.HTML, ConversionFidelity.BASIC_LAYOUT, "Slide cards in HTML"),
            ConversionTargetOption(DocFormat.PPTX, DocFormat.MD, ConversionFidelity.TEXT_ONLY, "Markdown slide sections"),
            ConversionTargetOption(DocFormat.PPTX, DocFormat.RTF, ConversionFidelity.TEXT_ONLY, "Slide text in RTF"),
            ConversionTargetOption(DocFormat.PPTX, DocFormat.TXT, ConversionFidelity.TEXT_ONLY, "Extracted slide text")
        )
        map[DocFormat.ODP] = listOf(
            ConversionTargetOption(DocFormat.ODP, DocFormat.PDF, ConversionFidelity.BASIC_LAYOUT, "Landscape PDF slide deck"),
            ConversionTargetOption(DocFormat.ODP, DocFormat.PPTX, ConversionFidelity.BASIC_LAYOUT, "Transfers slides & text boxes"),
            ConversionTargetOption(DocFormat.ODP, DocFormat.DOCX, ConversionFidelity.BASIC_LAYOUT, "Slide outline in Word document"),
            ConversionTargetOption(DocFormat.ODP, DocFormat.ODT, ConversionFidelity.BASIC_LAYOUT, "Slide outline in OpenDocument"),
            ConversionTargetOption(DocFormat.ODP, DocFormat.HTML, ConversionFidelity.BASIC_LAYOUT, "Slide cards in HTML"),
            ConversionTargetOption(DocFormat.ODP, DocFormat.MD, ConversionFidelity.TEXT_ONLY, "Markdown slide sections"),
            ConversionTargetOption(DocFormat.ODP, DocFormat.RTF, ConversionFidelity.TEXT_ONLY, "Slide text in RTF"),
            ConversionTargetOption(DocFormat.ODP, DocFormat.TXT, ConversionFidelity.TEXT_ONLY, "Extracted slide text")
        )

        // 5. Image formats (JPG, PNG)
        map[DocFormat.JPG] = listOf(
            ConversionTargetOption(DocFormat.JPG, DocFormat.PDF, ConversionFidelity.FULL, "Borderless exact-fit PDF"),
            ConversionTargetOption(DocFormat.JPG, DocFormat.PNG, ConversionFidelity.FULL, "Lossless PNG image"),
            ConversionTargetOption(DocFormat.JPG, DocFormat.TXT, ConversionFidelity.TEXT_ONLY, "On-device OCR text extraction"),
            ConversionTargetOption(DocFormat.JPG, DocFormat.MD, ConversionFidelity.TEXT_ONLY, "OCR text in Markdown"),
            ConversionTargetOption(DocFormat.JPG, DocFormat.HTML, ConversionFidelity.TEXT_ONLY, "OCR text in HTML"),
            ConversionTargetOption(DocFormat.JPG, DocFormat.DOCX, ConversionFidelity.TEXT_ONLY, "OCR text in Word document"),
            ConversionTargetOption(DocFormat.JPG, DocFormat.ODT, ConversionFidelity.TEXT_ONLY, "OCR text in OpenDocument"),
            ConversionTargetOption(DocFormat.JPG, DocFormat.RTF, ConversionFidelity.TEXT_ONLY, "OCR text in RTF")
        )
        map[DocFormat.PNG] = listOf(
            ConversionTargetOption(DocFormat.PNG, DocFormat.PDF, ConversionFidelity.FULL, "Borderless exact-fit PDF"),
            ConversionTargetOption(DocFormat.PNG, DocFormat.JPG, ConversionFidelity.FULL, "High-quality JPEG image"),
            ConversionTargetOption(DocFormat.PNG, DocFormat.TXT, ConversionFidelity.TEXT_ONLY, "On-device OCR text extraction"),
            ConversionTargetOption(DocFormat.PNG, DocFormat.MD, ConversionFidelity.TEXT_ONLY, "OCR text in Markdown"),
            ConversionTargetOption(DocFormat.PNG, DocFormat.HTML, ConversionFidelity.TEXT_ONLY, "OCR text in HTML"),
            ConversionTargetOption(DocFormat.PNG, DocFormat.DOCX, ConversionFidelity.TEXT_ONLY, "OCR text in Word document"),
            ConversionTargetOption(DocFormat.PNG, DocFormat.ODT, ConversionFidelity.TEXT_ONLY, "OCR text in OpenDocument"),
            ConversionTargetOption(DocFormat.PNG, DocFormat.RTF, ConversionFidelity.TEXT_ONLY, "OCR text in RTF")
        )

        return map
    }
}
