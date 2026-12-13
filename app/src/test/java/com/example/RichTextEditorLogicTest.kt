package com.example

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.example.data.model.PageFormatOptions
import com.example.util.ActiveTypingStyle
import com.example.util.HeadingLevel
import com.example.util.ListStyle
import com.example.util.OutputVerificationHelper
import com.example.util.RichAlignment
import com.example.util.RichDocument
import com.example.util.RichDocumentMutator
import com.example.util.RichTextExporters
import com.example.util.RichUndoRedoHistory
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.zip.ZipFile

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class RichTextEditorLogicTest {

    @Test
    fun `formatting spans headings lists alignment undo redo and find replace work cleanly`() {
        val history = RichUndoRedoHistory()
        var doc = RichDocument(text = "Title line\nFirst item\nSecond item")
        assertEquals(6, doc.wordCount())

        // Record & apply heading + center alignment to first line
        history.recordBeforeChange(doc)
        doc = RichDocumentMutator.setHeadingForSelection(doc, 0, 5, HeadingLevel.H1)
        doc = RichDocumentMutator.setAlignmentForSelection(doc, 0, 5, RichAlignment.CENTER)
        assertEquals(HeadingLevel.H1, doc.paragraphFormats[0]?.heading)
        assertEquals(RichAlignment.CENTER, doc.paragraphFormats[0]?.alignment)

        // Apply inline bold, italic, underline, strikethrough, font, size, colors
        history.recordBeforeChange(doc)
        doc = RichDocumentMutator.applyStyleToSelection(doc, 11, 16) {
            it.copy(
                bold = true,
                italic = true,
                underline = true,
                strikethrough = true,
                fontFamily = "Serif",
                fontSizePt = 18f,
                textColorArgb = 0xFFB91C1C.toInt(),
                highlightColorArgb = 0xFFFEF08A.toInt()
            )
        }
        assertTrue(doc.spans.any { it.bold && it.italic && it.underline && it.strikethrough && it.fontFamily == "Serif" })

        // Toggle bullet list on lines 1..2
        history.recordBeforeChange(doc)
        val (bulletDoc, _) = RichDocumentMutator.toggleListForSelection(doc, 11, doc.text.length, ListStyle.BULLET)
        doc = bulletDoc
        assertTrue(doc.text.contains("• First item"))
        assertTrue(doc.text.contains("• Second item"))

        // Toggle numbered list on lines 1..2
        val (numberedDoc, _) = RichDocumentMutator.toggleListForSelection(doc, 11, doc.text.length, ListStyle.NUMBERED)
        doc = numberedDoc
        assertTrue(doc.text.contains("1. First item"))
        assertTrue(doc.text.contains("2. Second item"))

        // Find and Replace
        val matches = RichDocumentMutator.findMatches(doc.text, "item", ignoreCase = true)
        assertEquals(2, matches.size)
        val (replacedDoc, replacedCount) = RichDocumentMutator.replaceAll(doc, "item", "entry")
        assertEquals(2, replacedCount)
        assertTrue(replacedDoc.text.contains("1. First entry"))
        assertTrue(replacedDoc.text.contains("2. Second entry"))

        // Undo & Redo
        assertTrue(history.canUndo)
        val undone = history.undo(replacedDoc)
        assertNotNull(undone)
        assertFalse(undone!!.text.contains("• First item"))
        assertTrue(history.canRedo)
        val redone = history.redo(undone)
        assertEquals(replacedDoc.text, redone?.text)

        // Typing with ActiveTypingStyle creates styled span on inserted characters
        val typed = RichDocumentMutator.applyTextChange(
            oldDoc = RichDocument(text = "Hello"),
            newText = "Hello World",
            activeStyle = ActiveTypingStyle(bold = true)
        )
        assertTrue(typed.spans.any { it.start == 5 && it.end == 11 && it.bold })
    }

    @Test
    fun `rich text exports to verified txt and docx files`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val tempDir = File(context.cacheDir, "rich_export_tests_${System.currentTimeMillis()}").apply { mkdirs() }

        var doc = RichDocument(text = "Project Summary\nKey deliverable ready")
        doc = RichDocumentMutator.setHeadingForSelection(doc, 0, 5, HeadingLevel.H1)
        doc = RichDocumentMutator.applyStyleToSelection(doc, 16, 19) {
            it.copy(bold = true, underline = true, highlightColorArgb = 0xFFFEF08A.toInt())
        }

        val txtFile = File(tempDir, "rich_out.txt")
        val txtRes = RichTextExporters.exportToTxt("Summary", doc, txtFile)
        assertTrue(OutputVerificationHelper.verifyFile(txtRes.file, "txt").isValid)
        assertTrue(txtFile.readText().contains("Key deliverable ready"))

        val docxFile = File(tempDir, "rich_out.docx")
        val docxRes = RichTextExporters.exportToDocx("Summary", doc, PageFormatOptions(), docxFile)
        assertTrue(OutputVerificationHelper.verifyFile(docxRes.file, "docx").isValid)
        ZipFile(docxFile).use { zip ->
            val xml = zip.getInputStream(zip.getEntry("word/document.xml")).bufferedReader().readText()
            assertTrue(xml.contains("Project Summary"))
            assertTrue(xml.contains("<w:b/>"))
            assertTrue(xml.contains("<w:u w:val=\"single\"/>"))
        }

        tempDir.deleteRecursively()
    }
}
