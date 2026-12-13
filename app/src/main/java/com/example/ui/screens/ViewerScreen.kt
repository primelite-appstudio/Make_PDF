package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.AutoFixHigh
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.Draw
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.Highlight
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Reorder
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextFields
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.DocumentPage
import com.example.data.model.DrawingPath
import com.example.data.model.PageAnnotations
import com.example.data.model.RedactionRect
import com.example.data.model.TextStamp
import com.example.ui.components.OcrResultBottomSheet
import com.example.ui.components.SignaturePadDialog
import com.example.ui.theme.extendedColors
import com.example.util.DocumentParsers
import com.example.util.FileActionsHelper
import com.example.util.PdfEngine
import com.example.viewmodel.PdfViewModel
import java.io.File
import kotlin.math.hypot

enum class AnnotationMode {
    NONE,
    FREEHAND_PEN,
    HIGHLIGHTER,
    TEXT_BOX,
    REDACT,
    ERASER,
    SIGNATURE
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ViewerScreen(
    filePath: String,
    viewModel: PdfViewModel? = null,
    onBack: () -> Unit,
    onNavigateToConverter: () -> Unit = {},
    onNavigateToReorganizer: () -> Unit = {},
    onNavigateToEditor: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var pages by remember { mutableStateOf<List<DocumentPage>>(emptyList()) }
    var textFileContent by remember { mutableStateOf<String?>(null) }
    var isLoading by remember { mutableStateOf(true) }

    var annotationMode by remember { mutableStateOf(AnnotationMode.NONE) }
    var showSignaturePad by remember { mutableStateOf(false) }
    var showTextBoxDialog by remember { mutableStateOf(false) }
    var textBoxTargetPageIndex by remember { mutableStateOf(0) }

    // Text Box creation state
    var textBoxText by remember { mutableStateOf("") }
    var textBoxFontSize by remember { mutableStateOf(18f) }
    var textBoxMaskBackground by remember { mutableStateOf(true) }
    var textBoxIsBold by remember { mutableStateOf(false) }

    // Color palettes
    var selectedPenColor by remember { mutableStateOf(Color(0xFFE53935)) } // Default Red
    var selectedHighlighterColor by remember { mutableStateOf(Color(0xFFFFEB3B)) } // Default Yellow

    val penColors = listOf(
        Color(0xFFE53935) to "Red",
        Color(0xFF1E88E5) to "Blue",
        Color(0xFF1D1B20) to "Black",
        Color(0xFF43A047) to "Green",
        Color(0xFF8E24AA) to "Purple",
        Color(0xFFFB8C00) to "Orange"
    )

    val highlighterColors = listOf(
        Color(0xFFFFEB3B) to "Yellow",
        Color(0xFF76FF03) to "Neon Green",
        Color(0xFF00E5FF) to "Cyan",
        Color(0xFFFF4081) to "Pink",
        Color(0xFFFF9100) to "Orange"
    )

    val pageAnnotations = remember { mutableStateMapOf<Int, PageAnnotations>() }
    val file = remember(filePath) { File(filePath) }
    val ocrResult = viewModel?.ocrScanResult?.collectAsStateWithLifecycle()?.value

    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument(FileActionsHelper.getMimeType(file))
    ) { destUri ->
        if (destUri != null && file.exists()) {
            FileActionsHelper.saveFileToDestinationUri(context, file, destUri)
                .onSuccess { Toast.makeText(context, "Saved ${file.name}", Toast.LENGTH_SHORT).show() }
                .onFailure { Toast.makeText(context, it.message ?: "Failed to save", Toast.LENGTH_SHORT).show() }
        }
    }

    LaunchedEffect(filePath) {
        if (file.exists()) {
            val ext = file.extension.lowercase()
            if (ext in listOf("png", "jpg", "jpeg", "webp")) {
                // If opening image(s)
                val parentDir = file.parentFile
                val basePrefix = file.nameWithoutExtension.substringBefore("_Page_")
                val siblingImages = parentDir?.listFiles()?.filter { f ->
                    f.isFile && f.extension.lowercase() in listOf("png", "jpg", "jpeg", "webp") &&
                            (f.name == file.name || (basePrefix.length > 3 && f.name.startsWith(basePrefix)))
                }?.sortedBy { it.name } ?: emptyList()

                val imageFiles = if (siblingImages.isNotEmpty()) siblingImages else listOf(file)
                pages = imageFiles.mapIndexed { idx, imgFile ->
                    DocumentPage(
                        id = "img_$idx",
                        pageIndex = idx,
                        bitmapPath = imgFile.absolutePath,
                        textContent = "Page ${idx + 1}"
                    )
                }
            } else if (ext in listOf("txt", "md", "html", "json", "csv")) {
                // Text preview
                try {
                    textFileContent = file.readText()
                } catch (e: Exception) {
                    textFileContent = "Error reading file: ${e.message}"
                }
            } else if (ext in listOf("docx", "odt", "rtf", "xlsx", "ods", "pptx", "odp")) {
                // Office & OpenDocument preview
                try {
                    val docTitle = file.nameWithoutExtension.ifBlank { "Document" }
                    val parsed = when (ext) {
                        "docx" -> DocumentParsers.parseDocx(file, docTitle)
                        "odt" -> DocumentParsers.parseOdt(file, docTitle)
                        "rtf" -> DocumentParsers.parseRtf(file, docTitle)
                        "xlsx" -> DocumentParsers.parseXlsx(file, docTitle)
                        "ods" -> DocumentParsers.parseOds(file, docTitle)
                        "pptx" -> DocumentParsers.parsePptx(file, docTitle)
                        "odp" -> DocumentParsers.parseOdp(file, docTitle)
                        else -> null
                    }
                    textFileContent = parsed?.asPlainText()?.ifBlank { "[Empty document]" }
                        ?: "Unable to read $ext document."
                } catch (e: Exception) {
                    textFileContent = "Error reading $ext file: ${e.message}"
                }
            } else {
                // PDF rendering
                try {
                    val rendered = PdfEngine.renderPdfPagesToBitmaps(context, file, scaleFactor = 2.0f)
                    pages = rendered
                } catch (e: Exception) {
                    e.printStackTrace()
                }
            }
        }
        isLoading = false
    }

    val isPdf = file.extension.equals("pdf", ignoreCase = true)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = file.name,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = when {
                                textFileContent != null -> "Text Document • ${textFileContent!!.length} Chars"
                                pages.isNotEmpty() -> "${pages.size} Page(s) • ${if (annotationMode != AnnotationMode.NONE) "Editing / Annotating" else "Document Viewer"}"
                                else -> "Document Preview"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("viewer_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (viewModel != null && file.exists()) {
                        // 1. Convert via Conversion Hub
                        IconButton(
                            onClick = {
                                viewModel.inspectFileForHubFromFile(file)
                                onNavigateToConverter()
                            },
                            modifier = Modifier.testTag("viewer_convert_formats_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.SwapHoriz,
                                contentDescription = "Convert File Format",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                    if (isPdf && viewModel != null) {
                        // 2. Edit as Document (OCR to Text Editor)
                        IconButton(
                            onClick = {
                                viewModel.loadPdfIntoDocumentEditor(file) {
                                    onNavigateToEditor()
                                }
                            },
                            modifier = Modifier.testTag("viewer_edit_document_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Edit,
                                contentDescription = "Edit PDF as Document",
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }

                        // 3. Reorganize & Manipulate Pages (Rotate/Delete/Split)
                        IconButton(
                            onClick = {
                                viewModel.loadPdfForReorganizationFromFile(file)
                                onNavigateToReorganizer()
                            },
                            modifier = Modifier.testTag("viewer_organize_pages_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.Reorder,
                                contentDescription = "Reorganize & Manipulate Pages",
                                tint = MaterialTheme.colorScheme.secondary
                            )
                        }

                        // 4. OCR Scanning
                        IconButton(
                            onClick = { viewModel.runOcrScan(file) },
                            modifier = Modifier.testTag("viewer_ocr_scan_button")
                        ) {
                            Icon(
                                imageVector = Icons.Default.DocumentScanner,
                                contentDescription = "OCR Scan Text",
                                tint = MaterialTheme.colorScheme.tertiary
                            )
                        }
                    }

                    // Share & Save Actions
                    IconButton(
                        onClick = { shareFile(context, file) },
                        modifier = Modifier.testTag("viewer_share_button")
                    ) {
                        Icon(Icons.Default.Share, contentDescription = "Share Document")
                    }
                    IconButton(
                        onClick = { saveAsLauncher.launch(file.name) },
                        modifier = Modifier.testTag("viewer_save_button")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = "Save Document Copy")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            if (pages.isNotEmpty()) {
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shadowElevation = 12.dp,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.fillMaxWidth()) {
                        // Animated Color Picker Row when Pen or Highlighter is active
                        AnimatedVisibility(
                            visible = annotationMode == AnnotationMode.FREEHAND_PEN || annotationMode == AnnotationMode.HIGHLIGHTER,
                            enter = expandVertically(),
                            exit = shrinkVertically()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                                    .padding(horizontal = 16.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = if (annotationMode == AnnotationMode.FREEHAND_PEN) "Pen Ink:" else "Highlighter:",
                                    style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                val colorsToDisplay = if (annotationMode == AnnotationMode.FREEHAND_PEN) penColors else highlighterColors
                                val activeColor = if (annotationMode == AnnotationMode.FREEHAND_PEN) selectedPenColor else selectedHighlighterColor

                                colorsToDisplay.forEach { (color, label) ->
                                    val isSelected = activeColor == color
                                    Box(
                                        modifier = Modifier
                                            .size(28.dp)
                                            .clip(CircleShape)
                                            .background(color)
                                            .border(
                                                width = if (isSelected) 3.dp else 1.dp,
                                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline,
                                                shape = CircleShape
                                            )
                                            .clickable {
                                                if (annotationMode == AnnotationMode.FREEHAND_PEN) {
                                                    selectedPenColor = color
                                                } else {
                                                    selectedHighlighterColor = color
                                                }
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        if (isSelected) {
                                            Icon(
                                                imageVector = Icons.Default.Check,
                                                contentDescription = label,
                                                tint = MaterialTheme.colorScheme.onPrimary,
                                                modifier = Modifier.size(14.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                // Pen Tool
                                IconButton(
                                    onClick = {
                                        annotationMode = if (annotationMode == AnnotationMode.FREEHAND_PEN) AnnotationMode.NONE else AnnotationMode.FREEHAND_PEN
                                    },
                                    modifier = Modifier
                                        .background(
                                            if (annotationMode == AnnotationMode.FREEHAND_PEN) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
                                            CircleShape
                                        )
                                        .testTag("annotation_mode_pen")
                                ) {
                                    Icon(Icons.Default.Edit, contentDescription = "Pen Tool", tint = selectedPenColor)
                                }

                                // Highlighter Tool
                                IconButton(
                                    onClick = {
                                        annotationMode = if (annotationMode == AnnotationMode.HIGHLIGHTER) AnnotationMode.NONE else AnnotationMode.HIGHLIGHTER
                                    },
                                    modifier = Modifier
                                        .background(
                                            if (annotationMode == AnnotationMode.HIGHLIGHTER) MaterialTheme.extendedColors.warningContainer else Color.Transparent,
                                            CircleShape
                                        )
                                        .testTag("annotation_mode_highlighter")
                                ) {
                                    Icon(Icons.Default.Highlight, contentDescription = "Highlighter Tool", tint = selectedHighlighterColor)
                                }

                                // Text Box Overlay / Masking Tool
                                IconButton(
                                    onClick = {
                                        annotationMode = AnnotationMode.TEXT_BOX
                                        showTextBoxDialog = true
                                    },
                                    modifier = Modifier
                                        .background(
                                            if (annotationMode == AnnotationMode.TEXT_BOX) MaterialTheme.colorScheme.secondaryContainer else Color.Transparent,
                                            CircleShape
                                        )
                                        .testTag("annotation_mode_text_box")
                                ) {
                                    Icon(Icons.Default.TextFields, contentDescription = "Insert Text Box / Mask", tint = MaterialTheme.colorScheme.primary)
                                }

                                // Redaction Tool (Blackout / Whiteout)
                                IconButton(
                                    onClick = {
                                        annotationMode = if (annotationMode == AnnotationMode.REDACT) AnnotationMode.NONE else AnnotationMode.REDACT
                                    },
                                    modifier = Modifier
                                        .background(
                                            if (annotationMode == AnnotationMode.REDACT) MaterialTheme.colorScheme.errorContainer else Color.Transparent,
                                            CircleShape
                                        )
                                        .testTag("annotation_mode_redact")
                                ) {
                                    Icon(Icons.Default.VisibilityOff, contentDescription = "Redact Box Tool", tint = MaterialTheme.colorScheme.error)
                                }

                                // Signature Tool
                                IconButton(
                                    onClick = { showSignaturePad = true },
                                    modifier = Modifier.testTag("annotation_mode_signature")
                                ) {
                                    Icon(Icons.Default.Draw, contentDescription = "Electronic Signature", tint = MaterialTheme.colorScheme.primary)
                                }

                                // Eraser Tool
                                IconButton(
                                    onClick = {
                                        annotationMode = if (annotationMode == AnnotationMode.ERASER) AnnotationMode.NONE else AnnotationMode.ERASER
                                    },
                                    modifier = Modifier
                                        .background(
                                            if (annotationMode == AnnotationMode.ERASER) MaterialTheme.colorScheme.errorContainer else Color.Transparent,
                                            CircleShape
                                        )
                                        .testTag("annotation_mode_eraser")
                                ) {
                                    Icon(Icons.Default.AutoFixHigh, contentDescription = "Eraser Tool", tint = MaterialTheme.colorScheme.error)
                                }
                            }

                            if (pageAnnotations.isNotEmpty() && viewModel != null) {
                                Button(
                                    onClick = {
                                        viewModel.saveAnnotatedDocument(file, pageAnnotations.toMap())
                                    },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.colorScheme.primary,
                                        contentColor = MaterialTheme.colorScheme.onPrimary
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.testTag("save_annotated_pdf_button")
                                ) {
                                    Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Save Changes")
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        if (isLoading) {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Rendering Document...")
                }
            }
        } else if (textFileContent != null) {
            // TEXT / OFFICE PREVIEW
            Column(
                modifier = modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(MaterialTheme.colorScheme.background)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${textFileContent!!.trim().split("\\s+".toRegex()).filter { it.isNotBlank() }.size} Words • ${textFileContent!!.length} Characters",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Button(
                                onClick = {
                                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                    clipboard.setPrimaryClip(ClipData.newPlainText("Copied Text", textFileContent))
                                    Toast.makeText(context, "Text copied to clipboard", Toast.LENGTH_SHORT).show()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Copy All")
                            }
                        }

                        Spacer(modifier = Modifier.height(16.dp))

                        Text(
                            text = textFileContent!!,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontFamily = FontFamily.Monospace,
                                fontSize = 14.sp,
                                lineHeight = 22.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        } else if (pages.isEmpty()) {
            Box(
                modifier = modifier
                    .fillMaxSize()
                    .padding(innerPadding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Icon(
                        imageVector = Icons.Default.PictureAsPdf,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text("Document saved cleanly to:")
                    Text(
                        text = file.absolutePath,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(16.dp)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Button(
                            onClick = { shareFile(context, file) },
                            modifier = Modifier.testTag("viewer_empty_share_button")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Share")
                        }
                        OutlinedButton(
                            onClick = { saveAsLauncher.launch(file.name) },
                            modifier = Modifier.testTag("viewer_empty_save_button")
                        ) {
                            Icon(Icons.Default.Save, contentDescription = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Save")
                        }
                    }
                }
            }
        } else {
            // PDF PAGES VIEWER & ANNOTATIONS
            LazyColumn(
                modifier = modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .background(MaterialTheme.colorScheme.surfaceVariant),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp)
            ) {
                itemsIndexed(pages, key = { index, _ -> index }) { index, page ->
                    val activePageAnno = pageAnnotations[index] ?: PageAnnotations(index)

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp)),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp)
                    ) {
                        Column {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 12.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "Page ${index + 1} of ${pages.size}",
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold)
                                    )

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                        // Quick Text Box button for this specific page
                                        Text(
                                            text = "+ Add Text",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(6.dp))
                                                .clickable {
                                                    textBoxTargetPageIndex = index
                                                    showTextBoxDialog = true
                                                }
                                                .padding(horizontal = 6.dp, vertical = 2.dp)
                                        )

                                        if (activePageAnno.paths.isNotEmpty() || activePageAnno.stamps.isNotEmpty() || activePageAnno.redactions.isNotEmpty()) {
                                            Text(
                                                text = "Clear Page",
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                color = MaterialTheme.colorScheme.error,
                                                modifier = Modifier
                                                    .clip(RoundedCornerShape(6.dp))
                                                    .clickable {
                                                        pageAnnotations.remove(index)
                                                    }
                                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                            )
                                        }
                                    }
                                }
                            }

                            if (page.bitmapPath != null) {
                                Box(modifier = Modifier.fillMaxWidth()) {
                                    AsyncImage(
                                        model = File(page.bitmapPath),
                                        contentDescription = "Page ${index + 1}",
                                        modifier = Modifier.fillMaxWidth(),
                                        contentScale = ContentScale.FillWidth
                                    )

                                    // Canvas Overlay for Drawing, Highlighting, Redactions & Text Boxes
                                    Box(
                                        modifier = Modifier
                                            .matchParentSize()
                                            .then(
                                                if (annotationMode != AnnotationMode.NONE) {
                                                    Modifier.pointerInput(annotationMode, selectedPenColor, selectedHighlighterColor) {
                                                        detectDragGestures(
                                                            onDragStart = { offset ->
                                                                if (annotationMode == AnnotationMode.ERASER) {
                                                                    val current = pageAnnotations[index] ?: PageAnnotations(index)
                                                                    val filteredPaths = current.paths.filterNot { pathData ->
                                                                        pathData.points.any { pt -> hypot(pt.x - offset.x, pt.y - offset.y) < 40f }
                                                                    }
                                                                    pageAnnotations[index] = current.copy(paths = filteredPaths)
                                                                } else if (annotationMode == AnnotationMode.REDACT) {
                                                                    // Redaction Box
                                                                    val current = pageAnnotations[index] ?: PageAnnotations(index)
                                                                    val rWidth = size.width.toFloat()
                                                                    val rHeight = size.height.toFloat()
                                                                    val boxW = 120f / rWidth
                                                                    val boxH = 40f / rHeight
                                                                    val xR = (offset.x / rWidth).coerceIn(0f, 1f - boxW)
                                                                    val yR = (offset.y / rHeight).coerceIn(0f, 1f - boxH)
                                                                    val newRedact = RedactionRect(
                                                                        leftRatio = xR,
                                                                        topRatio = yR,
                                                                        rightRatio = xR + boxW,
                                                                        bottomRatio = yR + boxH,
                                                                        isBlackout = true
                                                                    )
                                                                    pageAnnotations[index] = current.copy(redactions = current.redactions + newRedact)
                                                                } else {
                                                                    val isHigh = annotationMode == AnnotationMode.HIGHLIGHTER
                                                                    val color = if (isHigh) selectedHighlighterColor else selectedPenColor
                                                                    val stroke = if (isHigh) 28f else 6f

                                                                    val newPath = DrawingPath(
                                                                        points = listOf(offset),
                                                                        color = color,
                                                                        strokeWidth = stroke,
                                                                        isHighlighter = isHigh
                                                                    )
                                                                    val current = pageAnnotations[index] ?: PageAnnotations(index)
                                                                    pageAnnotations[index] = current.copy(
                                                                        paths = current.paths + newPath
                                                                    )
                                                                }
                                                            },
                                                            onDrag = { change, _ ->
                                                                change.consume()
                                                                val current = pageAnnotations[index] ?: PageAnnotations(index)
                                                                if (annotationMode == AnnotationMode.ERASER) {
                                                                    val pos = change.position
                                                                    val filteredPaths = current.paths.filterNot { pathData ->
                                                                        pathData.points.any { pt -> hypot(pt.x - pos.x, pt.y - pos.y) < 40f }
                                                                    }
                                                                    pageAnnotations[index] = current.copy(paths = filteredPaths)
                                                                } else if (annotationMode != AnnotationMode.REDACT) {
                                                                    if (current.paths.isNotEmpty()) {
                                                                        val lastPath = current.paths.last()
                                                                        val updatedPath = lastPath.copy(
                                                                            points = lastPath.points + change.position
                                                                        )
                                                                        pageAnnotations[index] = current.copy(
                                                                            paths = current.paths.dropLast(1) + updatedPath
                                                                        )
                                                                    }
                                                                }
                                                            }
                                                        )
                                                    }
                                                } else Modifier
                                            )
                                    ) {
                                        Canvas(modifier = Modifier.matchParentSize()) {
                                            // 1. Draw Paths
                                            for (pathData in activePageAnno.paths) {
                                                if (pathData.points.size > 1) {
                                                    val path = Path()
                                                    path.moveTo(pathData.points.first().x, pathData.points.first().y)
                                                    for (ptIdx in 1 until pathData.points.size) {
                                                        path.lineTo(pathData.points[ptIdx].x, pathData.points[ptIdx].y)
                                                    }
                                                    drawPath(
                                                        path = path,
                                                        color = pathData.color,
                                                        alpha = if (pathData.isHighlighter) 0.4f else 1.0f,
                                                        style = Stroke(width = pathData.strokeWidth)
                                                    )
                                                }
                                            }

                                            // 2. Draw Redaction Rectangles
                                            for (redact in activePageAnno.redactions) {
                                                val left = redact.leftRatio * size.width
                                                val top = redact.topRatio * size.height
                                                val width = (redact.rightRatio - redact.leftRatio) * size.width
                                                val height = (redact.bottomRatio - redact.topRatio) * size.height
                                                drawRect(
                                                    color = if (redact.isBlackout) Color.Black else Color.White,
                                                    topLeft = Offset(left, top),
                                                    size = Size(width, height)
                                                )
                                            }
                                        }

                                        // Render Text Stamps / Electronic Signatures / Text Box Overlays
                                        for (stamp in activePageAnno.stamps) {
                                            Surface(
                                                color = stamp.backgroundColor ?: (if (stamp.isSignature) Color.White.copy(alpha = 0.95f) else Color.Transparent),
                                                shape = RoundedCornerShape(4.dp),
                                                border = if (stamp.isSignature) androidx.compose.foundation.BorderStroke(1.dp, stamp.color) else null,
                                                modifier = Modifier
                                                    .align(Alignment.TopStart)
                                                    .padding(
                                                        start = (stamp.xRatio * 320).dp,
                                                        top = (stamp.yRatio * 440).dp
                                                    )
                                            ) {
                                                Text(
                                                    text = stamp.text,
                                                    color = stamp.color,
                                                    fontSize = stamp.fontSize.sp,
                                                    fontWeight = if (stamp.isBold) FontWeight.Bold else FontWeight.Normal,
                                                    fontFamily = if (stamp.isSignature) FontFamily.Serif else FontFamily.SansSerif,
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // TEXT BOX CREATION DIALOG (FOR OVERWRITING & EDITING PDF CONTENT)
    if (showTextBoxDialog) {
        AlertDialog(
            onDismissRequest = { showTextBoxDialog = false },
            title = {
                Text("Insert Text Box on PDF", fontWeight = FontWeight.Bold)
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(
                        text = "Enter text to place on Page ${textBoxTargetPageIndex + 1}. You can enable background mask to cover and overwrite existing PDF text.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = textBoxText,
                        onValueChange = { textBoxText = it },
                        label = { Text("Text Content") },
                        modifier = Modifier.fillMaxWidth()
                    )

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column {
                                            Text("Mask / Whiteout Background", style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold))
                                            Text("Covers existing text with clean white", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Switch(
                                            checked = textBoxMaskBackground,
                                            onCheckedChange = { textBoxMaskBackground = it }
                                        )
                                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Bold Font", style = MaterialTheme.typography.bodySmall)
                        Switch(
                            checked = textBoxIsBold,
                            onCheckedChange = { textBoxIsBold = it }
                        )
                    }

                    Column {
                        Text("Font Size: ${textBoxFontSize.toInt()} pt", style = MaterialTheme.typography.bodySmall)
                        Slider(
                            value = textBoxFontSize,
                            onValueChange = { textBoxFontSize = it },
                            valueRange = 12f..36f,
                            steps = 12
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (textBoxText.isNotBlank()) {
                            val current = pageAnnotations[textBoxTargetPageIndex] ?: PageAnnotations(textBoxTargetPageIndex)
                            val newStamp = TextStamp(
                                text = textBoxText,
                                xRatio = 0.15f,
                                yRatio = 0.25f,
                                color = selectedPenColor,
                                isSignature = false,
                                fontSize = textBoxFontSize,
                                backgroundColor = if (textBoxMaskBackground) Color.White else null,
                                isBold = textBoxIsBold
                            )
                            pageAnnotations[textBoxTargetPageIndex] = current.copy(
                                stamps = current.stamps + newStamp
                            )
                            textBoxText = ""
                        }
                        showTextBoxDialog = false
                    }
                ) {
                    Text("Insert Text Box")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTextBoxDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // SIGNATURE PAD DIALOG
    if (showSignaturePad) {
        SignaturePadDialog(
            onDismiss = { showSignaturePad = false },
            onSignatureCaptured = { signatureText, sigColor ->
                val targetPage = 0
                val current = pageAnnotations[targetPage] ?: PageAnnotations(targetPage)
                val stamp = TextStamp(
                    text = signatureText,
                    xRatio = 0.5f,
                    yRatio = 0.75f,
                    color = sigColor,
                    isSignature = true
                )
                pageAnnotations[targetPage] = current.copy(stamps = current.stamps + stamp)
                showSignaturePad = false
            }
        )
    }

    // OCR Bottom sheet
    if (ocrResult != null) {
        OcrResultBottomSheet(
            ocrResult = ocrResult,
            onDismiss = { viewModel?.clearOcrResult() }
        )
    }
}

private fun shareFile(context: Context, file: File) {
    try {
        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val ext = file.extension.lowercase()
        val mime = when (ext) {
            "pdf" -> "application/pdf"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "txt" -> "text/plain"
            "md" -> "text/markdown"
            "html" -> "text/html"
            "docx" -> "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
            "zip" -> "application/zip"
            else -> "*/*"
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = mime
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Share Document"))
    } catch (e: Exception) {
        e.printStackTrace()
    }
}
