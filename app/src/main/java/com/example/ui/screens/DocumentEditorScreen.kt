package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.ViewCarousel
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
import androidx.compose.material3.OutlinedTextFieldDefaults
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.example.data.model.ConversionMode
import com.example.ui.components.FormatToolbar
import com.example.ui.components.OutputFileActionsCard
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
    val title by viewModel.editorTitle.collectAsStateWithLifecycle()
    val text by viewModel.editorText.collectAsStateWithLifecycle()
    val options by viewModel.formatOptions.collectAsStateWithLifecycle()
    val isProcessing by viewModel.isProcessing.collectAsStateWithLifecycle()
    val statusMsg by viewModel.statusMessage.collectAsStateWithLifecycle()
    val mode by viewModel.currentMode.collectAsStateWithLifecycle()
    val lastExported by viewModel.lastExportedDocument.collectAsStateWithLifecycle()
    val imageUris by viewModel.imageUris.collectAsStateWithLifecycle()

    val isImageMode = mode == ConversionMode.IMAGE_TO_PDF || (imageUris.isNotEmpty() && text.isBlank())
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }
    var selectedTab by remember { mutableIntStateOf(0) }
    var exportedInSession by remember { androidx.compose.runtime.mutableStateOf(false) }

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

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = if (isImageMode) "Images to PDF Studio" else "Text & Document Editor",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                        )
                        Text(
                            text = if (isImageMode) "${imageUris.size} Image(s) • Borderless Guaranteed" else "${options.pageSizeName} • ${options.paperStyle}",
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
                        com.example.ui.components.OcrResultBottomSheet(
                            ocrResult = ocrResult!!,
                            onDismiss = { viewModel.clearOcrResult() }
                        )
                    }

                    if (lastExported != null) {
                        IconButton(
                            onClick = { onNavigateToViewer(lastExported!!.filePath) },
                            modifier = Modifier.testTag("editor_view_exported_button")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "View Converted PDF", tint = Color(0xFF10B981))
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
                shadowElevation = 8.dp,
                color = MaterialTheme.colorScheme.surface
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        if (isImageMode) {
                            Text(
                                text = "${imageUris.size} Page(s) Selected",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Zero Border • 100% Edge-to-Edge",
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFF10B981)
                            )
                        } else {
                            Text(
                                text = "${text.split("\\s+".toRegex()).size} Words • ${text.length} Chars",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${options.pageSizeName} • ${options.fontSize.toInt()}pt • ${options.fontFamily}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }

                    Button(
                        onClick = {
                            exportedInSession = true
                            if (isImageMode) {
                                viewModel.convertImagesToPdf()
                            } else {
                                viewModel.convertTextToPdf()
                            }
                        },
                        enabled = !isProcessing && (!isImageMode || imageUris.isNotEmpty()),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary
                        ),
                        modifier = Modifier.testTag("convert_now_button")
                    ) {
                        if (isProcessing) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                color = Color.White,
                                strokeWidth = 2.dp
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Generating...")
                        } else {
                            Icon(
                                imageVector = Icons.Default.PictureAsPdf,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Convert to PDF")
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
            // Tab row between Editor & Styling Options
            TabRow(
                selectedTabIndex = selectedTab,
                containerColor = MaterialTheme.colorScheme.surface
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text(if (isImageMode) "Image Preview (${imageUris.size})" else "Document Preview & Text") },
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
                    text = { Text("Watermark & Styling") },
                    icon = { Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("editor_tab_format")
                )
            }

            if (exportedInSession && !isProcessing && lastExported != null) {
                val exportedFile = File(lastExported!!.filePath)
                if (exportedFile.exists()) {
                    OutputFileActionsCard(
                        file = exportedFile,
                        title = "PDF Generated",
                        subtitle = "${lastExported!!.title} • ${lastExported!!.pageCount} page(s) • ${lastExported!!.fileSizeFormatted}",
                        onOpen = { onNavigateToViewer(exportedFile.absolutePath) },
                        onMessage = { msg -> scope.launch { snackbarHostState.showSnackbar(msg) } },
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp)
                    )
                }
            }

            if (selectedTab == 0) {
                if (isImageMode) {
                    // IMAGE PREVIEW & MANAGEMENT (USER BRIEF REQUIREMENT)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Title
                        OutlinedTextField(
                            value = title,
                            onValueChange = { viewModel.updateEditorTitle(it) },
                            label = { Text("PDF Document Title") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("document_title_input"),
                            shape = RoundedCornerShape(12.dp)
                        )

                        // Zero Border Status Banner
                        Surface(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            color = Color(0xFFE8F5E9),
                            border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFFA5D6A7))
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = Color(0xFF2E7D32), modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column {
                                    Text(
                                        text = "True Zero-Border Output",
                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                        color = Color(0xFF1B5E20)
                                    )
                                    Text(
                                        text = "PDF dimensions match your images exactly. No white borders, padding, or letterboxing.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Color(0xFF2E7D32)
                                    )
                                }
                            }
                        }

                        // Add More Images & Actions
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Page Sequence (${imageUris.size} Images)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Button(
                                onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(Icons.Default.AddPhotoAlternate, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Add Photos")
                            }
                        }

                        if (imageUris.isEmpty()) {
                            // Empty state
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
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
                                    Button(onClick = { imagePicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }) {
                                        Text("Select Images Now")
                                    }
                                }
                            }
                        } else {
                            // Image items preview list
                            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                imageUris.forEachIndexed { index, uri ->
                                    Card(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .shadow(2.dp, RoundedCornerShape(12.dp)),
                                        shape = RoundedCornerShape(12.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color.White)
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            // Thumbnail Preview
                                            Box(
                                                modifier = Modifier
                                                    .size(70.dp)
                                                    .clip(RoundedCornerShape(8.dp))
                                                    .background(Color(0xFFF1F5F9))
                                            ) {
                                                AsyncImage(
                                                    model = uri,
                                                    contentDescription = "Image preview page ${index + 1}",
                                                    modifier = Modifier.fillMaxSize(),
                                                    contentScale = ContentScale.Crop
                                                )
                                                // Watermark indicator on preview if set
                                                if (options.watermarkText.isNotBlank()) {
                                                    Surface(
                                                        color = Color.Black.copy(alpha = 0.6f),
                                                        modifier = Modifier.align(Alignment.BottomCenter)
                                                    ) {
                                                        Text(
                                                            text = "WM",
                                                            fontSize = 9.sp,
                                                            color = Color.White,
                                                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                                        )
                                                    }
                                                }
                                            }

                                            Spacer(modifier = Modifier.width(14.dp))

                                            Column(modifier = Modifier.weight(1f)) {
                                                Surface(
                                                    shape = RoundedCornerShape(4.dp),
                                                    color = MaterialTheme.colorScheme.primary.copy(alpha = 0.1f)
                                                ) {
                                                    Text(
                                                        text = "PAGE ${index + 1} OF ${imageUris.size}",
                                                        fontSize = 11.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = MaterialTheme.colorScheme.primary,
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
                                                    color = Color(0xFF059669)
                                                )
                                            }

                                            // Reorder & Delete controls
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                IconButton(
                                                    onClick = { viewModel.moveImageUp(index) },
                                                    enabled = index > 0,
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(Icons.Default.ArrowUpward, contentDescription = "Move Up", modifier = Modifier.size(18.dp))
                                                }
                                                IconButton(
                                                    onClick = { viewModel.moveImageDown(index) },
                                                    enabled = index < imageUris.size - 1,
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(Icons.Default.ArrowDownward, contentDescription = "Move Down", modifier = Modifier.size(18.dp))
                                                }
                                                IconButton(
                                                    onClick = { viewModel.removeImageUri(uri) },
                                                    modifier = Modifier.size(32.dp)
                                                ) {
                                                    Icon(Icons.Default.Delete, contentDescription = "Remove", tint = Color(0xFFEF4444), modifier = Modifier.size(18.dp))
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                } else {
                    // TEXT DOCUMENT PREVIEW & EDITOR (USER BRIEF REQUIREMENT)
                    Column(
                        modifier = Modifier
                            .fillMaxSize()
                            .verticalScroll(rememberScrollState())
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(16.dp)
                    ) {
                        // Title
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

                        // Live Paper Sheet Preview Card (honoring Paper Style & Watermark)
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .shadow(4.dp, RoundedCornerShape(12.dp)),
                            colors = CardDefaults.cardColors(
                                containerColor = try {
                                    Color(android.graphics.Color.parseColor(options.paperColorHex))
                                } catch (e: Exception) {
                                    Color.White
                                }
                            ),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Box(modifier = Modifier.fillMaxWidth()) {
                                // Draw Ruled lines or Graph grid if selected
                                if (options.paperStyle in listOf("Ruled Lines", "Ruled", "Graph Grid", "Grid")) {
                                    Canvas(modifier = Modifier.matchParentSize()) {
                                        val isRuled = options.paperStyle.startsWith("Ruled")
                                        if (isRuled) {
                                            var y = 60f
                                            while (y < size.height) {
                                                drawLine(
                                                    color = Color(0xFF93C5FD).copy(alpha = 0.5f),
                                                    start = Offset(0f, y),
                                                    end = Offset(size.width, y),
                                                    strokeWidth = 1f
                                                )
                                                y += 26f
                                            }
                                        } else {
                                            var x = 0f
                                            while (x < size.width) {
                                                drawLine(
                                                    color = Color(0xFF94A3B8).copy(alpha = 0.3f),
                                                    start = Offset(x, 0f),
                                                    end = Offset(x, size.height),
                                                    strokeWidth = 0.8f
                                                )
                                                x += 22f
                                            }
                                            var y = 0f
                                            while (y < size.height) {
                                                drawLine(
                                                    color = Color(0xFF94A3B8).copy(alpha = 0.3f),
                                                    start = Offset(0f, y),
                                                    end = Offset(size.width, y),
                                                    strokeWidth = 0.8f
                                                )
                                                y += 22f
                                            }
                                        }
                                    }
                                }

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = options.headerText.ifBlank { "LIVE ${options.pageSizeName} PAGE PREVIEW" },
                                            fontSize = 10.sp,
                                            color = try { Color(android.graphics.Color.parseColor(options.textColorHex)).copy(alpha = 0.6f) } catch (e: Exception) { Color.Gray }
                                        )
                                        Text(
                                            text = "${options.pageSizeName} • ${options.fontSize.toInt()}pt • ${options.paperStyle}",
                                            fontSize = 10.sp,
                                            color = try { Color(android.graphics.Color.parseColor(options.textColorHex)).copy(alpha = 0.6f) } catch (e: Exception) { Color.Gray }
                                        )
                                    }

                                    Spacer(modifier = Modifier.height(12.dp))

                                    OutlinedTextField(
                                        value = text,
                                        onValueChange = { viewModel.updateEditorText(it) },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(380.dp)
                                            .testTag("document_text_editor"),
                                        placeholder = { Text("Type or paste document content here...") },
                                        colors = OutlinedTextFieldDefaults.colors(
                                            focusedBorderColor = Color.Transparent,
                                            unfocusedBorderColor = Color.Transparent,
                                            focusedContainerColor = Color.Transparent,
                                            unfocusedContainerColor = Color.Transparent,
                                            focusedTextColor = try { Color(android.graphics.Color.parseColor(options.textColorHex)) } catch (e: Exception) { Color.Black },
                                            unfocusedTextColor = try { Color(android.graphics.Color.parseColor(options.textColorHex)) } catch (e: Exception) { Color.Black }
                                        ),
                                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                                            fontSize = options.fontSize.sp,
                                            fontFamily = when (options.fontFamily) {
                                                "Serif" -> FontFamily.Serif
                                                "Monospace" -> FontFamily.Monospace
                                                else -> FontFamily.SansSerif
                                            },
                                            textAlign = when (options.textAlignment) {
                                                "Center" -> TextAlign.Center
                                                "Right" -> TextAlign.Right
                                                else -> TextAlign.Left
                                            }
                                        )
                                    )

                                    if (options.watermarkText.isNotBlank()) {
                                        val wmColor = try {
                                            Color(android.graphics.Color.parseColor(options.watermarkColorHex))
                                                .copy(alpha = options.watermarkOpacity.coerceIn(0.1f, 0.9f))
                                        } catch (e: Exception) {
                                            Color.Red.copy(alpha = 0.3f)
                                        }

                                        Surface(
                                            color = wmColor.copy(alpha = 0.12f),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.align(Alignment.CenterHorizontally)
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Icon(Icons.Default.WaterDrop, contentDescription = null, tint = wmColor, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "WATERMARK: ${options.watermarkText} (${if (options.watermarkTiled) "Tiled Grid" else "Center"})",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = wmColor
                                                )
                                            }
                                        }
                                    }

                                    Spacer(modifier = Modifier.height(8.dp))

                                    Text(
                                        text = options.footerText.replace("{page}", "1").replace("{total}", "1"),
                                        fontSize = 10.sp,
                                        color = try { Color(android.graphics.Color.parseColor(options.textColorHex)).copy(alpha = 0.6f) } catch (e: Exception) { Color.Gray },
                                        modifier = Modifier.align(Alignment.End)
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // Format & Styling Options Screen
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
