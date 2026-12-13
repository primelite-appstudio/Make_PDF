package com.example

import com.example.util.ConversionFidelity
import com.example.util.DocFormat
import com.example.util.DocumentFormatRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DocumentFormatRegistryTest {

    @Test
    fun `universe contains all 14 requested formats and pdf supports all 13 targets`() {
        val supported = DocFormat.allSupportedFormats
        assertEquals(14, supported.size)

        val fromPdfTargets = DocumentFormatRegistry.getSupportedTargets(DocFormat.PDF)
            .map { it.target }
            .toSet()
        val nonPdfFormats = supported.filter { it != DocFormat.PDF }.toSet()
        assertEquals(nonPdfFormats, fromPdfTargets)
    }

    @Test
    fun `every non-pdf supported format can convert to pdf`() {
        val nonPdfFormats = DocFormat.allSupportedFormats.filter { it != DocFormat.PDF }
        for (format in nonPdfFormats) {
            val option = DocumentFormatRegistry.getConversionOption(format, DocFormat.PDF)
            assertNotNull("Expected ${format.displayName} -> PDF to be supported", option)
            assertTrue(DocumentFormatRegistry.isConversionSupported(format, DocFormat.PDF))
        }
    }

    @Test
    fun `unsupported format hides all targets and returns false`() {
        assertTrue(DocumentFormatRegistry.getSupportedTargets(DocFormat.UNSUPPORTED).isEmpty())
        assertFalse(DocumentFormatRegistry.isConversionSupported(DocFormat.UNSUPPORTED, DocFormat.PDF))
        assertNull(DocumentFormatRegistry.getConversionOption(DocFormat.UNSUPPORTED, DocFormat.TXT))
        assertEquals(DocFormat.UNSUPPORTED, DocFormat.fromExtension("exe"))
        assertEquals(DocFormat.UNSUPPORTED, DocFormat.fromExtension(""))
    }

    @Test
    fun `pdf to raster images and images to pdf are marked full fidelity while lossy paths are marked`() {
        assertEquals(
            ConversionFidelity.FULL,
            DocumentFormatRegistry.getConversionOption(DocFormat.PDF, DocFormat.JPG)?.fidelity
        )
        assertEquals(
            ConversionFidelity.FULL,
            DocumentFormatRegistry.getConversionOption(DocFormat.PDF, DocFormat.PNG)?.fidelity
        )
        assertEquals(
            ConversionFidelity.FULL,
            DocumentFormatRegistry.getConversionOption(DocFormat.JPG, DocFormat.PDF)?.fidelity
        )
        assertEquals(
            ConversionFidelity.BASIC_LAYOUT,
            DocumentFormatRegistry.getConversionOption(DocFormat.PDF, DocFormat.DOCX)?.fidelity
        )
        assertEquals(
            ConversionFidelity.TEXT_ONLY,
            DocumentFormatRegistry.getConversionOption(DocFormat.PDF, DocFormat.TXT)?.fidelity
        )
        assertEquals(
            ConversionFidelity.TEXT_ONLY,
            DocumentFormatRegistry.getConversionOption(DocFormat.PNG, DocFormat.DOCX)?.fidelity
        )
    }
}
