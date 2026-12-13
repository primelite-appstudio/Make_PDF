package com.example.viewmodel

import android.app.Application
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.AppDatabase
import com.example.data.model.BatchFileItem
import com.example.data.model.BatchItemStatus
import com.example.data.model.BatchOperationType
import com.example.data.model.ConversionMode
import com.example.data.model.ConvertedDocument
import com.example.data.model.DocumentPage
import com.example.data.model.PageFormatOptions
import com.example.data.model.ShortenedUrlEntity
import com.example.data.repository.DocumentRepository
import androidx.compose.ui.text.TextRange
import com.example.data.model.HistoryTaskType
import com.example.ui.theme.ThemeMode
import com.example.util.ActiveTypingStyle
import com.example.util.ConversionHubResult
import com.example.util.DetectedFileInfo
import com.example.util.DocFormat
import com.example.util.FileActionsHelper
import com.example.util.FormatConverter
import com.example.util.HeadingLevel
import com.example.util.ListStyle
import com.example.util.OutputVerificationHelper
import com.example.util.PdfEngine
import com.example.util.QrCodeUtils
import com.example.util.RichAlignment
import com.example.util.RichDocument
import com.example.util.RichDocumentMutator
import com.example.util.RichTextExporters
import com.example.util.RichUndoRedoHistory
import com.example.util.SampleData
import com.example.util.UniversalConverterEngine
import com.example.util.UrlShortenResult
import com.example.util.UrlShortenerService
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.latin.TextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class PdfViewModel(application: Application) : AndroidViewModel(application) {

    private val repository: DocumentRepository
    val historyDocuments: StateFlow<List<ConvertedDocument>>

    private val _currentMode = MutableStateFlow(ConversionMode.TEXT_TO_PDF)
    val currentMode: StateFlow<ConversionMode> = _currentMode.asStateFlow()

    private val _editorTitle = MutableStateFlow("Document_Conversion_1")
    val editorTitle: StateFlow<String> = _editorTitle.asStateFlow()

    private val _editorText = MutableStateFlow(SampleData.SAMPLE_RESUME)
    val editorText: StateFlow<String> = _editorText.asStateFlow()

    private val _formatOptions = MutableStateFlow(PageFormatOptions())
    val formatOptions: StateFlow<PageFormatOptions> = _formatOptions.asStateFlow()

    private val _imageUris = MutableStateFlow<List<Uri>>(emptyList())
    val imageUris: StateFlow<List<Uri>> = _imageUris.asStateFlow()

    private val _reorganizerPages = MutableStateFlow<List<DocumentPage>>(emptyList())
    val reorganizerPages: StateFlow<List<DocumentPage>> = _reorganizerPages.asStateFlow()

    private val _isProcessing = MutableStateFlow(false)
    val isProcessing: StateFlow<Boolean> = _isProcessing.asStateFlow()

    private val _statusMessage = MutableStateFlow<String?>(null)
    val statusMessage: StateFlow<String?> = _statusMessage.asStateFlow()

    private val _lastExportedDocument = MutableStateFlow<ConvertedDocument?>(null)
    val lastExportedDocument: StateFlow<ConvertedDocument?> = _lastExportedDocument.asStateFlow()

    private val _extractedImagePaths = MutableStateFlow<List<String>>(emptyList())
    val extractedImagePaths: StateFlow<List<String>> = _extractedImagePaths.asStateFlow()

    private val _compressFile = MutableStateFlow<File?>(null)
    val compressFile: StateFlow<File?> = _compressFile.asStateFlow()

    private val _compressionLevel = MutableStateFlow(com.example.util.CompressionLevel.RECOMMENDED)
    val compressionLevel: StateFlow<com.example.util.CompressionLevel> = _compressionLevel.asStateFlow()

    private val _compressionResult = MutableStateFlow<com.example.util.CompressionResult?>(null)
    val compressionResult: StateFlow<com.example.util.CompressionResult?> = _compressionResult.asStateFlow()

    private val _compressionProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val compressionProgress: StateFlow<Pair<Int, Int>?> = _compressionProgress.asStateFlow()

    private val _exportPdfFile = MutableStateFlow<File?>(null)
    val exportPdfFile: StateFlow<File?> = _exportPdfFile.asStateFlow()

    private val _exportPdfPages = MutableStateFlow<List<DocumentPage>>(emptyList())
    val exportPdfPages: StateFlow<List<DocumentPage>> = _exportPdfPages.asStateFlow()

    private val _selectedExportPages = MutableStateFlow<Set<Int>>(emptySet())
    val selectedExportPages: StateFlow<Set<Int>> = _selectedExportPages.asStateFlow()

    private val _exportFormat = MutableStateFlow(com.example.util.ImageExportFormat.PNG)
    val exportFormat: StateFlow<com.example.util.ImageExportFormat> = _exportFormat.asStateFlow()

    private val _exportResolution = MutableStateFlow(com.example.util.ImageDpiResolution.HIGH)
    val exportResolution: StateFlow<com.example.util.ImageDpiResolution> = _exportResolution.asStateFlow()

    private val _exportedFiles = MutableStateFlow<List<File>>(emptyList())
    val exportedFiles: StateFlow<List<File>> = _exportedFiles.asStateFlow()

    private val _exportProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val exportProgress: StateFlow<Pair<Int, Int>?> = _exportProgress.asStateFlow()

    private val _batchOperation = MutableStateFlow(BatchOperationType.COMPRESS_PDFS)
    val batchOperation: StateFlow<BatchOperationType> = _batchOperation.asStateFlow()

    private val _batchQueue = MutableStateFlow<List<BatchFileItem>>(emptyList())
    val batchQueue: StateFlow<List<BatchFileItem>> = _batchQueue.asStateFlow()

    private val _batchProgress = MutableStateFlow<Pair<Int, Int>?>(null) // Pair(completed, total)
    val batchProgress: StateFlow<Pair<Int, Int>?> = _batchProgress.asStateFlow()

    private val _batchCompletedFiles = MutableStateFlow<List<File>>(emptyList())
    val batchCompletedFiles: StateFlow<List<File>> = _batchCompletedFiles.asStateFlow()

    private val _ocrScanResult = MutableStateFlow<com.example.data.model.OcrScanResult?>(null)
    val ocrScanResult: StateFlow<com.example.data.model.OcrScanResult?> = _ocrScanResult.asStateFlow()

    private val _webDavConfig = MutableStateFlow(com.example.data.model.WebDavConfig())
    val webDavConfig: StateFlow<com.example.data.model.WebDavConfig> = _webDavConfig.asStateFlow()

    private val _localSyncConfig = MutableStateFlow(com.example.data.model.LocalFolderSyncConfig())
    val localSyncConfig: StateFlow<com.example.data.model.LocalFolderSyncConfig> = _localSyncConfig.asStateFlow()

    private val _syncStatusLog = MutableStateFlow<String?>(null)
    val syncStatusLog: StateFlow<String?> = _syncStatusLog.asStateFlow()

    private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM)
    val themeMode: StateFlow<ThemeMode> = _themeMode.asStateFlow()

    private val _isDarkMode = MutableStateFlow<Boolean?>(null) // null = follow system, true = dark, false = light
    val isDarkMode: StateFlow<Boolean?> = _isDarkMode.asStateFlow()

    // Rich Text Editor state
    private val richUndoRedo = RichUndoRedoHistory()
    private val _richDocument = MutableStateFlow(RichDocument(text = SampleData.SAMPLE_RESUME))
    val richDocument: StateFlow<RichDocument> = _richDocument.asStateFlow()

    private val _activeTypingStyle = MutableStateFlow(ActiveTypingStyle())
    val activeTypingStyle: StateFlow<ActiveTypingStyle> = _activeTypingStyle.asStateFlow()

    private val _richSelection = MutableStateFlow(TextRange.Zero)
    val richSelection: StateFlow<TextRange> = _richSelection.asStateFlow()

    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()

    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()

    private val _editorVerifiedFile = MutableStateFlow<File?>(null)
    val editorVerifiedFile: StateFlow<File?> = _editorVerifiedFile.asStateFlow()

    // Conversion Hub state
    private val _hubDetectedFile = MutableStateFlow<DetectedFileInfo?>(null)
    val hubDetectedFile: StateFlow<DetectedFileInfo?> = _hubDetectedFile.asStateFlow()

    private val _hubSelectedTarget = MutableStateFlow<DocFormat?>(null)
    val hubSelectedTarget: StateFlow<DocFormat?> = _hubSelectedTarget.asStateFlow()

    private val _hubPdfImagePageIndex = MutableStateFlow<Int?>(0)
    val hubPdfImagePageIndex: StateFlow<Int?> = _hubPdfImagePageIndex.asStateFlow()

    private val _hubBusy = MutableStateFlow(false)
    val hubBusy: StateFlow<Boolean> = _hubBusy.asStateFlow()

    private val _hubProgress = MutableStateFlow(0f)
    val hubProgress: StateFlow<Float> = _hubProgress.asStateFlow()

    private val _hubProgressMessage = MutableStateFlow("")
    val hubProgressMessage: StateFlow<String> = _hubProgressMessage.asStateFlow()

    private val _hubResult = MutableStateFlow<ConversionHubResult.Success?>(null)
    val hubResult: StateFlow<ConversionHubResult.Success?> = _hubResult.asStateFlow()

    private val _hubError = MutableStateFlow<String?>(null)
    val hubError: StateFlow<String?> = _hubError.asStateFlow()

    // Favorites (tools & docs)
    private val _favoriteToolIds = MutableStateFlow<Set<String>>(emptySet())
    val favoriteToolIds: StateFlow<Set<String>> = _favoriteToolIds.asStateFlow()

    // Document Scanner state
    private val _scannedDocFile = MutableStateFlow<File?>(null)
    val scannedDocFile: StateFlow<File?> = _scannedDocFile.asStateFlow()

    private val _scannedPagePaths = MutableStateFlow<List<String>>(emptyList())
    val scannedPagePaths: StateFlow<List<String>> = _scannedPagePaths.asStateFlow()

    private val _scannerError = MutableStateFlow<String?>(null)
    val scannerError: StateFlow<String?> = _scannerError.asStateFlow()

    // Image to Text (ML Kit OCR) state
    private val _ocrImageUris = MutableStateFlow<List<Uri>>(emptyList())
    val ocrImageUris: StateFlow<List<Uri>> = _ocrImageUris.asStateFlow()

    private val _imageOcrText = MutableStateFlow("")
    val imageOcrText: StateFlow<String> = _imageOcrText.asStateFlow()

    private val _imageOcrProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val imageOcrProgress: StateFlow<Pair<Int, Int>?> = _imageOcrProgress.asStateFlow()

    private val _imageOcrError = MutableStateFlow<String?>(null)
    val imageOcrError: StateFlow<String?> = _imageOcrError.asStateFlow()

    private val _imageOcrSavedFile = MutableStateFlow<File?>(null)
    val imageOcrSavedFile: StateFlow<File?> = _imageOcrSavedFile.asStateFlow()

    // PDF to TXT state
    private val _pdfToTxtSourceFile = MutableStateFlow<File?>(null)
    val pdfToTxtSourceFile: StateFlow<File?> = _pdfToTxtSourceFile.asStateFlow()

    private val _pdfToTxtProgress = MutableStateFlow<Pair<Int, Int>?>(null)
    val pdfToTxtProgress: StateFlow<Pair<Int, Int>?> = _pdfToTxtProgress.asStateFlow()

    private val _pdfToTxtExtractedText = MutableStateFlow("")
    val pdfToTxtExtractedText: StateFlow<String> = _pdfToTxtExtractedText.asStateFlow()

    private val _pdfToTxtError = MutableStateFlow<String?>(null)
    val pdfToTxtError: StateFlow<String?> = _pdfToTxtError.asStateFlow()

    private val _pdfToTxtOutputFile = MutableStateFlow<File?>(null)
    val pdfToTxtOutputFile: StateFlow<File?> = _pdfToTxtOutputFile.asStateFlow()

    // QR Generator state
    private val _qrInputText = MutableStateFlow("https://")
    val qrInputText: StateFlow<String> = _qrInputText.asStateFlow()

    private val _qrSavedFile = MutableStateFlow<File?>(null)
    val qrSavedFile: StateFlow<File?> = _qrSavedFile.asStateFlow()

    // URL Shortener state
    val shortenedUrls: StateFlow<List<ShortenedUrlEntity>>
    private val _urlShortenLoading = MutableStateFlow(false)
    val urlShortenLoading: StateFlow<Boolean> = _urlShortenLoading.asStateFlow()

    private val _urlShortenError = MutableStateFlow<String?>(null)
    val urlShortenError: StateFlow<String?> = _urlShortenError.asStateFlow()

    private val _latestShortenedUrl = MutableStateFlow<ShortenedUrlEntity?>(null)
    val latestShortenedUrl: StateFlow<ShortenedUrlEntity?> = _latestShortenedUrl.asStateFlow()

    fun setThemeMode(mode: ThemeMode) {
        _themeMode.value = mode
        _isDarkMode.value = when (mode) {
            ThemeMode.SYSTEM -> null
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }
        val prefs = getApplication<Application>().getSharedPreferences("utility_suite_prefs", Context.MODE_PRIVATE)
        prefs.edit().putString("theme_mode", mode.name).apply()
    }

    fun toggleDarkMode(isDark: Boolean) {
        setThemeMode(if (isDark) ThemeMode.DARK else ThemeMode.LIGHT)
    }

    init {
        val db = AppDatabase.getDatabase(application)
        repository = DocumentRepository(db.documentDao(), db.shortenedUrlDao())

        val docsFlow = MutableStateFlow<List<ConvertedDocument>>(emptyList())
        historyDocuments = docsFlow.asStateFlow()

        val urlsFlow = MutableStateFlow<List<ShortenedUrlEntity>>(emptyList())
        shortenedUrls = urlsFlow.asStateFlow()

        viewModelScope.launch {
            repository.allDocuments.collect { list ->
                docsFlow.value = list
            }
        }

        viewModelScope.launch {
            repository.allShortenedUrls.collect { list ->
                urlsFlow.value = list
            }
        }

        // Load favorite tools and theme mode from local preferences
        val prefs = application.getSharedPreferences("utility_suite_prefs", Context.MODE_PRIVATE)
        val savedTheme = prefs.getString("theme_mode", ThemeMode.SYSTEM.name)
        val parsedTheme = ThemeMode.entries.firstOrNull { it.name == savedTheme } ?: ThemeMode.SYSTEM
        _themeMode.value = parsedTheme
        _isDarkMode.value = when (parsedTheme) {
            ThemeMode.SYSTEM -> null
            ThemeMode.LIGHT -> false
            ThemeMode.DARK -> true
        }

        val savedFavs = prefs.getStringSet("favorite_tool_ids", null)
        val migratedFavs = savedFavs?.map {
            if (it == "pdf_to_txt" || it == "convert_pdf" || it == "pdf_to_images") "conversion_hub" else it
        }?.toSet()
        _favoriteToolIds.value = migratedFavs ?: setOf("conversion_hub", "doc_scanner", "qr_generator")

        // Initialize sample pages for instant reorganization preview
        loadInitialSamplePages()
        loadSyncConfigs()
    }

    fun setMode(mode: ConversionMode) {
        _currentMode.value = mode
    }

    fun updateEditorTitle(title: String) {
        _editorTitle.value = title.ifBlank { "Untitled" }
    }

    fun updateEditorText(text: String) {
        _editorText.value = text
        _richDocument.value = _richDocument.value.copy(text = text)
    }

    fun updateFormatOptions(options: PageFormatOptions) {
        _formatOptions.value = options
    }

    /* -------------------------- RICH TEXT EDITOR -------------------------- */

    private fun refreshUndoRedoFlags() {
        _canUndo.value = richUndoRedo.canUndo
        _canRedo.value = richUndoRedo.canRedo
    }

    fun updateRichTextAndSelection(newText: String, selection: TextRange) {
        val oldDoc = _richDocument.value
        _richSelection.value = selection
        if (newText != oldDoc.text) {
            richUndoRedo.recordBeforeChange(oldDoc)
            val updated = RichDocumentMutator.applyTextChange(oldDoc, newText, _activeTypingStyle.value)
            _richDocument.value = updated
            _editorText.value = updated.text
            refreshUndoRedoFlags()
        }
    }

    fun toggleRichBold() = applyInlineFormattingToggle(
        toggleActive = { it.copy(bold = !it.bold) },
        applyToSpan = { span, active -> span.copy(bold = active.bold) }
    )

    fun toggleRichItalic() = applyInlineFormattingToggle(
        toggleActive = { it.copy(italic = !it.italic) },
        applyToSpan = { span, active -> span.copy(italic = active.italic) }
    )

    fun toggleRichUnderline() = applyInlineFormattingToggle(
        toggleActive = { it.copy(underline = !it.underline) },
        applyToSpan = { span, active -> span.copy(underline = active.underline) }
    )

    fun toggleRichStrikethrough() = applyInlineFormattingToggle(
        toggleActive = { it.copy(strikethrough = !it.strikethrough) },
        applyToSpan = { span, active -> span.copy(strikethrough = active.strikethrough) }
    )

    fun setRichFontFamily(family: String) = applyInlineFormattingToggle(
        toggleActive = { it.copy(fontFamily = family) },
        applyToSpan = { span, active -> span.copy(fontFamily = active.fontFamily) }
    )

    fun setRichFontSize(sizePt: Float) = applyInlineFormattingToggle(
        toggleActive = { it.copy(fontSizePt = sizePt) },
        applyToSpan = { span, active -> span.copy(fontSizePt = active.fontSizePt) }
    )

    fun setRichTextColor(argb: Int?) = applyInlineFormattingToggle(
        toggleActive = { it.copy(textColorArgb = argb) },
        applyToSpan = { span, active -> span.copy(textColorArgb = active.textColorArgb) }
    )

    fun setRichHighlightColor(argb: Int?) = applyInlineFormattingToggle(
        toggleActive = { it.copy(highlightColorArgb = argb) },
        applyToSpan = { span, active -> span.copy(highlightColorArgb = active.highlightColorArgb) }
    )

    private inline fun applyInlineFormattingToggle(
        toggleActive: (ActiveTypingStyle) -> ActiveTypingStyle,
        noinline applyToSpan: (com.example.util.RichTextSpan, ActiveTypingStyle) -> com.example.util.RichTextSpan
    ) {
        val nextActive = toggleActive(_activeTypingStyle.value)
        _activeTypingStyle.value = nextActive
        val sel = _richSelection.value
        val start = minOf(sel.start, sel.end)
        val end = maxOf(sel.start, sel.end)
        if (end > start) {
            val oldDoc = _richDocument.value
            richUndoRedo.recordBeforeChange(oldDoc)
            val updated = RichDocumentMutator.applyStyleToSelection(oldDoc, start, end) { span ->
                applyToSpan(span, nextActive)
            }
            _richDocument.value = updated
            refreshUndoRedoFlags()
        }
    }

    fun setRichHeading(heading: HeadingLevel) {
        val oldDoc = _richDocument.value
        richUndoRedo.recordBeforeChange(oldDoc)
        val sel = _richSelection.value
        _richDocument.value = RichDocumentMutator.setHeadingForSelection(oldDoc, sel.start, sel.end, heading)
        refreshUndoRedoFlags()
    }

    fun setRichAlignment(alignment: RichAlignment) {
        val oldDoc = _richDocument.value
        richUndoRedo.recordBeforeChange(oldDoc)
        val sel = _richSelection.value
        _richDocument.value = RichDocumentMutator.setAlignmentForSelection(oldDoc, sel.start, sel.end, alignment)
        refreshUndoRedoFlags()
    }

    fun toggleRichList(style: ListStyle) {
        val oldDoc = _richDocument.value
        richUndoRedo.recordBeforeChange(oldDoc)
        val sel = _richSelection.value
        val (updated, _) = RichDocumentMutator.toggleListForSelection(oldDoc, sel.start, sel.end, style)
        _richDocument.value = updated
        _editorText.value = updated.text
        _richSelection.value = TextRange(
            sel.start.coerceIn(0, updated.text.length),
            sel.end.coerceIn(0, updated.text.length)
        )
        refreshUndoRedoFlags()
    }

    fun undoRichEdit() {
        val prev = richUndoRedo.undo(_richDocument.value) ?: return
        _richDocument.value = prev
        _editorText.value = prev.text
        _richSelection.value = TextRange(prev.text.length)
        refreshUndoRedoFlags()
    }

    fun redoRichEdit() {
        val next = richUndoRedo.redo(_richDocument.value) ?: return
        _richDocument.value = next
        _editorText.value = next.text
        _richSelection.value = TextRange(next.text.length)
        refreshUndoRedoFlags()
    }

    fun replaceRichRange(range: IntRange, replacement: String) {
        val oldDoc = _richDocument.value
        richUndoRedo.recordBeforeChange(oldDoc)
        val updated = RichDocumentMutator.replaceRange(oldDoc, range, replacement)
        _richDocument.value = updated
        _editorText.value = updated.text
        val cursor = (range.first + replacement.length).coerceIn(0, updated.text.length)
        _richSelection.value = TextRange(cursor)
        refreshUndoRedoFlags()
    }

    fun replaceAllRich(query: String, replacement: String): Int {
        if (query.isEmpty()) return 0
        val oldDoc = _richDocument.value
        richUndoRedo.recordBeforeChange(oldDoc)
        val (updated, count) = RichDocumentMutator.replaceAll(oldDoc, query, replacement, ignoreCase = true)
        if (count > 0) {
            _richDocument.value = updated
            _editorText.value = updated.text
            _richSelection.value = TextRange(updated.text.length)
            refreshUndoRedoFlags()
        }
        return count
    }

    fun exportRichDocument(formatExt: String) {
        viewModelScope.launch {
            _isProcessing.value = true
            _editorVerifiedFile.value = null
            try {
                val context = getApplication<Application>()
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val safeTitle = _editorTitle.value.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "Document" }
                val ext = formatExt.lowercase()
                val outFile = File(getExportDir(context), "${safeTitle}_$timestamp.$ext")

                val exportResult = withContext(Dispatchers.IO) {
                    when (ext) {
                        "pdf" -> RichTextExporters.exportToPdf(context, _editorTitle.value, _richDocument.value, _formatOptions.value, outFile)
                        "docx" -> RichTextExporters.exportToDocx(_editorTitle.value, _richDocument.value, _formatOptions.value, outFile)
                        "txt" -> RichTextExporters.exportToTxt(_editorTitle.value, _richDocument.value, outFile)
                        else -> throw IllegalArgumentException("Unsupported export format: $ext")
                    }
                }

                val doc = ConvertedDocument(
                    title = _editorTitle.value,
                    originalType = "RICH_TEXT",
                    targetType = ext.uppercase(),
                    filePath = exportResult.file.absolutePath,
                    fileSizeFormatted = formatFileSize(exportResult.file.length()),
                    pageCount = exportResult.pageCount,
                    taskType = HistoryTaskType.EDIT.id,
                    resultSummary = "Exported ${ext.uppercase()} • ${exportResult.verificationDetail} (${formatFileSize(exportResult.file.length())})"
                )
                val id = repository.saveDocument(doc)
                _lastExportedDocument.value = doc.copy(id = id)
                _editorVerifiedFile.value = exportResult.file
                _statusMessage.value = "Exported ${exportResult.file.name}"
            } catch (e: Exception) {
                e.printStackTrace()
                _editorVerifiedFile.value = null
                _statusMessage.value = e.message ?: "Export failed."
            } finally {
                _isProcessing.value = false
            }
        }
    }

    /* -------------------------- CONVERSION HUB -------------------------- */

    fun inspectFileForHubFromUri(uri: Uri) {
        viewModelScope.launch {
            _hubBusy.value = true
            _hubError.value = null
            _hubResult.value = null
            _hubProgress.value = 0.2f
            _hubProgressMessage.value = "Inspecting file..."
            try {
                val context = getApplication<Application>()
                val displayName = getUriFileName(context, uri) ?: "SelectedFile_${System.currentTimeMillis()}"
                val safeName = displayName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                val cacheFile = File(context.cacheDir, "hub_src_${System.currentTimeMillis()}_$safeName")
                withContext(Dispatchers.IO) {
                    FileActionsHelper.copyUriToFile(context, uri, cacheFile)
                }
                val info = UniversalConverterEngine.inspectPickedFile(context, cacheFile, displayName)
                _hubDetectedFile.value = info
                _hubSelectedTarget.value = info.supportedTargets.firstOrNull()?.target
                _hubPdfImagePageIndex.value = if (info.pdfPageCount > 1) null else 0
            } catch (e: Exception) {
                _hubDetectedFile.value = null
                _hubSelectedTarget.value = null
                _hubError.value = e.message ?: "Could not inspect selected file."
            } finally {
                _hubBusy.value = false
                _hubProgress.value = 0f
                _hubProgressMessage.value = ""
            }
        }
    }

    fun inspectFileForHubFromFile(file: File) {
        viewModelScope.launch {
            _hubBusy.value = true
            _hubError.value = null
            _hubResult.value = null
            try {
                val context = getApplication<Application>()
                val info = UniversalConverterEngine.inspectPickedFile(context, file, file.name)
                _hubDetectedFile.value = info
                _hubSelectedTarget.value = info.supportedTargets.firstOrNull()?.target
                _hubPdfImagePageIndex.value = if (info.pdfPageCount > 1) null else 0
            } catch (e: Exception) {
                _hubDetectedFile.value = null
                _hubSelectedTarget.value = null
                _hubError.value = e.message ?: "Could not inspect file."
            } finally {
                _hubBusy.value = false
            }
        }
    }

    fun selectHubTarget(format: DocFormat) {
        _hubSelectedTarget.value = format
        _hubError.value = null
    }

    fun selectHubPdfImagePage(pageIndex: Int?) {
        _hubPdfImagePageIndex.value = pageIndex
    }

    fun clearHubError() {
        _hubError.value = null
    }

    fun convertHubFile() {
        val srcInfo = _hubDetectedFile.value ?: return
        val target = _hubSelectedTarget.value ?: return
        if (!srcInfo.isSupported) {
            _hubError.value = "Not supported yet"
            return
        }
        viewModelScope.launch {
            _hubBusy.value = true
            _hubError.value = null
            _hubResult.value = null
            _hubProgress.value = 0.05f
            _hubProgressMessage.value = "Starting conversion..."
            try {
                val context = getApplication<Application>()
                when (
                    val res = UniversalConverterEngine.convertFile(
                        context = context,
                        sourceInfo = srcInfo,
                        targetFormat = target,
                        pdfImagePageIndex = _hubPdfImagePageIndex.value
                    ) { frac, msg ->
                        _hubProgress.value = frac
                        _hubProgressMessage.value = msg
                    }
                ) {
                    is ConversionHubResult.Success -> {
                        val doc = ConvertedDocument(
                            title = res.primaryFile.nameWithoutExtension,
                            originalType = res.sourceFormat.displayName,
                            targetType = res.targetFormat.displayName,
                            filePath = res.primaryFile.absolutePath,
                            fileSizeFormatted = formatFileSize(res.primaryFile.length()),
                            pageCount = res.allFiles.size,
                            taskType = HistoryTaskType.CONVERSION.id,
                            resultSummary = "${res.sourceFormat.displayName} → ${res.targetFormat.displayName} (${res.fidelity.badgeLabel}) • ${res.verificationDetail}"
                        )
                        val id = repository.saveDocument(doc)
                        _lastExportedDocument.value = doc.copy(id = id)
                        _hubResult.value = res
                    }
                    is ConversionHubResult.Error -> {
                        _hubError.value = res.message
                    }
                }
            } catch (e: Exception) {
                _hubError.value = e.message ?: "Conversion failed."
            } finally {
                _hubBusy.value = false
            }
        }
    }

    fun clearStatusMessage() {
        _statusMessage.value = null
    }

    fun setImageUris(uris: List<Uri>) {
        _imageUris.value = uris
        _statusMessage.value = "${uris.size} image(s) selected for PDF creation"
    }

    fun addImageUri(uri: Uri) {
        _imageUris.value = _imageUris.value + uri
        _statusMessage.value = "Image added"
    }

    fun removeImageUri(uri: Uri) {
        _imageUris.value = _imageUris.value.filter { it != uri }
    }

    fun moveImageUp(index: Int) {
        val current = _imageUris.value.toMutableList()
        if (index > 0 && index < current.size) {
            val item = current.removeAt(index)
            current.add(index - 1, item)
            _imageUris.value = current
        }
    }

    fun moveImageDown(index: Int) {
        val current = _imageUris.value.toMutableList()
        if (index >= 0 && index < current.size - 1) {
            val item = current.removeAt(index)
            current.add(index + 1, item)
            _imageUris.value = current
        }
    }

    fun clearImageUris() {
        _imageUris.value = emptyList()
    }

    private val _targetFormatResult = MutableStateFlow<File?>(null)
    val targetFormatResult: StateFlow<File?> = _targetFormatResult.asStateFlow()

    fun clearTargetFormatResult() {
        _targetFormatResult.value = null
    }

    fun convertPdfToTargetFormat(
        pdfFile: File,
        targetFormat: String,
        pageIndices: Set<Int> = emptySet()
    ) {
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                val context = getApplication<Application>()
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val cleanTitle = pdfFile.nameWithoutExtension.replace(" ", "_")
                val exportDir = getExportDir(context)

                val outputFile = when (targetFormat.uppercase()) {
                    "DOCX", "WORD" -> {
                        val pages = FormatConverter.extractTextByPages(context, pdfFile, pageIndices)
                        val file = File(exportDir, "${cleanTitle}_$timestamp.docx")
                        FormatConverter.createDocx(cleanTitle, pages, file)
                    }
                    "TXT", "TEXT" -> {
                        val pages = FormatConverter.extractTextByPages(context, pdfFile, pageIndices)
                        val file = File(exportDir, "${cleanTitle}_$timestamp.txt")
                        FormatConverter.createPlainText(cleanTitle, pages, file)
                    }
                    "MD", "MARKDOWN" -> {
                        val pages = FormatConverter.extractTextByPages(context, pdfFile, pageIndices)
                        val file = File(exportDir, "${cleanTitle}_$timestamp.md")
                        FormatConverter.createMarkdown(cleanTitle, pages, file)
                    }
                    "HTML", "WEBPAGE" -> {
                        val pages = FormatConverter.extractTextByPages(context, pdfFile, pageIndices)
                        val file = File(exportDir, "${cleanTitle}_$timestamp.html")
                        FormatConverter.createHtml(cleanTitle, pages, file)
                    }
                    "CSV" -> {
                        val pages = FormatConverter.extractTextByPages(context, pdfFile, pageIndices)
                        val file = File(exportDir, "${cleanTitle}_$timestamp.csv")
                        FormatConverter.createCsv(cleanTitle, pages, file)
                    }
                    "JSON" -> {
                        val pages = FormatConverter.extractTextByPages(context, pdfFile, pageIndices)
                        val file = File(exportDir, "${cleanTitle}_$timestamp.json")
                        FormatConverter.createJson(cleanTitle, pages, file)
                    }
                    "ZIP" -> {
                        val imgFiles = PdfEngine.exportPdfPagesAsImages(
                            context = context,
                            pdfFile = pdfFile,
                            targetPageIndices = pageIndices,
                            format = _exportFormat.value,
                            resolution = _exportResolution.value
                        )
                        val zipFile = File(exportDir, "${cleanTitle}_Images_$timestamp.zip")
                        FormatConverter.createZipArchive(imgFiles, zipFile)
                    }
                    else -> {
                        val pages = FormatConverter.extractTextByPages(context, pdfFile, pageIndices)
                        val file = File(exportDir, "${cleanTitle}_$timestamp.txt")
                        FormatConverter.createPlainText(cleanTitle, pages, file)
                    }
                }

                val doc = ConvertedDocument(
                    title = "${cleanTitle}_$targetFormat",
                    originalType = "PDF",
                    targetType = targetFormat.uppercase(),
                    filePath = outputFile.absolutePath,
                    fileSizeFormatted = formatFileSize(outputFile.length()),
                    pageCount = 1
                )
                val id = repository.saveDocument(doc)
                _lastExportedDocument.value = doc.copy(id = id)
                _targetFormatResult.value = outputFile
                _statusMessage.value = "Converted PDF to $targetFormat successfully!"
            } catch (e: Exception) {
                e.printStackTrace()
                _statusMessage.value = "Conversion failed: ${e.message}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun loadSampleTemplate(type: String) {
        _lastExportedDocument.value = null
        _editorVerifiedFile.value = null
        richUndoRedo.clear()
        when (type) {
            "Resume" -> {
                _editorTitle.value = "Software_Engineer_Resume"
                _editorText.value = SampleData.SAMPLE_RESUME
                _richDocument.value = RichDocument(text = SampleData.SAMPLE_RESUME)
            }
            "Invoice" -> {
                _editorTitle.value = "Invoice_2026_084"
                _editorText.value = SampleData.SAMPLE_INVOICE
                _richDocument.value = RichDocument(text = SampleData.SAMPLE_INVOICE)
            }
            "Notes" -> {
                _editorTitle.value = "Project_Sync_Notes"
                _editorText.value = SampleData.SAMPLE_MEETING_NOTES
                _richDocument.value = RichDocument(text = SampleData.SAMPLE_MEETING_NOTES)
            }
        }
        refreshUndoRedoFlags()
        _statusMessage.value = "$type template loaded"
    }

    fun convertTextToPdf() {
        exportRichDocument("pdf")
    }

    fun convertImagesToPdf() {
        if (_imageUris.value.isEmpty()) {
            _statusMessage.value = "Please select at least one image"
            return
        }

        viewModelScope.launch {
            _isProcessing.value = true
            _editorVerifiedFile.value = null
            try {
                val context = getApplication<Application>()
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val fileName = "${_editorTitle.value.replace(" ", "_")}_images_$timestamp.pdf"
                val outFile = File(getExportDir(context), fileName)

                val pageCount = PdfEngine.generatePdfFromImages(
                    context,
                    _imageUris.value,
                    _formatOptions.value,
                    outFile
                )
                val check = withContext(Dispatchers.IO) { OutputVerificationHelper.verifyFile(outFile, "pdf") }
                if (!check.isValid) {
                    outFile.delete()
                    throw IllegalStateException(check.errorMessage)
                }

                val doc = ConvertedDocument(
                    title = "${_editorTitle.value}_Images",
                    originalType = "JPEG/PNG",
                    targetType = "PDF",
                    filePath = outFile.absolutePath,
                    fileSizeFormatted = formatFileSize(outFile.length()),
                    pageCount = pageCount,
                    taskType = HistoryTaskType.CONVERSION.id,
                    resultSummary = "Converted ${_imageUris.value.size} borderless image(s) to PDF (${check.detail})"
                )

                val id = repository.saveDocument(doc)
                _lastExportedDocument.value = doc.copy(id = id)
                _editorVerifiedFile.value = outFile
                _statusMessage.value = "Successfully created PDF from ${_imageUris.value.size} images!"

            } catch (e: Exception) {
                e.printStackTrace()
                _editorVerifiedFile.value = null
                _statusMessage.value = "Error converting images: ${e.message}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun loadPdfForReorganizationFromUri(uri: Uri) {
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                val context = getApplication<Application>()
                val cacheFile = File(context.cacheDir, "imported_${System.currentTimeMillis()}.pdf")

                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(cacheFile).use { output ->
                        input.copyTo(output)
                    }
                }

                val pages = PdfEngine.renderPdfPagesToBitmaps(context, cacheFile)
                _reorganizerPages.value = pages
                _statusMessage.value = "Loaded ${pages.size} PDF pages for reorganization"

            } catch (e: Exception) {
                e.printStackTrace()
                _statusMessage.value = "Error opening PDF file: ${e.message}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun loadPdfForReorganizationFromFile(file: File) {
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                val context = getApplication<Application>()
                val pages = PdfEngine.renderPdfPagesToBitmaps(context, file)
                _reorganizerPages.value = pages
                _statusMessage.value = "Loaded ${pages.size} PDF pages for editing"
            } catch (e: Exception) {
                e.printStackTrace()
                _statusMessage.value = "Error opening PDF: ${e.message}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun loadPdfIntoDocumentEditor(file: File, onLoaded: () -> Unit = {}) {
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                val context = getApplication<Application>()
                val ocrResult = PdfEngine.performOcrOnPdf(context, file)
                richUndoRedo.clear()
                _editorVerifiedFile.value = null
                _editorTitle.value = file.nameWithoutExtension.replace(" ", "_")
                _editorText.value = ocrResult.extractedText
                _richDocument.value = RichDocument(text = ocrResult.extractedText)
                _currentMode.value = ConversionMode.TEXT_TO_PDF
                refreshUndoRedoFlags()
                _statusMessage.value = "Extracted text loaded into Document Editor!"
                onLoaded()
            } catch (e: Exception) {
                e.printStackTrace()
                _statusMessage.value = "Error extracting text: ${e.message}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun movePage(fromIndex: Int, toIndex: Int) {
        val list = _reorganizerPages.value.toMutableList()
        if (fromIndex in list.indices && toIndex in list.indices) {
            val item = list.removeAt(fromIndex)
            list.add(toIndex, item)
            _reorganizerPages.value = list
        }
    }

    fun rotatePage(pageId: String) {
        val list = _reorganizerPages.value.map { page ->
            if (page.id == pageId) {
                val newRotation = (page.rotationDegrees + 90f) % 360f
                page.copy(rotationDegrees = newRotation)
            } else page
        }
        _reorganizerPages.value = list
    }

    fun deletePage(pageId: String) {
        _reorganizerPages.value = _reorganizerPages.value.filter { it.id != pageId }
        _statusMessage.value = "Page removed"
    }

    fun duplicatePage(pageId: String) {
        val list = _reorganizerPages.value.toMutableList()
        val index = list.indexOfFirst { it.id == pageId }
        if (index != -1) {
            val page = list[index]
            val duplicate = page.copy(id = UUID.randomUUID().toString())
            list.add(index + 1, duplicate)
            _reorganizerPages.value = list
            _statusMessage.value = "Page duplicated"
        }
    }

    fun addBlankPage() {
        val newPage = DocumentPage(
            id = UUID.randomUUID().toString(),
            pageIndex = _reorganizerPages.value.size,
            isBlankPage = true,
            textContent = "Notes Page ${_reorganizerPages.value.size + 1}"
        )
        _reorganizerPages.value = _reorganizerPages.value + newPage
        _statusMessage.value = "Blank page added"
    }

    fun exportReorganizedPdf() {
        if (_reorganizerPages.value.isEmpty()) {
            _statusMessage.value = "No pages to export"
            return
        }

        viewModelScope.launch {
            _isProcessing.value = true
            try {
                val context = getApplication<Application>()
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val fileName = "Reorganized_${_editorTitle.value.replace(" ", "_")}_$timestamp.pdf"
                val outFile = File(getExportDir(context), fileName)

                val pageCount = PdfEngine.saveReorganizedPdf(
                    context,
                    _reorganizerPages.value,
                    _formatOptions.value,
                    outFile
                )
                val check = withContext(Dispatchers.IO) { OutputVerificationHelper.verifyFile(outFile, "pdf") }
                if (!check.isValid) {
                    outFile.delete()
                    throw IllegalStateException(check.errorMessage)
                }

                val doc = ConvertedDocument(
                    title = "Reorganized_${_editorTitle.value}",
                    originalType = "PDF/Pages",
                    targetType = "PDF",
                    filePath = outFile.absolutePath,
                    fileSizeFormatted = formatFileSize(outFile.length()),
                    pageCount = pageCount,
                    taskType = HistoryTaskType.MERGE.id,
                    resultSummary = "Merged & reorganized $pageCount page(s) (${formatFileSize(outFile.length())})"
                )

                val id = repository.saveDocument(doc)
                _lastExportedDocument.value = doc.copy(id = id)
                _statusMessage.value = "Reorganized PDF exported successfully ($pageCount pages)!"

            } catch (e: Exception) {
                e.printStackTrace()
                _statusMessage.value = "Error exporting reorganized PDF: ${e.message}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun extractPdfToImages(pdfFile: File) {
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                val context = getApplication<Application>()
                val pages = PdfEngine.renderPdfPagesToBitmaps(context, pdfFile, scaleFactor = 2.5f)
                val paths = pages.mapNotNull { it.bitmapPath }
                _extractedImagePaths.value = paths

                if (paths.isNotEmpty()) {
                    val doc = ConvertedDocument(
                        title = "Extracted_${pdfFile.nameWithoutExtension}",
                        originalType = "PDF",
                        targetType = "IMAGES",
                        filePath = paths.first(),
                        fileSizeFormatted = formatFileSize(pdfFile.length()),
                        pageCount = paths.size
                    )
                    repository.saveDocument(doc)
                    _statusMessage.value = "Extracted ${paths.size} high-res page image(s)"
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _statusMessage.value = "Error extracting PDF images: ${e.message}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun setCompressionLevel(level: com.example.util.CompressionLevel) {
        _compressionLevel.value = level
    }

    fun setCompressFile(file: File) {
        _compressFile.value = file
        _compressionResult.value = null
        _compressionProgress.value = null
        _statusMessage.value = "Selected ${file.name} (${formatFileSize(file.length())}) for compression"
    }

    fun setCompressFileFromUri(uri: Uri) {
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                val context = getApplication<Application>()
                val cacheFile = File(context.cacheDir, "compress_source_${System.currentTimeMillis()}.pdf")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(cacheFile).use { output ->
                        input.copyTo(output)
                    }
                }
                if (cacheFile.exists() && cacheFile.length() > 0) {
                    setCompressFile(cacheFile)
                } else {
                    _statusMessage.value = "Unable to read selected PDF file"
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _statusMessage.value = "Error opening PDF: ${e.message}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun compressSelectedPdf() {
        val sourceFile = _compressFile.value
        if (sourceFile == null || !sourceFile.exists()) {
            _statusMessage.value = "Please select a valid PDF file to compress"
            return
        }

        viewModelScope.launch {
            _isProcessing.value = true
            _compressionProgress.value = Pair(0, 1)
            try {
                val context = getApplication<Application>()
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val cleanTitle = sourceFile.nameWithoutExtension.removePrefix("compress_source_")
                val fileName = "Compressed_${cleanTitle}_$timestamp.pdf"
                val outFile = File(getExportDir(context), fileName)

                val result = PdfEngine.compressPdf(
                    context = context,
                    inputFile = sourceFile,
                    level = _compressionLevel.value,
                    outputFile = outFile,
                    onProgress = { current, total ->
                        _compressionProgress.value = Pair(current, total)
                    }
                )
                val check = withContext(Dispatchers.IO) { OutputVerificationHelper.verifyFile(outFile, "pdf") }
                if (!check.isValid) {
                    outFile.delete()
                    throw IllegalStateException(check.errorMessage)
                }

                _compressionResult.value = result

                val savedPercentage = result.reductionPercentage
                val doc = ConvertedDocument(
                    title = "Compressed_${cleanTitle}",
                    originalType = "PDF (${formatFileSize(result.originalSize)})",
                    targetType = "PDF",
                    filePath = outFile.absolutePath,
                    fileSizeFormatted = formatFileSize(result.compressedSize),
                    pageCount = result.pageCount,
                    taskType = HistoryTaskType.COMPRESS.id,
                    resultSummary = "Compressed ${formatFileSize(result.originalSize)} → ${formatFileSize(result.compressedSize)} ($savedPercentage% saved)"
                )

                val id = repository.saveDocument(doc)
                _lastExportedDocument.value = doc.copy(id = id)

                _statusMessage.value = if (savedPercentage > 0) {
                    "PDF Compressed! Saved $savedPercentage% (${formatFileSize(result.originalSize)} -> ${formatFileSize(result.compressedSize)})"
                } else {
                    "PDF processed cleanly (${formatFileSize(result.compressedSize)})"
                }

            } catch (e: Exception) {
                e.printStackTrace()
                _compressionResult.value = null
                _statusMessage.value = "Error compressing PDF: ${e.message}"
            } finally {
                _isProcessing.value = false
                _compressionProgress.value = null
            }
        }
    }

    fun resetCompression() {
        _compressFile.value = null
        _compressionResult.value = null
        _compressionProgress.value = null
    }

    fun setExportPdfFile(file: File) {
        _exportPdfFile.value = file
        _exportedFiles.value = emptyList()
        _exportProgress.value = null
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                val context = getApplication<Application>()
                val pages = PdfEngine.renderPdfPagesToBitmaps(context, file, scaleFactor = 1.5f)
                _exportPdfPages.value = pages
                _selectedExportPages.value = pages.map { it.pageIndex }.toSet()
                _statusMessage.value = "Loaded ${pages.size} page(s) from ${file.name}"
            } catch (e: Exception) {
                e.printStackTrace()
                _statusMessage.value = "Error reading PDF pages: ${e.message}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun setExportPdfFileFromUri(uri: Uri) {
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                val context = getApplication<Application>()
                val cacheFile = File(context.cacheDir, "export_source_${System.currentTimeMillis()}.pdf")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(cacheFile).use { output ->
                        input.copyTo(output)
                    }
                }
                if (cacheFile.exists() && cacheFile.length() > 0) {
                    setExportPdfFile(cacheFile)
                } else {
                    _statusMessage.value = "Unable to read selected PDF file"
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _statusMessage.value = "Error opening PDF: ${e.message}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun togglePageSelectionForExport(pageIndex: Int) {
        val current = _selectedExportPages.value.toMutableSet()
        if (current.contains(pageIndex)) {
            current.remove(pageIndex)
        } else {
            current.add(pageIndex)
        }
        _selectedExportPages.value = current
    }

    fun selectAllExportPages() {
        _selectedExportPages.value = _exportPdfPages.value.map { it.pageIndex }.toSet()
    }

    fun deselectAllExportPages() {
        _selectedExportPages.value = emptySet()
    }

    fun setExportFormat(format: com.example.util.ImageExportFormat) {
        _exportFormat.value = format
    }

    fun setExportResolution(resolution: com.example.util.ImageDpiResolution) {
        _exportResolution.value = resolution
    }

    fun exportSelectedPagesAsImages() {
        val pdfFile = _exportPdfFile.value
        if (pdfFile == null || !pdfFile.exists()) {
            _statusMessage.value = "Please select a PDF file first"
            return
        }

        val pages = _selectedExportPages.value
        if (pages.isEmpty()) {
            _statusMessage.value = "Please select at least one page to export"
            return
        }

        viewModelScope.launch {
            _isProcessing.value = true
            _exportProgress.value = Pair(0, pages.size)
            try {
                val context = getApplication<Application>()
                val files = PdfEngine.exportPdfPagesAsImages(
                    context = context,
                    pdfFile = pdfFile,
                    targetPageIndices = pages,
                    format = _exportFormat.value,
                    resolution = _exportResolution.value,
                    onProgress = { current, total ->
                        _exportProgress.value = Pair(current, total)
                    }
                )

                _exportedFiles.value = files

                if (files.isNotEmpty()) {
                    val cleanTitle = pdfFile.nameWithoutExtension.removePrefix("export_source_")
                    val totalBytes = files.sumOf { it.length() }
                    val doc = ConvertedDocument(
                        title = "Exported_${cleanTitle}_${files.size}Imgs",
                        originalType = "PDF (${pages.size} pages)",
                        targetType = _exportFormat.value.name,
                        filePath = files.first().absolutePath,
                        fileSizeFormatted = formatFileSize(totalBytes),
                        pageCount = files.size
                    )
                    val id = repository.saveDocument(doc)
                    _lastExportedDocument.value = doc.copy(id = id)
                    _statusMessage.value = "Successfully exported ${files.size} page image(s) as ${_exportFormat.value.label}!"
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _statusMessage.value = "Error exporting images: ${e.message}"
            } finally {
                _isProcessing.value = false
                _exportProgress.value = null
            }
        }
    }

    fun resetPdfToImagesExport() {
        _exportPdfFile.value = null
        _exportPdfPages.value = emptyList()
        _selectedExportPages.value = emptySet()
        _exportedFiles.value = emptyList()
        _exportProgress.value = null
    }

    fun setBatchOperation(operation: BatchOperationType) {
        _batchOperation.value = operation
        _batchQueue.value = emptyList()
        _batchCompletedFiles.value = emptyList()
        _batchProgress.value = null
    }

    fun addBatchUris(uris: List<Uri>) {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            val currentQueue = _batchQueue.value.toMutableList()

            for (uri in uris) {
                try {
                    val name = getUriFileName(context, uri) ?: "Document_${System.currentTimeMillis()}"
                    val tempFile = File(context.cacheDir, "batch_in_${System.currentTimeMillis()}_${name}")
                    context.contentResolver.openInputStream(uri)?.use { input ->
                        FileOutputStream(tempFile).use { output ->
                            input.copyTo(output)
                        }
                    }
                    if (tempFile.exists() && tempFile.length() > 0) {
                        currentQueue.add(
                            BatchFileItem(
                                name = name,
                                sizeBytes = tempFile.length(),
                                uri = uri,
                                localFile = tempFile
                            )
                        )
                    }
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }

            _batchQueue.value = currentQueue
            _statusMessage.value = "Added ${uris.size} document(s) to batch queue"
        }
    }

    fun addBatchFiles(files: List<File>) {
        val currentQueue = _batchQueue.value.toMutableList()
        for (file in files) {
            if (file.exists() && file.length() > 0) {
                currentQueue.add(
                    BatchFileItem(
                        name = file.name,
                        sizeBytes = file.length(),
                        localFile = file
                    )
                )
            }
        }
        _batchQueue.value = currentQueue
        _statusMessage.value = "Added ${files.size} file(s) to batch queue"
    }

    fun removeBatchItem(id: String) {
        _batchQueue.value = _batchQueue.value.filter { it.id != id }
    }

    fun clearBatchQueue() {
        _batchQueue.value = emptyList()
        _batchCompletedFiles.value = emptyList()
        _batchProgress.value = null
    }

    fun processBatchQueue() {
        val queue = _batchQueue.value.filter { it.status != BatchItemStatus.COMPLETED }
        if (queue.isEmpty()) {
            _statusMessage.value = "Batch queue is empty"
            return
        }

        viewModelScope.launch(Dispatchers.IO) {
            _isProcessing.value = true
            val totalCount = _batchQueue.value.size
            var completedCount = _batchQueue.value.count { it.status == BatchItemStatus.COMPLETED }
            _batchProgress.value = Pair(completedCount, totalCount)

            val context = getApplication<Application>()
            val operation = _batchOperation.value
            val completedList = _batchCompletedFiles.value.toMutableList()

            val updatedQueue = _batchQueue.value.toMutableList()

            for (i in updatedQueue.indices) {
                val item = updatedQueue[i]
                if (item.status == BatchItemStatus.COMPLETED) continue

                val input = item.localFile
                if (input == null || !input.exists()) {
                    updatedQueue[i] = item.copy(status = BatchItemStatus.FAILED, errorMessage = "File not found")
                    _batchQueue.value = updatedQueue.toList()
                    continue
                }

                updatedQueue[i] = item.copy(status = BatchItemStatus.PROCESSING, progressMessage = "Processing...")
                _batchQueue.value = updatedQueue.toList()

                try {
                    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                    val cleanTitle = input.nameWithoutExtension.removePrefix("batch_in_")

                    when (operation) {
                        BatchOperationType.COMPRESS_PDFS -> {
                            val outFile = File(getExportDir(context), "BatchCompressed_${cleanTitle}_$timestamp.pdf")
                            val result = PdfEngine.compressPdf(
                                context = context,
                                inputFile = input,
                                level = _compressionLevel.value,
                                outputFile = outFile
                            )

                            val check = OutputVerificationHelper.verifyFile(outFile, "pdf")
                            if (!check.isValid) {
                                outFile.delete()
                                throw IllegalStateException(check.errorMessage)
                            }
                            val doc = ConvertedDocument(
                                title = "BatchCompressed_${cleanTitle}",
                                originalType = "PDF (${formatFileSize(result.originalSize)})",
                                targetType = "PDF",
                                filePath = outFile.absolutePath,
                                fileSizeFormatted = formatFileSize(result.compressedSize),
                                pageCount = result.pageCount,
                                taskType = HistoryTaskType.COMPRESS.id,
                                resultSummary = "Compressed ${formatFileSize(result.originalSize)} → ${formatFileSize(result.compressedSize)} (${result.reductionPercentage}% saved)"
                            )
                            repository.saveDocument(doc)

                            updatedQueue[i] = item.copy(
                                status = BatchItemStatus.COMPLETED,
                                progressMessage = "Saved ${result.reductionPercentage}% (${formatFileSize(result.compressedSize)})",
                                outputFile = outFile
                            )
                            completedList.add(outFile)
                        }

                        BatchOperationType.PDF_TO_IMAGES -> {
                            val imgFiles = PdfEngine.exportPdfPagesAsImages(
                                context = context,
                                pdfFile = input,
                                targetPageIndices = emptySet(), // all pages
                                format = _exportFormat.value,
                                resolution = _exportResolution.value
                            )
                            if (imgFiles.isNotEmpty()) {
                                val totalBytes = imgFiles.sumOf { it.length() }
                                val doc = ConvertedDocument(
                                    title = "BatchImages_${cleanTitle}",
                                    originalType = "PDF",
                                    targetType = _exportFormat.value.name,
                                    filePath = imgFiles.first().absolutePath,
                                    fileSizeFormatted = formatFileSize(totalBytes),
                                    pageCount = imgFiles.size
                                )
                                repository.saveDocument(doc)

                                updatedQueue[i] = item.copy(
                                    status = BatchItemStatus.COMPLETED,
                                    progressMessage = "Extracted ${imgFiles.size} image(s)",
                                    outputFile = imgFiles.first()
                                )
                                completedList.addAll(imgFiles)
                            } else {
                                updatedQueue[i] = item.copy(status = BatchItemStatus.FAILED, errorMessage = "No images extracted")
                            }
                        }

                        BatchOperationType.PDF_TO_DOCX -> {
                            val pages = FormatConverter.extractTextByPages(context, input)
                            val docxFile = File(getExportDir(context), "BatchDocx_${cleanTitle}_$timestamp.docx")
                            FormatConverter.createDocx(cleanTitle, pages, docxFile)

                            val doc = ConvertedDocument(
                                title = "BatchDocx_${cleanTitle}",
                                originalType = "PDF",
                                targetType = "DOCX",
                                filePath = docxFile.absolutePath,
                                fileSizeFormatted = formatFileSize(docxFile.length()),
                                pageCount = pages.size.coerceAtLeast(1)
                            )
                            repository.saveDocument(doc)

                            updatedQueue[i] = item.copy(
                                status = BatchItemStatus.COMPLETED,
                                progressMessage = "Converted to Word DOCX (${formatFileSize(docxFile.length())})",
                                outputFile = docxFile
                            )
                            completedList.add(docxFile)
                        }

                        BatchOperationType.PDF_TO_HTML -> {
                            val pages = FormatConverter.extractTextByPages(context, input)
                            val htmlFile = File(getExportDir(context), "BatchWeb_${cleanTitle}_$timestamp.html")
                            FormatConverter.createHtml(cleanTitle, pages, htmlFile)

                            val doc = ConvertedDocument(
                                title = "BatchWeb_${cleanTitle}",
                                originalType = "PDF",
                                targetType = "HTML",
                                filePath = htmlFile.absolutePath,
                                fileSizeFormatted = formatFileSize(htmlFile.length()),
                                pageCount = pages.size.coerceAtLeast(1)
                            )
                            repository.saveDocument(doc)

                            updatedQueue[i] = item.copy(
                                status = BatchItemStatus.COMPLETED,
                                progressMessage = "Converted to HTML web page (${formatFileSize(htmlFile.length())})",
                                outputFile = htmlFile
                            )
                            completedList.add(htmlFile)
                        }

                        BatchOperationType.PDF_TO_TEXT -> {
                            val pages = PdfEngine.renderPdfPagesToBitmaps(context, input)
                            val extractedText = pages.joinToString("\n\n--- Page Break ---\n\n") { "Page ${it.pageIndex + 1}:\n" + it.textContent }
                            val txtFile = File(getExportDir(context), "BatchExtracted_${cleanTitle}_$timestamp.txt")
                            FileOutputStream(txtFile).use { it.write(extractedText.toByteArray()) }

                            val doc = ConvertedDocument(
                                title = "BatchExtracted_${cleanTitle}",
                                originalType = "PDF",
                                targetType = "TXT",
                                filePath = txtFile.absolutePath,
                                fileSizeFormatted = formatFileSize(txtFile.length()),
                                pageCount = pages.size.coerceAtLeast(1)
                            )
                            repository.saveDocument(doc)

                            updatedQueue[i] = item.copy(
                                status = BatchItemStatus.COMPLETED,
                                progressMessage = "Extracted ${extractedText.length} characters",
                                outputFile = txtFile
                            )
                            completedList.add(txtFile)
                        }

                        BatchOperationType.TEXT_TO_PDF -> {
                            val textContent = input.readText()
                            val pdfFile = File(getExportDir(context), "BatchPDF_${cleanTitle}_$timestamp.pdf")
                            val pageCount = PdfEngine.generatePdfFromText(
                                context = context,
                                title = cleanTitle,
                                text = textContent,
                                options = _formatOptions.value,
                                outputFile = pdfFile
                            )

                            val doc = ConvertedDocument(
                                title = "BatchPDF_${cleanTitle}",
                                originalType = "TXT",
                                targetType = "PDF",
                                filePath = pdfFile.absolutePath,
                                fileSizeFormatted = formatFileSize(pdfFile.length()),
                                pageCount = pageCount
                            )
                            repository.saveDocument(doc)

                            updatedQueue[i] = item.copy(
                                status = BatchItemStatus.COMPLETED,
                                progressMessage = "Converted to $pageCount PDF page(s)",
                                outputFile = pdfFile
                            )
                            completedList.add(pdfFile)
                        }

                        BatchOperationType.IMAGES_TO_PDF -> {
                            val pdfFile = File(getExportDir(context), "BatchPDF_${cleanTitle}_$timestamp.pdf")
                            val pageCount = PdfEngine.generatePdfFromImages(
                                context = context,
                                imageUris = listOf(Uri.fromFile(input)),
                                options = _formatOptions.value,
                                outputFile = pdfFile
                            )

                            val doc = ConvertedDocument(
                                title = "BatchPDF_${cleanTitle}",
                                originalType = "IMAGE",
                                targetType = "PDF",
                                filePath = pdfFile.absolutePath,
                                fileSizeFormatted = formatFileSize(pdfFile.length()),
                                pageCount = pageCount
                            )
                            repository.saveDocument(doc)

                            updatedQueue[i] = item.copy(
                                status = BatchItemStatus.COMPLETED,
                                progressMessage = "Converted image to PDF",
                                outputFile = pdfFile
                            )
                            completedList.add(pdfFile)
                        }
                    }

                    completedCount++
                } catch (e: Exception) {
                    e.printStackTrace()
                    updatedQueue[i] = item.copy(status = BatchItemStatus.FAILED, errorMessage = e.message ?: "Error during processing")
                }

                _batchQueue.value = updatedQueue.toList()
                _batchCompletedFiles.value = completedList.toList()
                _batchProgress.value = Pair(completedCount, totalCount)
            }

            _isProcessing.value = false
            _statusMessage.value = "Batch processing complete! Converted $completedCount of $totalCount items."
        }
    }

    private fun getUriFileName(context: Context, uri: Uri): String? {
        return try {
            val cursor = context.contentResolver.query(uri, null, null, null, null)
            cursor?.use {
                if (it.moveToFirst()) {
                    val nameIdx = it.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (nameIdx >= 0) return it.getString(nameIdx)
                }
            }
            uri.lastPathSegment
        } catch (e: Exception) {
            null
        }
    }

    fun deleteDocument(id: Long) {
        viewModelScope.launch {
            repository.deleteDocument(id)
            _statusMessage.value = "Document deleted from history"
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            repository.clearHistory()
            _statusMessage.value = "History cleared"
        }
    }

    private fun loadInitialSamplePages() {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            val sampleImg1 = SampleData.createSampleImageFile(context, "sample_p1", "PAGE 1: Executive Summary")
            val sampleImg2 = SampleData.createSampleImageFile(context, "sample_p2", "PAGE 2: Project Specifications")
            val sampleImg3 = SampleData.createSampleImageFile(context, "sample_p3", "PAGE 3: Budget & Timeline")

            val initialPages = listOf(
                DocumentPage(UUID.randomUUID().toString(), 0, sampleImg1.absolutePath, "Executive Summary"),
                DocumentPage(UUID.randomUUID().toString(), 1, sampleImg2.absolutePath, "Specifications"),
                DocumentPage(UUID.randomUUID().toString(), 2, sampleImg3.absolutePath, "Budget & Timeline"),
                DocumentPage(UUID.randomUUID().toString(), 3, null, "Blank Appendix Page", isBlankPage = true)
            )
            _reorganizerPages.value = initialPages
        }
    }

    private fun getExportDir(context: Context): File {
        return PdfEngine.getPublicExportDir(context)
    }

    private fun formatFileSize(sizeInBytes: Long): String {
        if (sizeInBytes <= 0) return "0 KB"
        val kb = sizeInBytes / 1024.0
        val mb = kb / 1024.0
        return if (mb >= 1.0) {
            String.format(Locale.US, "%.1f MB", mb)
        } else {
            String.format(Locale.US, "%.0f KB", kb)
        }
    }

    /* -------------------------- OCR & SCANNING -------------------------- */

    fun runOcrScan(file: File) {
        viewModelScope.launch {
            _isProcessing.value = true
            _statusMessage.value = "Scanning text with ML Kit OCR..."
            val context = getApplication<Application>()

            try {
                val result = if (file.extension.equals("pdf", true)) {
                    com.example.util.PdfEngine.performOcrOnPdf(context, file)
                } else {
                    com.example.util.PdfEngine.performOcrOnImageFile(context, file)
                }

                val ocrDoc = ConvertedDocument(
                    title = "OCR_${file.nameWithoutExtension}",
                    originalType = file.extension.uppercase().ifBlank { "FILE" },
                    targetType = "OCR",
                    filePath = file.absolutePath,
                    fileSizeFormatted = formatFileSize(file.length()),
                    pageCount = result.totalPages,
                    taskType = HistoryTaskType.OCR.id,
                    resultSummary = "Extracted ${result.extractedText.length} chars from ${result.totalPages} page(s)",
                    textPayload = result.extractedText
                )
                repository.saveDocument(ocrDoc)

                _ocrScanResult.value = result
                _statusMessage.value = "OCR Scan complete! (${result.totalPages} page(s))"
            } catch (e: Exception) {
                e.printStackTrace()
                _statusMessage.value = "OCR failed: ${e.message}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun clearOcrResult() {
        _ocrScanResult.value = null
    }

    /* -------------------------- PDF ANNOTATION & SIGNATURE -------------------------- */

    fun saveAnnotatedDocument(
        originalFile: File,
        annotationsMap: Map<Int, com.example.data.model.PageAnnotations>
    ) {
        viewModelScope.launch {
            _isProcessing.value = true
            _statusMessage.value = "Saving PDF annotations & signatures..."
            val context = getApplication<Application>()

            try {
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val cleanName = originalFile.nameWithoutExtension.replace(" ", "_")
                val outputFile = File(getExportDir(context), "Annotated_${cleanName}_$timestamp.pdf")

                com.example.util.PdfEngine.saveAnnotatedPdf(
                    context = context,
                    originalPdfFile = originalFile,
                    annotationsMap = annotationsMap,
                    outputFile = outputFile
                )
                val check = withContext(Dispatchers.IO) { OutputVerificationHelper.verifyFile(outputFile, "pdf") }
                if (!check.isValid) {
                    outputFile.delete()
                    throw IllegalStateException(check.errorMessage)
                }

                val doc = ConvertedDocument(
                    title = "Annotated ${originalFile.name}",
                    originalType = "PDF",
                    targetType = "PDF",
                    filePath = outputFile.absolutePath,
                    fileSizeFormatted = formatFileSize(outputFile.length()),
                    pageCount = annotationsMap.size.coerceAtLeast(1),
                    taskType = HistoryTaskType.EDIT.id,
                    resultSummary = "Annotated & signed PDF (${check.detail})"
                )
                repository.saveDocument(doc)

                // Auto-sync
                triggerAutoSync(outputFile)

                _statusMessage.value = "Annotated PDF saved successfully!"
                _lastExportedDocument.value = doc
            } catch (e: Exception) {
                e.printStackTrace()
                _statusMessage.value = "Failed to save annotations: ${e.message}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    /* -------------------------- CLOUD & WEBDAV SYNC -------------------------- */

    private fun loadSyncConfigs() {
        val context = getApplication<Application>()
        _webDavConfig.value = com.example.util.SyncManager.getWebDavConfig(context)
        _localSyncConfig.value = com.example.util.SyncManager.getLocalSyncConfig(context)
    }

    fun updateWebDavConfig(config: com.example.data.model.WebDavConfig) {
        val context = getApplication<Application>()
        com.example.util.SyncManager.saveWebDavConfig(context, config)
        _webDavConfig.value = config
        _statusMessage.value = "WebDAV settings saved"
    }

    fun updateLocalSyncConfig(config: com.example.data.model.LocalFolderSyncConfig) {
        val context = getApplication<Application>()
        com.example.util.SyncManager.saveLocalSyncConfig(context, config)
        _localSyncConfig.value = config
        _statusMessage.value = "Local auto-export settings saved"
    }

    fun testWebDavConnection(config: com.example.data.model.WebDavConfig) {
        viewModelScope.launch {
            _statusMessage.value = "Testing WebDAV connection..."
            val result = com.example.util.SyncManager.testWebDavConnection(config)
            _statusMessage.value = result.second
        }
    }

    fun syncDocumentNow(file: File) {
        viewModelScope.launch {
            val context = getApplication<Application>()
            _statusMessage.value = "Syncing ${file.name}..."
            val result = com.example.util.SyncManager.syncDocument(context, file)
            _syncStatusLog.value = result.second
            _statusMessage.value = if (result.first) "Sync completed!" else "Sync finished with warnings"
        }
    }

    private fun triggerAutoSync(file: File) {
        viewModelScope.launch(Dispatchers.IO) {
            val context = getApplication<Application>()
            val result = com.example.util.SyncManager.syncDocument(context, file)
            _syncStatusLog.value = result.second
        }
    }

    fun clearSyncStatusLog() {
        _syncStatusLog.value = null
    }

    /* -------------------------- FAVORITES -------------------------- */

    fun toggleFavoriteTool(toolId: String) {
        val current = _favoriteToolIds.value.toMutableSet()
        if (current.contains(toolId)) {
            current.remove(toolId)
        } else {
            current.add(toolId)
        }
        _favoriteToolIds.value = current
        val prefs = getApplication<Application>().getSharedPreferences("utility_suite_prefs", Context.MODE_PRIVATE)
        prefs.edit().putStringSet("favorite_tool_ids", current).apply()
    }

    fun toggleDocumentFavorite(doc: ConvertedDocument) {
        viewModelScope.launch {
            repository.setFavorite(doc.id, !doc.isFavorite)
        }
    }

    /* -------------------------- DOCUMENT SCANNER (ML KIT) -------------------------- */

    fun saveScannedDocumentFromUris(pdfUri: Uri?, imageUris: List<Uri>) {
        viewModelScope.launch {
            _isProcessing.value = true
            _scannerError.value = null
            try {
                val context = getApplication<Application>()
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val exportDir = getExportDir(context)
                val outPdf = File(exportDir, "Scanned_Doc_$timestamp.pdf")

                val pageThumbPaths = mutableListOf<String>()
                withContext(Dispatchers.IO) {
                    val thumbDir = File(context.cacheDir, "scan_thumbs_$timestamp")
                    thumbDir.mkdirs()
                    imageUris.forEachIndexed { idx, imgUri ->
                        val thumbFile = File(thumbDir, "scan_page_${idx + 1}.jpg")
                        FileActionsHelper.copyUriToFile(context, imgUri, thumbFile)
                        pageThumbPaths.add(thumbFile.absolutePath)
                    }
                }

                val pageCount: Int
                if (pdfUri != null) {
                    withContext(Dispatchers.IO) {
                        FileActionsHelper.copyUriToFile(context, pdfUri, outPdf)
                    }
                    pageCount = imageUris.size.coerceAtLeast(1)
                } else if (imageUris.isNotEmpty()) {
                    pageCount = PdfEngine.generatePdfFromImages(
                        context = context,
                        imageUris = imageUris,
                        options = PageFormatOptions(),
                        outputFile = outPdf
                    )
                } else {
                    throw IllegalStateException("No scanned pages were returned.")
                }

                val check = withContext(Dispatchers.IO) { OutputVerificationHelper.verifyFile(outPdf, "pdf") }
                if (!check.isValid) {
                    outPdf.delete()
                    throw IllegalStateException(check.errorMessage)
                }

                val doc = ConvertedDocument(
                    title = "Scanned_Doc_$timestamp",
                    originalType = "SCAN",
                    targetType = "PDF",
                    filePath = outPdf.absolutePath,
                    fileSizeFormatted = formatFileSize(outPdf.length()),
                    pageCount = pageCount,
                    thumbnailPath = pageThumbPaths.firstOrNull(),
                    taskType = HistoryTaskType.SCAN.id,
                    resultSummary = "Scanned $pageCount page(s) to PDF (${formatFileSize(outPdf.length())})"
                )
                val id = repository.saveDocument(doc)
                _lastExportedDocument.value = doc.copy(id = id)
                _scannedDocFile.value = outPdf
                _scannedPagePaths.value = pageThumbPaths
                _statusMessage.value = "Scanned $pageCount page(s) saved to PDF!"
            } catch (e: Exception) {
                e.printStackTrace()
                _scannerError.value = e.message ?: "Failed to save scanned document."
                _statusMessage.value = _scannerError.value
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun setScannerError(message: String?) {
        _scannerError.value = message
    }

    fun clearScannedDoc() {
        _scannedDocFile.value = null
        _scannedPagePaths.value = emptyList()
        _scannerError.value = null
    }

    /* -------------------------- IMAGE TO TEXT (ML KIT OCR) -------------------------- */

    fun setOcrImageUris(uris: List<Uri>) {
        _ocrImageUris.value = uris
        _imageOcrError.value = null
        _imageOcrSavedFile.value = null
    }

    fun addOcrImageUris(uris: List<Uri>) {
        _ocrImageUris.value = (_ocrImageUris.value + uris).distinct()
        _imageOcrError.value = null
    }

    fun removeOcrImageUri(uri: Uri) {
        _ocrImageUris.value = _ocrImageUris.value.filter { it != uri }
    }

    fun updateImageOcrText(text: String) {
        _imageOcrText.value = text
    }

    fun runImageToTextOcr() {
        val uris = _ocrImageUris.value
        if (uris.isEmpty()) {
            _imageOcrError.value = "Please select or capture at least one image first."
            return
        }
        viewModelScope.launch {
            _isProcessing.value = true
            _imageOcrError.value = null
            _imageOcrSavedFile.value = null
            _imageOcrProgress.value = 0 to uris.size

            try {
                val context = getApplication<Application>()
                val extracted = withContext(Dispatchers.IO) {
                    val recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS)
                    val sb = StringBuilder()
                    try {
                        uris.forEachIndexed { idx, uri ->
                            _imageOcrProgress.value = (idx + 1) to uris.size
                            val inputStream = context.contentResolver.openInputStream(uri)
                                ?: throw IllegalStateException("Cannot read image ${idx + 1}.")
                            val bitmap = inputStream.use { BitmapFactory.decodeStream(it) }
                                ?: throw IllegalStateException("Failed to decode image ${idx + 1}.")
                            try {
                                val image = InputImage.fromBitmap(bitmap, 0)
                                val result = Tasks.await(recognizer.process(image))
                                if (uris.size > 1) {
                                    sb.append("--- Image ${idx + 1} ---\n")
                                }
                                if (result.text.isNotBlank()) {
                                    sb.append(result.text.trim()).append("\n\n")
                                } else {
                                    sb.append("[No text recognized in image ${idx + 1}]\n\n")
                                }
                            } finally {
                                bitmap.recycle()
                            }
                        }
                    } finally {
                        recognizer.close()
                    }
                    sb.toString().trim()
                }
                _imageOcrText.value = extracted
                val ocrDoc = ConvertedDocument(
                    title = "Image_OCR_${uris.size}_img",
                    originalType = "IMAGE",
                    targetType = "OCR",
                    filePath = "",
                    fileSizeFormatted = "${extracted.length} chars",
                    pageCount = uris.size,
                    taskType = HistoryTaskType.OCR.id,
                    resultSummary = "Extracted ${extracted.length} chars from ${uris.size} image(s)",
                    textPayload = extracted
                )
                repository.saveDocument(ocrDoc)
                _statusMessage.value = "Text extracted from ${uris.size} image(s)."
            } catch (e: Exception) {
                e.printStackTrace()
                _imageOcrError.value = e.message ?: "ML Kit OCR failed on the selected image."
                _statusMessage.value = _imageOcrError.value
            } finally {
                _isProcessing.value = false
                _imageOcrProgress.value = null
            }
        }
    }

    fun exportImageOcrAsTxt(text: String) {
        if (text.isBlank()) {
            _imageOcrError.value = "No text to save."
            return
        }
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                val context = getApplication<Application>()
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val outFile = File(getExportDir(context), "ImageOCR_$timestamp.txt")
                val check = withContext(Dispatchers.IO) {
                    outFile.writeText(text)
                    PdfEngine.scanMediaFile(context, outFile)
                    OutputVerificationHelper.verifyFile(outFile, "txt")
                }
                if (!check.isValid) {
                    outFile.delete()
                    throw IllegalStateException(check.errorMessage)
                }
                val doc = ConvertedDocument(
                    title = "ImageOCR_$timestamp",
                    originalType = "IMAGE",
                    targetType = "TXT",
                    filePath = outFile.absolutePath,
                    fileSizeFormatted = formatFileSize(outFile.length()),
                    pageCount = _ocrImageUris.value.size.coerceAtLeast(1),
                    taskType = HistoryTaskType.OCR.id,
                    resultSummary = "Saved OCR text (${check.detail})"
                )
                val id = repository.saveDocument(doc)
                _lastExportedDocument.value = doc.copy(id = id)
                _imageOcrSavedFile.value = outFile
                _statusMessage.value = "Saved as ${outFile.name}"
            } catch (e: Exception) {
                _imageOcrSavedFile.value = null
                _imageOcrError.value = e.message ?: "Failed to save TXT file."
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun exportImageOcrAsPdf(text: String) {
        if (text.isBlank()) {
            _imageOcrError.value = "No text to export."
            return
        }
        viewModelScope.launch {
            _isProcessing.value = true
            try {
                val context = getApplication<Application>()
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val outFile = File(getExportDir(context), "ImageOCR_$timestamp.pdf")
                val pages = PdfEngine.generatePdfFromText(
                    context = context,
                    title = "OCR Extracted Text",
                    text = text,
                    options = _formatOptions.value,
                    outputFile = outFile
                )
                PdfEngine.scanMediaFile(context, outFile)
                val check = withContext(Dispatchers.IO) { OutputVerificationHelper.verifyFile(outFile, "pdf") }
                if (!check.isValid) {
                    outFile.delete()
                    throw IllegalStateException(check.errorMessage)
                }
                val doc = ConvertedDocument(
                    title = "ImageOCR_$timestamp",
                    originalType = "IMAGE",
                    targetType = "PDF",
                    filePath = outFile.absolutePath,
                    fileSizeFormatted = formatFileSize(outFile.length()),
                    pageCount = pages,
                    taskType = HistoryTaskType.OCR.id,
                    resultSummary = "Exported OCR text as PDF (${check.detail})"
                )
                val id = repository.saveDocument(doc)
                _lastExportedDocument.value = doc.copy(id = id)
                _imageOcrSavedFile.value = outFile
                _statusMessage.value = "Exported OCR text as PDF!"
            } catch (e: Exception) {
                _imageOcrSavedFile.value = null
                _imageOcrError.value = e.message ?: "Failed to create PDF."
            } finally {
                _isProcessing.value = false
            }
        }
    }

    /* -------------------------- PDF TO TXT -------------------------- */

    fun setPdfToTxtSourceFromUri(uri: Uri) {
        viewModelScope.launch {
            _isProcessing.value = true
            _pdfToTxtError.value = null
            _pdfToTxtOutputFile.value = null
            _pdfToTxtExtractedText.value = ""
            try {
                val context = getApplication<Application>()
                val tempFile = withContext(Dispatchers.IO) {
                    val fileName = getUriFileName(context, uri) ?: "selected_${System.currentTimeMillis()}.pdf"
                    val safeName = fileName.replace("[^a-zA-Z0-9._-]".toRegex(), "_")
                    val cacheFile = File(context.cacheDir, "pdf2txt_$safeName")
                    FileActionsHelper.copyUriToFile(context, uri, cacheFile)
                }
                _pdfToTxtSourceFile.value = tempFile
                _statusMessage.value = "Loaded ${tempFile.name}"
            } catch (e: Exception) {
                _pdfToTxtError.value = "Could not open PDF: ${e.message}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun setPdfToTxtSourceFile(file: File) {
        if (!file.exists()) {
            _pdfToTxtError.value = "Selected PDF file no longer exists."
            return
        }
        _pdfToTxtSourceFile.value = file
        _pdfToTxtError.value = null
        _pdfToTxtOutputFile.value = null
        _pdfToTxtExtractedText.value = ""
    }

    fun updatePdfToTxtText(text: String) {
        _pdfToTxtExtractedText.value = text
    }

    fun extractPdfToTxt(includePageHeaders: Boolean = true) {
        val pdfFile = _pdfToTxtSourceFile.value
        if (pdfFile == null || !pdfFile.exists()) {
            _pdfToTxtError.value = "Please select a PDF document first."
            return
        }
        viewModelScope.launch {
            _isProcessing.value = true
            _pdfToTxtError.value = null
            _pdfToTxtOutputFile.value = null
            _pdfToTxtProgress.value = 0 to 1
            try {
                val context = getApplication<Application>()
                val pages = FormatConverter.extractTextByPages(
                    context = context,
                    pdfFile = pdfFile
                ) { current, total ->
                    _pdfToTxtProgress.value = current to total
                }

                if (pages.isEmpty()) {
                    throw IllegalStateException("No readable pages found in this PDF.")
                }

                val extracted = if (includePageHeaders) {
                    pages.joinToString("\n\n") { page ->
                        val body = page.text.ifBlank { "[No text detected on page ${page.pageIndex + 1}]" }
                        "=== Page ${page.pageIndex + 1} ===\n$body"
                    }
                } else {
                    pages.mapNotNull { it.text.takeIf { t -> t.isNotBlank() } }.joinToString("\n\n")
                }.ifBlank { "[No recognizable text found in this PDF]" }

                _pdfToTxtExtractedText.value = extracted

                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val cleanTitle = pdfFile.nameWithoutExtension.replace(" ", "_").removePrefix("pdf2txt_")
                val outFile = File(getExportDir(context), "${cleanTitle}_$timestamp.txt")
                withContext(Dispatchers.IO) {
                    outFile.writeText(extracted)
                    PdfEngine.scanMediaFile(context, outFile)
                }

                val doc = ConvertedDocument(
                    title = "${cleanTitle}_TXT",
                    originalType = "PDF",
                    targetType = "TXT",
                    filePath = outFile.absolutePath,
                    fileSizeFormatted = formatFileSize(outFile.length()),
                    pageCount = pages.size
                )
                val id = repository.saveDocument(doc)
                _lastExportedDocument.value = doc.copy(id = id)
                _pdfToTxtOutputFile.value = outFile
                _statusMessage.value = "Converted ${pages.size} page(s) to TXT!"
            } catch (e: Exception) {
                e.printStackTrace()
                _pdfToTxtError.value = e.message ?: "Failed to convert PDF to TXT."
                _statusMessage.value = _pdfToTxtError.value
            } finally {
                _isProcessing.value = false
                _pdfToTxtProgress.value = null
            }
        }
    }

    fun saveEditedPdfToTxtFile(editedText: String) {
        viewModelScope.launch {
            try {
                val context = getApplication<Application>()
                val existing = _pdfToTxtOutputFile.value
                val outFile = if (existing != null && existing.exists()) {
                    existing
                } else {
                    val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                    File(getExportDir(context), "ExtractedText_$timestamp.txt")
                }
                withContext(Dispatchers.IO) {
                    outFile.writeText(editedText)
                    PdfEngine.scanMediaFile(context, outFile)
                }
                _pdfToTxtOutputFile.value = outFile
                _statusMessage.value = "Updated ${outFile.name}"
            } catch (e: Exception) {
                _pdfToTxtError.value = "Could not save changes: ${e.message}"
            }
        }
    }

    /* -------------------------- QR TOOLS -------------------------- */

    fun setQrInputText(text: String) {
        _qrInputText.value = text
    }

    fun clearQrSavedFile() {
        _qrSavedFile.value = null
    }

    fun logQrScanResult(rawValue: String, formatLabel: String) {
        if (rawValue.isBlank()) return
        viewModelScope.launch {
            val doc = ConvertedDocument(
                title = "Scanned $formatLabel",
                originalType = formatLabel,
                targetType = "TEXT",
                filePath = "",
                fileSizeFormatted = "${rawValue.length} chars",
                pageCount = 1,
                taskType = HistoryTaskType.QR_SCAN.id,
                resultSummary = rawValue.take(120),
                textPayload = rawValue
            )
            repository.saveDocument(doc)
        }
    }

    fun saveQrCodePng(bitmap: Bitmap, label: String) {
        viewModelScope.launch {
            _isProcessing.value = true
            _qrSavedFile.value = null
            try {
                val context = getApplication<Application>()
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val outFile = File(getExportDir(context), "QRCode_$timestamp.png")
                QrCodeUtils.saveQrBitmapAsPng(context, bitmap, outFile)
                val check = withContext(Dispatchers.IO) { OutputVerificationHelper.verifyFile(outFile, "png") }
                if (!check.isValid) {
                    outFile.delete()
                    throw IllegalStateException(check.errorMessage)
                }
                val doc = ConvertedDocument(
                    title = if (label.isNotBlank()) "QR_${label.take(24)}" else "QRCode_$timestamp",
                    originalType = "QR",
                    targetType = "PNG",
                    filePath = outFile.absolutePath,
                    fileSizeFormatted = formatFileSize(outFile.length()),
                    pageCount = 1,
                    thumbnailPath = outFile.absolutePath,
                    taskType = HistoryTaskType.QR_CREATE.id,
                    resultSummary = "Created QR PNG (${check.detail})"
                )
                val id = repository.saveDocument(doc)
                _lastExportedDocument.value = doc.copy(id = id)
                _qrSavedFile.value = outFile
                _statusMessage.value = "Saved QR code as ${outFile.name}"
            } catch (e: Exception) {
                _qrSavedFile.value = null
                _statusMessage.value = "Failed to save QR image: ${e.message}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun saveQrCodePdf(bitmap: Bitmap, caption: String) {
        viewModelScope.launch {
            _isProcessing.value = true
            _qrSavedFile.value = null
            try {
                val context = getApplication<Application>()
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val outFile = File(getExportDir(context), "QRCode_$timestamp.pdf")
                QrCodeUtils.saveQrBitmapAsPdf(context, bitmap, caption, outFile)
                val check = withContext(Dispatchers.IO) { OutputVerificationHelper.verifyFile(outFile, "pdf") }
                if (!check.isValid) {
                    outFile.delete()
                    throw IllegalStateException(check.errorMessage)
                }
                val doc = ConvertedDocument(
                    title = if (caption.isNotBlank()) "QR_PDF_${caption.take(20)}" else "QRCode_$timestamp",
                    originalType = "QR",
                    targetType = "PDF",
                    filePath = outFile.absolutePath,
                    fileSizeFormatted = formatFileSize(outFile.length()),
                    pageCount = 1,
                    taskType = HistoryTaskType.QR_CREATE.id,
                    resultSummary = "Created QR PDF (${check.detail})"
                )
                val id = repository.saveDocument(doc)
                _lastExportedDocument.value = doc.copy(id = id)
                _qrSavedFile.value = outFile
                _statusMessage.value = "Saved QR code as PDF!"
            } catch (e: Exception) {
                _qrSavedFile.value = null
                _statusMessage.value = "Failed to export QR PDF: ${e.message}"
            } finally {
                _isProcessing.value = false
            }
        }
    }

    fun saveScannedQrAsTextFile(content: String, onSaved: (File) -> Unit) {
        viewModelScope.launch {
            try {
                val context = getApplication<Application>()
                val timestamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
                val outFile = File(getExportDir(context), "QRScan_$timestamp.txt")
                val check = withContext(Dispatchers.IO) {
                    outFile.writeText(content)
                    PdfEngine.scanMediaFile(context, outFile)
                    OutputVerificationHelper.verifyFile(outFile, "txt")
                }
                if (!check.isValid) {
                    outFile.delete()
                    throw IllegalStateException(check.errorMessage)
                }
                val doc = ConvertedDocument(
                    title = "QRScan_$timestamp",
                    originalType = "QR",
                    targetType = "TXT",
                    filePath = outFile.absolutePath,
                    fileSizeFormatted = formatFileSize(outFile.length()),
                    pageCount = 1,
                    taskType = HistoryTaskType.QR_SCAN.id,
                    resultSummary = "Saved QR content (${check.detail})",
                    textPayload = content
                )
                repository.saveDocument(doc)
                _statusMessage.value = "Saved scan result as ${outFile.name}"
                onSaved(outFile)
            } catch (e: Exception) {
                _statusMessage.value = "Failed to save scan result: ${e.message}"
            }
        }
    }

    /* -------------------------- URL SHORTENER (is.gd + v.gd fallback) -------------------------- */

    fun shortenUrl(rawUrl: String) {
        viewModelScope.launch {
            _urlShortenLoading.value = true
            _urlShortenError.value = null
            try {
                val context = getApplication<Application>()
                when (val res = UrlShortenerService.shortenUrl(context, rawUrl)) {
                    is UrlShortenResult.Success -> {
                        val entity = ShortenedUrlEntity(
                            originalUrl = res.originalUrl,
                            shortUrl = res.shortUrl
                        )
                        val id = repository.saveShortenedUrl(entity)
                        repository.saveDocument(
                            ConvertedDocument(
                                title = res.shortUrl,
                                originalType = "URL",
                                targetType = res.provider,
                                filePath = "",
                                fileSizeFormatted = "Link",
                                pageCount = 1,
                                taskType = HistoryTaskType.SHORT_LINK.id,
                                resultSummary = "${res.shortUrl} ← ${res.originalUrl}",
                                textPayload = res.shortUrl
                            )
                        )
                        _latestShortenedUrl.value = entity.copy(id = id)
                        _statusMessage.value = "Short URL created!"
                    }
                    is UrlShortenResult.Error -> {
                        _urlShortenError.value = res.message
                    }
                }
            } finally {
                _urlShortenLoading.value = false
            }
        }
    }

    fun deleteShortenedUrl(id: Long) {
        viewModelScope.launch {
            repository.deleteShortenedUrl(id)
        }
    }

    fun clearShortenedUrls() {
        viewModelScope.launch {
            repository.clearShortenedUrls()
            _latestShortenedUrl.value = null
            _statusMessage.value = "URL history cleared"
        }
    }

    fun clearUrlShortenError() {
        _urlShortenError.value = null
    }
}

