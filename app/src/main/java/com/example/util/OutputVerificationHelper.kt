package com.example.util

import android.graphics.BitmapFactory
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import java.io.File
import java.nio.charset.StandardCharsets
import java.util.zip.ZipFile

data class OutputVerificationResult(
    val isValid: Boolean,
    val file: File,
    val detail: String = "",
    val errorMessage: String = ""
)

object OutputVerificationHelper {

    fun verifyFile(file: File, expectedExtension: String? = null): OutputVerificationResult {
        if (!file.exists() || !file.isFile) {
            return OutputVerificationResult(
                isValid = false,
                file = file,
                errorMessage = "Output file was not created."
            )
        }
        val sizeBytes = file.length()
        if (sizeBytes <= 0L) {
            return OutputVerificationResult(
                isValid = false,
                file = file,
                errorMessage = "Output file is empty (0 bytes)."
            )
        }

        val ext = (expectedExtension ?: file.extension).lowercase().trimStart('.')
        return try {
            when (ext) {
                "pdf" -> verifyPdf(file)
                "jpg", "jpeg", "png", "webp" -> verifyImage(file)
                "docx" -> verifyZipWithEntries(file, listOf("[Content_Types].xml", "word/document.xml"), "DOCX")
                "xlsx" -> verifyZipWithEntries(file, listOf("[Content_Types].xml", "xl/workbook.xml"), "XLSX")
                "pptx" -> verifyZipWithEntries(file, listOf("[Content_Types].xml", "ppt/presentation.xml"), "PPTX")
                "odt", "ods", "odp" -> verifyZipWithEntries(file, listOf("mimetype", "content.xml"), ext.uppercase())
                "zip" -> verifyZipWithEntries(file, emptyList(), "ZIP")
                "rtf" -> verifyRtf(file)
                "txt", "md", "html", "htm", "csv", "json" -> verifyTextFile(file, ext.uppercase())
                else -> OutputVerificationResult(
                    isValid = true,
                    file = file,
                    detail = "${sizeBytes} bytes verified"
                )
            }
        } catch (t: Throwable) {
            OutputVerificationResult(
                isValid = false,
                file = file,
                errorMessage = t.message ?: "Could not open generated ${ext.uppercase()} file."
            )
        }
    }

    private fun verifyPdf(file: File): OutputVerificationResult {
        val header = ByteArray(5)
        file.inputStream().use { input ->
            val read = input.read(header)
            if (read < 4 || String(header, 0, 4, StandardCharsets.US_ASCII) != "%PDF") {
                return OutputVerificationResult(
                    isValid = false,
                    file = file,
                    errorMessage = "Generated PDF has an invalid header."
                )
            }
        }
        var pfd: ParcelFileDescriptor? = null
        var renderer: PdfRenderer? = null
        return try {
            pfd = ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY)
            renderer = PdfRenderer(pfd)
            val pageCount = renderer.pageCount
            if (pageCount <= 0) {
                OutputVerificationResult(
                    isValid = false,
                    file = file,
                    errorMessage = "Generated PDF contains 0 pages."
                )
            } else {
                renderer.openPage(0).use { firstPage ->
                    if (firstPage.width <= 0 || firstPage.height <= 0) {
                        return OutputVerificationResult(
                            isValid = false,
                            file = file,
                            errorMessage = "Generated PDF page has invalid dimensions."
                        )
                    }
                }
                OutputVerificationResult(
                    isValid = true,
                    file = file,
                    detail = "$pageCount page${if (pageCount == 1) "" else "s"}"
                )
            }
        } finally {
            try { renderer?.close() } catch (_: Exception) {}
            try { pfd?.close() } catch (_: Exception) {}
        }
    }

    private fun verifyImage(file: File): OutputVerificationResult {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, options)
        if (options.outWidth <= 0 || options.outHeight <= 0) {
            return OutputVerificationResult(
                isValid = false,
                file = file,
                errorMessage = "Generated image could not be decoded."
            )
        }
        return OutputVerificationResult(
            isValid = true,
            file = file,
            detail = "${options.outWidth}x${options.outHeight}"
        )
    }

    private fun verifyZipWithEntries(
        file: File,
        requiredEntries: List<String>,
        label: String
    ): OutputVerificationResult {
        ZipFile(file).use { zip ->
            if (zip.size() <= 0) {
                return OutputVerificationResult(
                    isValid = false,
                    file = file,
                    errorMessage = "Generated $label archive has no entries."
                )
            }
            for (entryName in requiredEntries) {
                val entry = zip.getEntry(entryName)
                    ?: return OutputVerificationResult(
                        isValid = false,
                        file = file,
                        errorMessage = "Generated $label is missing $entryName."
                    )
                zip.getInputStream(entry).use { stream ->
                    if (stream.read() == -1 && entry.size == 0L) {
                        return OutputVerificationResult(
                            isValid = false,
                            file = file,
                            errorMessage = "Generated $label entry $entryName is empty."
                        )
                    }
                }
            }
            return OutputVerificationResult(
                isValid = true,
                file = file,
                detail = "$label archive (${zip.size()} entries)"
            )
        }
    }

    private fun verifyRtf(file: File): OutputVerificationResult {
        val text = file.readText(StandardCharsets.UTF_8)
        if (!text.trimStart().startsWith("{\\rtf")) {
            return OutputVerificationResult(
                isValid = false,
                file = file,
                errorMessage = "Generated RTF file does not have a valid RTF header."
            )
        }
        return OutputVerificationResult(
            isValid = true,
            file = file,
            detail = "RTF verified"
        )
    }

    private fun verifyTextFile(file: File, label: String): OutputVerificationResult {
        val text = file.readText(StandardCharsets.UTF_8)
        if (text.isBlank()) {
            return OutputVerificationResult(
                isValid = false,
                file = file,
                errorMessage = "Generated $label file contains no readable text."
            )
        }
        return OutputVerificationResult(
            isValid = true,
            file = file,
            detail = "${text.length} chars"
        )
    }
}
