package com.example

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import androidx.test.core.app.ApplicationProvider
import com.example.util.ConversionHubResult
import com.example.util.DocFormat
import com.example.util.DocumentWriters
import com.example.util.OutputVerificationHelper
import com.example.util.ParsedDocument
import com.example.util.ParsedSlide
import com.example.util.UniversalConverterEngine
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.io.FileOutputStream

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class UniversalConverterRoundTripTest {

    @Test
    fun `supported document spreadsheet slide and image pairs produce verified openable outputs`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = File(context.cacheDir, "hub_roundtrip_${System.currentTimeMillis()}").apply { mkdirs() }

        // 1. Document chain: MD -> DOCX -> ODT -> RTF -> HTML -> TXT
        val mdFile = File(tempDir, "guide.md").apply {
            writeText("# Welcome\n\n- Alpha\n- Beta\n\nFinal paragraph.")
        }
        val docxFile = convertAndVerify(context, mdFile, DocFormat.MD, DocFormat.DOCX)
        val odtFile = convertAndVerify(context, docxFile, DocFormat.DOCX, DocFormat.ODT)
        val rtfFile = convertAndVerify(context, odtFile, DocFormat.ODT, DocFormat.RTF)
        val htmlFile = convertAndVerify(context, rtfFile, DocFormat.RTF, DocFormat.HTML)
        val txtFile = convertAndVerify(context, htmlFile, DocFormat.HTML, DocFormat.TXT)
        assertTrue(txtFile.readText().contains("Welcome"))

        // 2. Spreadsheet chain: CSV -> XLSX -> ODS -> CSV + XLSX -> HTML / MD
        val csvFile = File(tempDir, "budget.csv").apply {
            writeText("Item,Qty,Cost\nPaper,3,12.50\nInk,1,24.00")
        }
        val xlsxFile = convertAndVerify(context, csvFile, DocFormat.CSV, DocFormat.XLSX)
        val odsFile = convertAndVerify(context, xlsxFile, DocFormat.XLSX, DocFormat.ODS)
        val csvRoundTrip = convertAndVerify(context, odsFile, DocFormat.ODS, DocFormat.CSV)
        assertTrue(csvRoundTrip.readText().contains("Paper"))
        convertAndVerify(context, xlsxFile, DocFormat.XLSX, DocFormat.MD)
        convertAndVerify(context, odsFile, DocFormat.ODS, DocFormat.HTML)

        // 3. Presentation chain: PPTX -> ODP -> PPTX & ODP -> DOCX / MD / TXT
        val initialPptx = File(tempDir, "deck.pptx")
        DocumentWriters.writePptx(
            ParsedDocument(
                sourceFormat = DocFormat.PPTX,
                title = "Launch Deck",
                slides = listOf(
                    ParsedSlide(1, "Q4 Roadmap", listOf("Ship v2.0", "Add format hub")),
                    ParsedSlide(2, "Metrics", listOf("Zero fake results"))
                )
            ),
            initialPptx
        )
        assertTrue(OutputVerificationHelper.verifyFile(initialPptx, "pptx").isValid)
        val odpFile = convertAndVerify(context, initialPptx, DocFormat.PPTX, DocFormat.ODP)
        val pptxRoundTrip = convertAndVerify(context, odpFile, DocFormat.ODP, DocFormat.PPTX)
        val mdFromSlides = convertAndVerify(context, pptxRoundTrip, DocFormat.PPTX, DocFormat.MD)
        assertTrue(mdFromSlides.readText().contains("Q4 Roadmap"))

        // 4. Image raster pair: JPG -> PNG -> JPG
        val jpgFile = File(tempDir, "photo.jpg")
        val bmp = Bitmap.createBitmap(120, 80, Bitmap.Config.ARGB_8888)
        Canvas(bmp).drawColor(Color.CYAN)
        FileOutputStream(jpgFile).use { bmp.compress(Bitmap.CompressFormat.JPEG, 92, it) }
        bmp.recycle()

        val pngFile = convertAndVerify(context, jpgFile, DocFormat.JPG, DocFormat.PNG)
        convertAndVerify(context, pngFile, DocFormat.PNG, DocFormat.JPG)

        tempDir.deleteRecursively()
    }

    @Test
    fun `unsupported format hides targets and returns Not supported yet`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = File(context.cacheDir, "hub_unsupported_${System.currentTimeMillis()}").apply { mkdirs() }
        val binFile = File(tempDir, "archive.bin").apply { writeBytes(byteArrayOf(1, 2, 3, 4)) }

        val info = UniversalConverterEngine.inspectPickedFile(context, binFile, binFile.name)
        assertEquals(DocFormat.UNSUPPORTED, info.detectedFormat)
        assertFalse(info.isSupported)
        assertTrue(info.supportedTargets.isEmpty())

        val result = UniversalConverterEngine.convertFile(context, info, DocFormat.PDF)
        assertTrue(result is ConversionHubResult.Error)
        assertEquals("Not supported yet", (result as ConversionHubResult.Error).message)

        tempDir.deleteRecursively()
    }

    @Test
    fun `output verification rejects empty or corrupt files`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = File(context.cacheDir, "verify_neg_${System.currentTimeMillis()}").apply { mkdirs() }

        val missing = File(tempDir, "missing.pdf")
        assertFalse(OutputVerificationHelper.verifyFile(missing, "pdf").isValid)

        val emptyPdf = File(tempDir, "empty.pdf").apply { writeBytes(byteArrayOf()) }
        assertFalse(OutputVerificationHelper.verifyFile(emptyPdf, "pdf").isValid)

        val badHeaderPdf = File(tempDir, "corrupt.pdf").apply { writeText("NOT A PDF HEADER") }
        assertFalse(OutputVerificationHelper.verifyFile(badHeaderPdf, "pdf").isValid)

        val badDocx = File(tempDir, "corrupt.docx").apply { writeText("plain text pretending to be docx") }
        assertFalse(OutputVerificationHelper.verifyFile(badDocx, "docx").isValid)

        val blankTxt = File(tempDir, "blank.txt").apply { writeText("   \n  ") }
        assertFalse(OutputVerificationHelper.verifyFile(blankTxt, "txt").isValid)

        tempDir.deleteRecursively()
    }

    private suspend fun convertAndVerify(
        context: Context,
        inputFile: File,
        expectedSource: DocFormat,
        target: DocFormat
    ): File {
        val info = UniversalConverterEngine.inspectPickedFile(context, inputFile, inputFile.name)
        assertEquals(expectedSource, info.detectedFormat)
        val result = UniversalConverterEngine.convertFile(context, info, target)
        assertTrue(
            "Conversion ${expectedSource.displayName} -> ${target.displayName} failed: $result",
            result is ConversionHubResult.Success
        )
        val outFile = (result as ConversionHubResult.Success).primaryFile
        val check = OutputVerificationHelper.verifyFile(outFile, target.extension)
        assertTrue("Verification failed for ${outFile.name}: ${check.errorMessage}", check.isValid)
        return outFile
    }
}
