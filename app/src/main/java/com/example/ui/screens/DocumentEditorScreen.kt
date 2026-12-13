package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.OffsetMapping
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.input.TransformedText
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.ConversionMode
import com.example.ui.components.FindReplaceBar
import com.example.ui.components.FormatToolbar
import com.example.ui.components.OcrResultBottomSheet
import com.example.ui.components.OutputFileActionsCard
import com.example.ui.components.RichTextToolbar
import com.example.ui.theme.extendedColors
import com.example.util.FileActionsHelper
import com.example.util.HeadingLevel
import com.example.util.RichAlignment
import com.example.util.RichDocumentMutator
import com.example.util.RichParagraphFormat
import com.example.viewmodel.PdfViewModel
import kotlinx.coroutines.launch
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DocumentEditorScreen(
    viewModel: PdfViewModel,
    onBack: () -> Unit,
    onNavigateToViewer: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val context = LocalContext.current
    val extColors = MaterialTheme.extendedColors
    val title by viewModel.editorTitle.collectAsStateWithLifecycle()
    val richDoc by viewModel.richDocument.collectAsStateWithLifecycle()
    val activeStyle by viewModel.activeTypingStyle.collectAsStateWithLifecycle()
    val richSelection by viewModel.richSelection.collectAsStateWithLifecycle()
    val canUndo by viewModel.canUndo.collectAsStateWithLifecycle()
    val canRedo by viewModel.canRedo.collectAsStateWithLifecycle()
    val options by viewModel.formatOptions.collectAsStateWithLifecycle()
    val isProcessing by viewModel.isProcessing.collectAsStateWithLifecycle()
    val statusMsg by viewModel.statusMessage.collectAsStateWithLifecycle()
    val mode by viewModel.currentMode.collectAsStateWithLifecycle()
    val lastExported by viewModel.lastExportedDocument.collectAsStateWithLifecycle()
    val verifiedEditorFile by viewModel.editorVerifiedFile.collectAsStateWithLifecycle()
    val imageUris by viewModel.imageUris.collectAsStateWithLifecycle()

    val isImageMode = mode == ConversionMode.IMAGE_TO_PDF || (imageUris.isNotEmpty() && richDoc.text.isBlank())
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }
    var exportedInSession by remember { mutableStateOf(false) }

    // Find & Replace UI state
    var showFindReplace by remember { mutableStateOf(false) }
    var findQuery by remember { mutableStateOf("") }
    var replaceQuery by remember { mutableStateOf("") }
    var activeMatchIdx by remember { mutableIntStateOf(0) }

    val matches = remember(richDoc.text, findQuery) {
        RichDocumentMutator.findMatches(richDoc.text, findQuery, ignoreCase = true)
    }
    LaunchedEffect(matches.size) {
        if (activeMatchIdx >= matches.size) {
            activeMatchIdx = 0
        }
    }

    val imagePicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickMultipleVisualMedia()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.setImageUris(imageUris + uris)
        }
    }

    LaunchedEffect(statusMsg) {
        statusMsg?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearStatusMessage()
        }
    }

    val currentParaIdx = remember(richDoc.text, richSelection) {
        richDoc.paragraphIndexAt(richSelection.start)
    }
    val currentParaFormat = richDoc.paragraphFormats[currentParaIdx] ?: RichParagraphFormat()

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (isImageMode) "Images to PDF Studio" else "Rich Text Editor",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = if (isImageMode) {
                                "${imageUris.size} Image(s) • Borderless Guaranteed"
                            } else {
                                "${richDoc.wordCount()} words • ${richDoc.charCount()} chars • ${options.pageSizeName}"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("editor_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    val ocrResult by viewModel.ocrScanResult.collectAsStateWithLifecycle()
                    if (ocrResult != null) {
                        OcrResultBottomSheet(
                            ocrResult = ocrResult!!,
                            onDismiss = { viewModel.clearOcrResult() }
                        )
                    }

                    if (lastExported != null && File(lastExported!!.filePath).exists()) {
                        IconButton(
                            onClick = { onNavigateToViewer(lastExported!!.filePath) },
                            modifier = Modifier.testTag("editor_view_exported_button")
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = "View Exported Document",
                                tint = extColors.success
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        },
        bottomBar = {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                tonalElevation = 3.dp,
                shadowElevation = 6.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                if (isImageMode) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${imageUris.size} Page(s) Selected",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Zero Border • 100% Edge-to-Edge",
                                style = MaterialTheme.typography.labelSmall,
                                color = extColors.success
                            )
                        }

                        Button(
                            onClick = {
                                exportedInSession = true
                                viewModel.convertImagesToPdf()
                            },
                            enabled = !isProcessing && imageUris.isNotEmpty(),
                            modifier = Modifier.testTag("convert_now_button")
                        ) {
                            if (isProcessing) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(18.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Generating...")
                            } else {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Convert to PDF")
                            }
                        }
                    }
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "${richDoc.wordCount()} Words • ${richDoc.charCount()} Chars",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.testTag("editor_word_count")
                            )
                            Text(
                                text = "PDF Layout: ${options.pageSizeName} • ${options.paperStyle}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    exportedInSession = true
                                    viewModel.exportRichDocument("pdf")
                                },
                                enabled = !isProcessing,
                                modifier = Modifier
                                    .weight(1.2f)
                                    .testTag("export_pdf_button"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                if (isProcessing) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        strokeWidth = 2.dp
                                    )
                                } else {
                                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(16.dp))
                                }
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("PDF", fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = {
                                    exportedInSession = true
                                    viewModel.exportRichDocument("docx")
                                },
                                enabled = !isProcessing,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("export_docx_button"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Text("DOCX", fontWeight = FontWeight.SemiBold)
                            }
                            OutlinedButton(
                                onClick = {
                                    exportedInSession = true
                                    viewModel.exportRichDocument("txt")
                                },
                                enabled = !isProcessing,
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("export_txt_button"),
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 10.dp)
                            ) {
                                Text("TXT", fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(if (isImageMode) "Image Preview (${imageUris.size})" else "Editor") },
                    icon = {
                        Icon(
                            imageVector = if (isImageMode) Icons.Default.Image else Icons.Default.Description,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                    },
                    modifier = Modifier.testTag("editor_tab_preview")
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Watermark & Page Style") },
                    icon = { Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("editor_tab_format")
                )
            }

            if (exportedInSession && !isProcessing && verifiedEditorFile != null && verifiedEditorFile!!.exists()) {
                val exportedFile = verifiedEditorFile!!
                OutputFileActionsCard(
                    file = exportedFile,
                    title = "Success",
                    subtitle = "${exportedFile.name} • Verified and ready",
                    onOpen = { onNavigateToViewer(exportedFile.absolutePath) },
                    onMessage = { msg -> Toast.makeText(context, msg, Toast.LENGTH_SHORT).show() },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)
                )
            }

            if (selectedTab == 0) {
                if (isImageMode) {
                    ImageToPdfEditorContent(
                        title = title,
                        imageUris = imageUris,
                        watermarkText = options.watermarkText,
                        onTitleChange = { viewModel.updateEditorTitle(it) },
                        onAddImages = {
                            imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                        },
                        onMoveUp = { viewModel.moveImageUp(it) },
                        onMoveDown = { viewModel.moveImageDown(it) },
                        onRemove = { viewModel.removeImageUri(it) }
                    )
                } else {
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        OutlinedTextField(
                            value = title,
                            onValueChange = { viewModel.updateEditorTitle(it) },
                            label = { Text("Document Title") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("document_title_input"),
                            shape = RoundedCornerShape(12.dp)
                        )

                        RichTextToolbar(
                            activeStyle = activeStyle,
                            currentHeading = currentParaFormat.heading,
                            currentAlignment = currentParaFormat.alignment,
                            canUndo = canUndo,
                            canRedo = canRedo,
                            showFindReplace = showFindReplace,
                            onUndo = { viewModel.undoRichEdit() },
                            onRedo = { viewModel.redoRichEdit() },
                            onToggleFindReplace = { showFindReplace = !showFindReplace },
                            onToggleBold = { viewModel.toggleRichBold() },
                            onToggleItalic = { viewModel.toggleRichItalic() },
                            onToggleUnderline = { viewModel.toggleRichUnderline() },
                            onToggleStrikethrough = { viewModel.toggleRichStrikethrough() },
                            onSelectHeading = { viewModel.setRichHeading(it) },
                            onSelectAlignment = { viewModel.setRichAlignment(it) },
                            onToggleList = { viewModel.toggleRichList(it) },
                            onSelectFontFamily = { viewModel.setRichFontFamily(it) },
                            onSelectFontSize = { viewModel.setRichFontSize(it) },
                            onSelectTextColor = { viewModel.setRichTextColor(it) },
                            onSelectHighlightColor = { viewModel.setRichHighlightColor(it) }
                        )

                        AnimatedVisibility(visible = showFindReplace) {
                            FindReplaceBar(
                                findQuery = findQuery,
                                replaceQuery = replaceQuery,
                                matchCount = matches.size,
                                activeMatchIndex = activeMatchIdx,
                                onFindQueryChange = {
                                    findQuery = it
                                    activeMatchIdx = 0
                                },
                                onReplaceQueryChange = { replaceQuery = it },
                                onPrevMatch = {
                                    if (matches.isNotEmpty()) {
                                        activeMatchIdx = if (activeMatchIdx - 1 < 0) matches.lastIndex else activeMatchIdx - 1
                                        val r = matches[activeMatchIdx]
                                        viewModel.updateRichTextAndSelection(richDoc.text, TextRange(r.first, r.last + 1))
                                    }
                                },
                                onNextMatch = {
                                    if (matches.isNotEmpty()) {
                                        activeMatchIdx = (activeMatchIdx + 1) % matches.size
                                        val r = matches[activeMatchIdx]
                                        viewModel.updateRichTextAndSelection(richDoc.text, TextRange(r.first, r.last + 1))
                                    }
                                },
                                onReplaceOne = {
                                    if (matches.isNotEmpty()) {
                                        val r = matches[activeMatchIdx.coerceIn(0, matches.lastIndex)]
                                        viewModel.replaceRichRange(r, replaceQuery)
                                    }
                                },
                                onReplaceAll = {
                                    val count = viewModel.replaceAllRich(findQuery, replaceQuery)
                                    scope.launch {
                                        snackbarHostState.showSnackbar("Replaced $count occurrence(s)")
                                    }
                                },
                                onClose = { showFindReplace = false }
                            )
                        }

                        // Theme-aware Rich Text Editor Card
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                val guideLineColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f)
                                if (options.paperStyle in listOf("Ruled Lines", "Ruled", "Graph Grid", "Grid")) {
                                    Canvas(modifier = Modifier.matchParentSize()) {
                                        val isRuled = options.paperStyle.startsWith("Ruled")
                                        if (isRuled) {
                                            var y = 64f
                                            while (y < size.height) {
                                                drawLine(guideLineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 1f)
                                                y += 28f
                                            }
                                        } else {
                                            var x = 0f
                                            while (x < size.width) {
                                                drawLine(guideLineColor, Offset(x, 0f), Offset(x, size.height), strokeWidth = 0.8f)
                                                x += 24f
                                            }
                                            var y = 0f
                                            while (y < size.height) {
                                                drawLine(guideLineColor, Offset(0f, y), Offset(size.width, y), strokeWidth = 0.8f)
                                                y += 24f
                                            }
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = options.headerText.ifBlank { "${options.pageSizeName} RICH DOCUMENT" },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "${options.fontFamily} • ${options.fontSize.toInt()}pt",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }

                                    val defaultTextColor = MaterialTheme.colorScheme.onSurface
                                    val visualTransformation = remember(
                                        richDoc,
                                        defaultTextColor,
                                        options.fontSize,
                                        options.fontFamily
                                    ) {
                                        VisualTransformation {
                                            val styled = richDoc.toAnnotatedString(
                                                defaultTextColor = defaultTextColor,
                                                defaultFontSizeSp = options.fontSize,
                                                defaultFontFamily = options.fontFamily
                                            )
                                            TransformedText(styled, OffsetMapping.Identity)
                                        }
                                    }

                                    val textFieldValue = TextFieldValue(
                                        text = richDoc.text,
                                        selection = TextRange(
                                            richSelection.start.coerceIn(0, richDoc.text.length),
                                            richSelection.end.coerceIn(0, richDoc.text.length)
                                        )
                                    )

                                    Box(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .heightIn(min = 340.dp)
                                    ) {
                                        if (richDoc.text.isEmpty()) {
                                            Text(
                                                text = "Start writing your document here...",
                                                style = MaterialTheme.typography.bodyLarge,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                                            )
                                        }
                                        BasicTextField(
                                            value = textFieldValue,
                                            onValueChange = { updated ->
                                                viewModel.updateRichTextAndSelection(updated.text, updated.selection)
                                            },
                                            visualTransformation = visualTransformation,
                                            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                            textStyle = MaterialTheme.typography.bodyMedium.copy(
                                                color = defaultTextColor,
                                                fontSize = options.fontSize.sp
                                            ),
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .heightIn(min = 340.dp)
                                                .testTag("document_text_editor")
                                        )
                                    }

                                    if (options.watermarkText.isNotBlank()) {
                                        Surface(
                                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.align(Alignment.CenterHorizontally)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(
                                                    Icons.Default.WaterDrop,
                                                    contentDescription = null,
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(14.dp)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "PDF WATERMARK: ${options.watermarkText} (${if (options.watermarkTiled) "Tiled" else "Center"})",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Bold,
                                                    color = MaterialTheme.colorScheme.onPrimaryContainer
                                                )
                                            }
                                        }
                                    }

                                    Text(
                                        text = options.footerText.replace("{page}", "1").replace("{total}", "1"),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.align(Alignment.End)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState())
                        .padding(16.dp)
                ) {
                    FormatToolbar(
                        options = options,
                        onOptionsChange = { viewModel.updateFormatOptions(it) }
                    )
                }
            }
        }
    }
}

@Composable
private fun ImageToPdfEditorContent(
    title: String,
    imageUris: List<android.net.Uri>,
    watermarkText: String,
    onTitleChange: (String) -> Unit,
    onAddImages: () -> Unit,
    onMoveUp: (Int) -> Unit,
    onMoveDown: (Int) -> Unit,
    onRemove: (android.net.Uri) -> Unit
) {
    val extColors = MaterialTheme.extendedColors
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        OutlinedTextField(
            value = title,
            onValueChange = onTitleChange,
            label = { Text("PDF Document Title") },
            singleLine = true,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("document_title_input"),
            shape = RoundedCornerShape(12.dp)
        )

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = extColors.successContainer,
            border = BorderStroke(1.dp, extColors.success.copy(alpha = 0.5f))
        ) {
            Row(
                modifier = Modifier.padding(12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = extColors.success, modifier = Modifier.size(20.dp))
                Spacer(modifier = Modifier.width(10.dp))
                Column {
                    Text(
                        text = "True Zero-Border Output",
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = extColors.onSuccessContainer
                    )
                    Text(
                        text = "PDF dimensions match your images exactly. No white borders, padding, or letterboxing.",
                        style = MaterialTheme.typography.bodySmall,
                        color = extColors.onSuccessContainer
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Page Sequence (${imageUris.size} Images)",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
            )
            Button(onClick = onAddImages) {
                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Add Photos")
            }
        }

        if (imageUris.isEmpty()) {
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onAddImages)
                    .padding(vertical = 12.dp),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.AddPhotoAlternate,
                        contentDescription = null,
                        modifier = Modifier.size(56.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "No images selected yet",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Tap to pick JPEG, PNG, or WEBP photos to convert into a borderless PDF.",
                        style = MaterialTheme.typography.bodySmall,
                        textAlign = TextAlign.Center,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Button(onClick = onAddImages) {
                        Text("Select Images Now")
                    }
                }
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                imageUris.forEachIndexed { index, uri ->
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(70.dp)
                                    .clip(RoundedCornerShape(8.dp))
                                    .background(MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                AsyncImage(
                                    model = uri,
                                    contentDescription = "Image preview page ${index + 1}",
                                    modifier = Modifier.fillMaxSize(),
                                    contentScale = ContentScale.Crop
                                )
                                if (watermarkText.isNotBlank()) {
                                    Surface(
                                        color = extColors.overlayScrim,
                                        modifier = Modifier.align(Alignment.BottomCenter)
                                    ) {
                                        Text(
                                            text = "WM",
                                            fontSize = 9.sp,
                                            color = extColors.onOverlayScrim,
                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                        )
                                    }
                                }
                            }

                            Spacer(modifier = Modifier.width(14.dp))

                            Column(modifier = Modifier.weight(1f)) {
                                Surface(
                                    shape = RoundedCornerShape(4.dp),
                                    color = MaterialTheme.colorScheme.primaryContainer
                                ) {
                                    Text(
                                        text = "PAGE ${index + 1} OF ${imageUris.size}",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = uri.lastPathSegment ?: "Image ${index + 1}",
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "Full Quality • 0 Border Fill",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = extColors.success
                                )
                            }

                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                IconButton(
                                    onClick = { onMoveUp(index) },
                                    enabled = index > 0,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onMoveDown(index) },
                                    enabled = index < imageUris.size - 1,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down", modifier = Modifier.size(18.dp))
                                }
                                IconButton(
                                    onClick = { onRemove(uri) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        Icons.Default.Delete,
                                        contentDescription = "Remove",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(18.dp)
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
