package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

enum class HistoryTaskType(val id: String, val label: String) {
    ALL("ALL", "All"),
    CONVERSION("CONVERSION", "Conversion"),
    SCAN("SCAN", "Scan"),
    OCR("OCR", "OCR"),
    QR_SCAN("QR_SCAN", "QR Scan"),
    QR_CREATE("QR_CREATE", "QR Create"),
    SHORT_LINK("SHORT_LINK", "Short Link"),
    COMPRESS("COMPRESS", "Compress"),
    MERGE("MERGE", "Merge"),
    EDIT("EDIT", "Edit");

    companion object {
        fun fromId(id: String?): HistoryTaskType {
            return entries.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: CONVERSION
        }
    }
}

@Entity(tableName = "converted_documents")
data class ConvertedDocument(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val originalType: String, // "TXT", "IMAGE", "PDF", "HTML", "DOCX", "SCAN", "QR", "URL"
    val targetType: String,   // "PDF", "IMAGES", "TXT", "MD", "PNG", etc.
    val filePath: String,
    val fileSizeFormatted: String,
    val pageCount: Int,
    val timestamp: Long = System.currentTimeMillis(),
    val thumbnailPath: String? = null,
    val isFavorite: Boolean = false,
    val taskType: String = HistoryTaskType.CONVERSION.id,
    val resultSummary: String = "",
    val textPayload: String = ""
)

data class DocumentPage(
    val id: String,
    val pageIndex: Int,
    val bitmapPath: String? = null,
    val textContent: String = "",
    val rotationDegrees: Float = 0f,
    val isBlankPage: Boolean = false
)

data class PageFormatOptions(
    val fontSize: Float = 14f,
    val fontFamily: String = "SansSerif", // "SansSerif", "Serif", "Monospace"
    val lineSpacingMultiplier: Float = 1.3f,
    val textAlignment: String = "Left", // "Left", "Center", "Right", "Justify"
    val marginPt: Int = 36, // 0, 18, 36, 54
    val paperColorHex: String = "#FFFFFF",
    val textColorHex: String = "#0F172A",
    val paperStyle: String = "White", // "White", "Cream", "Parchment", "Legal Yellow", "Sepia", "Slate", "Dark", "Ruled", "Grid"
    val headerText: String = "",
    val footerText: String = "Page {page} of {total}",
    val watermarkText: String = "",
    val watermarkOpacity: Float = 0.20f,
    val watermarkFontSize: Float = 48f,
    val watermarkColorHex: String = "#EF4444",
    val watermarkTiled: Boolean = true,
    val isLandscape: Boolean = false,
    val pageSizeName: String = "A4" // "A4", "US Letter", "US Legal", "A3", "A5"
)

enum class ConversionMode(val displayName: String, val description: String) {
    TEXT_TO_PDF("Text / Doc to PDF", "Convert TXT, Markdown, Notes to structured PDF with custom formatting"),
    IMAGE_TO_PDF("Images to PDF", "Combine JPEG, PNG images into a high quality PDF"),
    PDF_TO_FORMATS("PDF to Top Formats", "Convert PDF to Word (.docx), Plain Text (.txt), Markdown (.md), HTML (.html), Images (.png/.jpg), ZIP & CSV"),
    PDF_TO_IMAGES("PDF to Images", "Extract all PDF pages into sharp standalone PNG/JPG images"),
    PDF_TO_TEXT("PDF to TXT", "Extract pure editable text from any PDF document"),
    PDF_ORGANIZER("Reorganize & Merge", "Reorder pages, rotate, delete, insert blank pages, or merge PDFs"),
    COMPRESS_PDF("Compress PDF", "Reduce PDF file size while maintaining document quality"),
    BATCH_CONVERT("Batch Converter", "Select multiple documents and convert them to your target format simultaneously"),
    DOCUMENT_SCANNER("Document Scanner", "Scan physical pages with ML Kit auto-crop and perspective cleanup"),
    IMAGE_TO_TEXT("Image to Text", "Extract editable text from any photo using on-device ML Kit OCR"),
    QR_SCANNER("QR Scanner", "Scan QR codes and barcodes using camera or gallery images"),
    QR_GENERATOR("QR Generator", "Create custom QR codes for links, Wi-Fi, or text offline"),
    URL_SHORTENER("URL Shortener", "Shorten long links via is.gd with QR export and local history")
}

enum class BatchOperationType(
    val label: String,
    val description: String,
    val mimeType: String
) {
    COMPRESS_PDFS("Compress PDFs", "Batch compress multiple PDFs to reduce file size", "application/pdf"),
    PDF_TO_DOCX("PDFs to Word (.docx)", "Batch convert PDFs to editable Word documents", "application/pdf"),
    PDF_TO_IMAGES("PDFs to Images", "Extract high-resolution JPEG/PNG pages from multiple PDFs", "application/pdf"),
    PDF_TO_TEXT("PDFs to Text", "Extract pure text and markdown from multiple PDFs", "application/pdf"),
    PDF_TO_HTML("PDFs to HTML", "Batch convert PDFs to responsive web pages", "application/pdf"),
    TEXT_TO_PDF("Text Files to PDF", "Convert TXT and Markdown files into styled PDF documents", "text/*"),
    IMAGES_TO_PDF("Images to PDFs", "Convert multiple images into high quality PDF documents", "image/*")
}

enum class BatchItemStatus {
    PENDING,
    PROCESSING,
    COMPLETED,
    FAILED
}

data class BatchFileItem(
    val id: String = java.util.UUID.randomUUID().toString(),
    val name: String,
    val sizeBytes: Long,
    val uri: android.net.Uri? = null,
    val localFile: java.io.File? = null,
    val status: BatchItemStatus = BatchItemStatus.PENDING,
    val progressMessage: String = "Queued",
    val outputFile: java.io.File? = null,
    val errorMessage: String? = null
)
