package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.pdf.PdfDocument
import com.google.zxing.BarcodeFormat
import com.google.zxing.EncodeHintType
import com.google.zxing.qrcode.QRCodeWriter
import com.google.zxing.qrcode.decoder.ErrorCorrectionLevel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

object QrCodeUtils {

    fun generateQrBitmap(
        content: String,
        sizePx: Int = 1024,
        foregroundColor: Int = Color.BLACK,
        backgroundColor: Int = Color.WHITE
    ): Bitmap {
        require(content.isNotBlank()) { "QR content cannot be empty." }
        val hints = mapOf(
            EncodeHintType.CHARACTER_SET to "UTF-8",
            EncodeHintType.ERROR_CORRECTION to ErrorCorrectionLevel.M,
            EncodeHintType.MARGIN to 2
        )
        val bitMatrix = QRCodeWriter().encode(content, BarcodeFormat.QR_CODE, sizePx, sizePx, hints)
        val width = bitMatrix.width
        val height = bitMatrix.height
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val offset = y * width
            for (x in 0 until width) {
                pixels[offset + x] = if (bitMatrix[x, y]) foregroundColor else backgroundColor
            }
        }
        return Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply {
            setPixels(pixels, 0, width, 0, 0, width, height)
        }
    }

    suspend fun saveQrBitmapAsPng(
        context: Context,
        bitmap: Bitmap,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        FileOutputStream(outputFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        PdfEngine.scanMediaFile(context, outputFile)
        outputFile
    }

    suspend fun saveQrBitmapAsPdf(
        context: Context,
        bitmap: Bitmap,
        caption: String,
        outputFile: File
    ): File = withContext(Dispatchers.IO) {
        val pdfDocument = PdfDocument()
        val pageWidth = 595
        val pageHeight = 842
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = pdfDocument.startPage(pageInfo)
        val canvas: Canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        val qrSize = 360f
        val left = (pageWidth - qrSize) / 2f
        val top = 160f
        canvas.drawBitmap(
            bitmap,
            null,
            RectF(left, top, left + qrSize, top + qrSize),
            Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        )

        if (caption.isNotBlank()) {
            val paint = Paint().apply {
                isAntiAlias = true
                color = Color.parseColor("#1C1B1F")
                textSize = 16f
                textAlign = Paint.Align.CENTER
            }
            val safeCaption = if (caption.length > 64) caption.take(61) + "..." else caption
            canvas.drawText(safeCaption, pageWidth / 2f, top + qrSize + 44f, paint)
        }

        pdfDocument.finishPage(page)
        FileOutputStream(outputFile).use { out ->
            pdfDocument.writeTo(out)
        }
        pdfDocument.close()
        PdfEngine.scanMediaFile(context, outputFile)
        outputFile
    }
}
