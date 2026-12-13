package com.example.util

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream

object FileActionsHelper {

    fun getMimeType(file: File): String {
        return when (file.extension.lowercase()) {
            "pdf" -> "application/pdf"
            "txt" -> "text/plain"
            "md" -> "text/markdown"
            "html", "htm" -> "text/html"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "odt" -> "application/vnd.oasis.opendocument.text"
            "rtf" -> "application/rtf"
            "xlsx" -> "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            "ods" -> "application/vnd.oasis.opendocument.spreadsheet"
            "pptx" -> "application/vnd.openxmlformats-officedocument.presentationml.presentation"
            "odp" -> "application/vnd.oasis.opendocument.presentation"
            "csv" -> "text/csv"
            "json" -> "application/json"
            "zip" -> "application/zip"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "webp" -> "image/webp"
            else -> "*/*"
        }
    }

    fun getFileProviderUri(context: Context, file: File): Uri {
        return FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
    }

    fun openFileExternally(context: Context, file: File): Result<Unit> {
        if (!file.exists()) {
            return Result.failure(IllegalStateException("File not found on device."))
        }
        return try {
            val uri = getFileProviderUri(context, file)
            val intent = Intent(Intent.ACTION_VIEW).apply {
                setDataAndType(uri, getMimeType(file))
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, "Open ${file.name}"))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("No app available to open ${file.extension.uppercase()} files."))
        }
    }

    fun shareFile(context: Context, file: File, chooserTitle: String = "Share File"): Result<Unit> {
        if (!file.exists()) {
            return Result.failure(IllegalStateException("File not found on device."))
        }
        return try {
            val uri = getFileProviderUri(context, file)
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = getMimeType(file)
                putExtra(Intent.EXTRA_STREAM, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            context.startActivity(Intent.createChooser(intent, chooserTitle))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun shareText(context: Context, text: String, title: String = "Share Text"): Result<Unit> {
        return try {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, text)
            }
            context.startActivity(Intent.createChooser(intent, title))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun openUrlInBrowser(context: Context, url: String): Result<Unit> {
        return try {
            val normalized = if (url.startsWith("http://") || url.startsWith("https://")) url else "https://$url"
            val intent = Intent(Intent.ACTION_VIEW, Uri.parse(normalized)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(intent)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Could not open link: ${e.message}"))
        }
    }

    fun copyUriToFile(context: Context, sourceUri: Uri, destFile: File): File {
        val inputStream = context.contentResolver.openInputStream(sourceUri)
            ?: throw IllegalStateException("Unable to read selected file.")
        inputStream.use { input ->
            FileOutputStream(destFile).use { output ->
                input.copyTo(output)
            }
        }
        PdfEngine.scanMediaFile(context, destFile)
        return destFile
    }

    fun saveFileToDestinationUri(context: Context, sourceFile: File, destUri: Uri): Result<Unit> {
        if (!sourceFile.exists()) {
            return Result.failure(IllegalStateException("Source file no longer exists."))
        }
        return try {
            val outputStream = context.contentResolver.openOutputStream(destUri)
                ?: return Result.failure(IllegalStateException("Could not open selected save location."))
            FileInputStream(sourceFile).use { input ->
                outputStream.use { output ->
                    input.copyTo(output)
                }
            }
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun createTempCameraImageUri(context: Context): Pair<Uri, File> {
        val dir = File(context.cacheDir, "camera_captures")
        if (!dir.exists()) dir.mkdirs()
        val file = File(dir, "capture_${System.currentTimeMillis()}.jpg")
        val uri = getFileProviderUri(context, file)
        return uri to file
    }
}
