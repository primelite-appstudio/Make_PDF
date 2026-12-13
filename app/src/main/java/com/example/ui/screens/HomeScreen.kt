package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddPhotoAlternate
import androidx.compose.material.icons.filled.Article
import androidx.compose.material.icons.filled.BrightnessAuto
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.ImageSearch
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Reorder
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.BuildConfig
import com.example.data.model.ConversionMode
import com.example.data.model.ConvertedDocument
import com.example.ui.components.DragDropBox
import com.example.ui.components.SyncSettingsBottomSheet
import com.example.ui.theme.ThemeMode
import com.example.ui.theme.extendedColors
import com.example.util.FileActionsHelper
import com.example.viewmodel.PdfViewModel
import kotlinx.coroutines.launch
import java.io.File

enum class UtilityCategory(val label: String) {
    ALL("All"),
    DOCUMENTS("Documents"),
    MEDIA("Media"),
    DAILY_TOOLS("Daily Tools"),
    PHONE_TOOLS("Phone Tools")
}

private enum class ToolAccentRole {
    PRIMARY, SECONDARY, TERTIARY, SUCCESS, WARNING
}

private data class UtilityToolItem(
    val id: String,
    val title: String,
    val subtitle: String,
    val category: UtilityCategory,
    val icon: ImageVector,
    val accentRole: ToolAccentRole,
    val keywords: String,
    val badge: String? = null,
    val onClick: () -> Unit
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    viewModel: PdfViewModel,
    onNavigateToEditor: () -> Unit,
    onNavigateToReorganizer: () -> Unit,
    onNavigateToCompress: () -> Unit,
    onNavigateToConversionHub: () -> Unit,
    onNavigateToBatch: () -> Unit,
    onNavigateToHistory: () -> Unit,
    onNavigateToViewer: (String) -> Unit,
    onNavigateToDocScanner: () -> Unit,
    onNavigateToImageToText: () -> Unit,
    onNavigateToQrScanner: () -> Unit,
    onNavigateToQrGenerator: (String?) -> Unit,
    onNavigateToUrlShortener: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val historyDocs by viewModel.historyDocuments.collectAsStateWithLifecycle()
    val favoriteToolIds by viewModel.favoriteToolIds.collectAsStateWithLifecycle()
    val webDavConfig by viewModel.webDavConfig.collectAsStateWithLifecycle()
    val localSyncConfig by viewModel.localSyncConfig.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()

    var showSyncSettings by remember { mutableStateOf(false) }
    var showThemeMenu by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf(UtilityCategory.ALL) }
    var filePendingSave by remember { mutableStateOf<File?>(null) }

    val saveFileLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri ->
        val src = filePendingSave
        filePendingSave = null
        if (destUri != null && src != null) {
            FileActionsHelper.saveFileToDestinationUri(context, src, destUri)
                .onSuccess {
                    scope.launch { snackbarHostState.showSnackbar("Saved ${src.name} to chosen folder") }
                }
                .onFailure { err ->
                    scope.launch { snackbarHostState.showSnackbar(err.message ?: "Failed to save file") }
                }
        }
    }

    val allTools = remember(
        onNavigateToDocScanner,
        onNavigateToConversionHub,
        onNavigateToEditor,
        onNavigateToReorganizer,
        onNavigateToCompress,
        onNavigateToImageToText,
        onNavigateToQrScanner,
        onNavigateToQrGenerator,
        onNavigateToUrlShortener,
        onNavigateToBatch,
        onNavigateToHistory
    ) {
        listOf(
            // DOCUMENTS
            UtilityToolItem(
                id = "conversion_hub",
                title = "Conversion Hub",
                subtitle = "Auto-detect & convert 14 docs, sheets, slides & images",
                category = UtilityCategory.DOCUMENTS,
                icon = Icons.Default.SwapHoriz,
                accentRole = ToolAccentRole.PRIMARY,
                keywords = "convert pdf docx odt rtf txt html md xlsx csv ods pptx odp jpg png hub",
                badge = "14 Formats",
                onClick = onNavigateToConversionHub
            ),
            UtilityToolItem(
                id = "doc_scanner",
                title = "Document Scanner",
                subtitle = "Scan pages cleanly with ML Kit to PDF",
                category = UtilityCategory.DOCUMENTS,
                icon = Icons.Default.DocumentScanner,
                accentRole = ToolAccentRole.TERTIARY,
                keywords = "scan camera document mlkit pdf edge crop",
                badge = "On-Device",
                onClick = onNavigateToDocScanner
            ),
            UtilityToolItem(
                id = "editor_text",
                title = "Rich Text Editor",
                subtitle = "Format headings, lists, styles & export PDF/DOCX/TXT",
                category = UtilityCategory.DOCUMENTS,
                icon = Icons.Default.TextSnippet,
                accentRole = ToolAccentRole.SECONDARY,
                keywords = "text write editor watermark style font pdf docx txt",
                onClick = {
                    viewModel.setMode(ConversionMode.TEXT_TO_PDF)
                    onNavigateToEditor()
                }
            ),
            UtilityToolItem(
                id = "reorganizer",
                title = "Organize & Merge",
                subtitle = "Reorder, rotate, duplicate or split pages",
                category = UtilityCategory.DOCUMENTS,
                icon = Icons.Default.Reorder,
                accentRole = ToolAccentRole.PRIMARY,
                keywords = "merge split rotate delete reorder pages pdf",
                onClick = {
                    viewModel.setMode(ConversionMode.PDF_ORGANIZER)
                    onNavigateToReorganizer()
                }
            ),
            UtilityToolItem(
                id = "compress",
                title = "Compress PDF",
                subtitle = "Reduce PDF file size while keeping clarity",
                category = UtilityCategory.DOCUMENTS,
                icon = Icons.Default.Compress,
                accentRole = ToolAccentRole.WARNING,
                keywords = "compress shrink optimize size reduce pdf",
                onClick = {
                    viewModel.setMode(ConversionMode.COMPRESS_PDF)
                    onNavigateToCompress()
                }
            ),

            // MEDIA
            UtilityToolItem(
                id = "image_to_text",
                title = "Image to Text (OCR)",
                subtitle = "Recognize & copy text from photos on-device",
                category = UtilityCategory.MEDIA,
                icon = Icons.Default.ImageSearch,
                accentRole = ToolAccentRole.TERTIARY,
                keywords = "ocr photo camera image text extract mlkit",
                badge = "ML Kit",
                onClick = onNavigateToImageToText
            ),
            UtilityToolItem(
                id = "editor_images",
                title = "Images to PDF",
                subtitle = "Zero-border photos to multi-page PDF",
                category = UtilityCategory.MEDIA,
                icon = Icons.Default.AddPhotoAlternate,
                accentRole = ToolAccentRole.SECONDARY,
                keywords = "jpg png photo image borderless pdf",
                onClick = {
                    viewModel.setMode(ConversionMode.IMAGE_TO_PDF)
                    onNavigateToEditor()
                }
            ),

            // DAILY TOOLS
            UtilityToolItem(
                id = "qr_scanner",
                title = "QR & Barcode Scanner",
                subtitle = "Scan live with camera or from gallery image",
                category = UtilityCategory.DAILY_TOOLS,
                icon = Icons.Default.QrCodeScanner,
                accentRole = ToolAccentRole.SUCCESS,
                keywords = "qr barcode scan camera url link wifi",
                onClick = onNavigateToQrScanner
            ),
            UtilityToolItem(
                id = "qr_generator",
                title = "QR Code Generator",
                subtitle = "Generate QR codes & save as PNG or PDF",
                category = UtilityCategory.DAILY_TOOLS,
                icon = Icons.Default.QrCode2,
                accentRole = ToolAccentRole.PRIMARY,
                keywords = "qr generator create png pdf share",
                onClick = { onNavigateToQrGenerator(null) }
            ),
            UtilityToolItem(
                id = "url_shortener",
                title = "URL Shortener",
                subtitle = "Shorten links via is.gd / v.gd with QR & history",
                category = UtilityCategory.DAILY_TOOLS,
                icon = Icons.Default.Link,
                accentRole = ToolAccentRole.WARNING,
                keywords = "url link shortener is.gd v.gd shorten share",
                badge = "Online",
                onClick = onNavigateToUrlShortener
            ),

            // PHONE TOOLS
            UtilityToolItem(
                id = "batch",
                title = "Batch File Utility",
                subtitle = "Convert or compress multiple files at once",
                category = UtilityCategory.PHONE_TOOLS,
                icon = Icons.Default.Layers,
                accentRole = ToolAccentRole.SECONDARY,
                keywords = "batch bulk queue multi compress convert",
                onClick = {
                    viewModel.setMode(ConversionMode.BATCH_CONVERT)
                    onNavigateToBatch()
                }
            ),
            UtilityToolItem(
                id = "history",
                title = "Files & History",
                subtitle = "Open, share, save & filter all completed tasks",
                category = UtilityCategory.PHONE_TOOLS,
                icon = Icons.Default.History,
                accentRole = ToolAccentRole.SUCCESS,
                keywords = "files history recent exports open share save filter",
                onClick = onNavigateToHistory
            ),
            UtilityToolItem(
                id = "sync_settings",
                title = "Backup & Export Folders",
                subtitle = "Manage WebDAV & local auto-export paths",
                category = UtilityCategory.PHONE_TOOLS,
                icon = Icons.Default.CloudSync,
                accentRole = ToolAccentRole.TERTIARY,
                keywords = "backup folder export sync webdav storage",
                onClick = { showSyncSettings = true }
            )
        )
    }

    val trimmedQuery = searchQuery.trim()

    val favoriteTools = remember(allTools, favoriteToolIds, trimmedQuery) {
        allTools.filter { tool ->
            favoriteToolIds.contains(tool.id) &&
                (trimmedQuery.isEmpty() ||
                    tool.title.contains(trimmedQuery, true) ||
                    tool.subtitle.contains(trimmedQuery, true) ||
                    tool.keywords.contains(trimmedQuery, true))
        }
    }

    val favoriteDocs = remember(historyDocs, trimmedQuery) {
        historyDocs.filter { doc ->
            doc.isFavorite && (trimmedQuery.isEmpty() ||
                doc.title.contains(trimmedQuery, true) ||
                doc.targetType.contains(trimmedQuery, true))
        }
    }

    val filteredToolsByCategory = remember(allTools, selectedCategory, trimmedQuery) {
        val cats = if (selectedCategory == UtilityCategory.ALL) {
            listOf(
                UtilityCategory.DOCUMENTS,
                UtilityCategory.MEDIA,
                UtilityCategory.DAILY_TOOLS,
                UtilityCategory.PHONE_TOOLS
            )
        } else {
            listOf(selectedCategory)
        }

        cats.mapNotNull { cat ->
            val tools = allTools.filter { tool ->
                tool.category == cat && (
                    trimmedQuery.isEmpty() ||
                        tool.title.contains(trimmedQuery, true) ||
                        tool.subtitle.contains(trimmedQuery, true) ||
                        tool.keywords.contains(trimmedQuery, true) ||
                        tool.category.label.contains(trimmedQuery, true)
                    )
            }
            if (tools.isEmpty()) null else cat to tools
        }
    }

    val recentDocs = remember(historyDocs, trimmedQuery) {
        val base = if (trimmedQuery.isEmpty()) {
            historyDocs
        } else {
            historyDocs.filter {
                it.title.contains(trimmedQuery, true) ||
                    it.targetType.contains(trimmedQuery, true) ||
                    it.originalType.contains(trimmedQuery, true)
            }
        }
        base.take(5)
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(38.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.PictureAsPdf,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onPrimary,
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "PDF Converter Pro",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "v${BuildConfig.VERSION_NAME} • On-Device Utility Suite",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                },
                actions = {
                    Box {
                        IconButton(
                            onClick = { showThemeMenu = true },
                            modifier = Modifier.testTag("theme_mode_menu_button")
                        ) {
                            Icon(
                                imageVector = when (themeMode) {
                                    ThemeMode.LIGHT -> Icons.Default.LightMode
                                    ThemeMode.DARK -> Icons.Default.DarkMode
                                    ThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                                },
                                contentDescription = "Theme: ${themeMode.label}"
                            )
                        }
                        DropdownMenu(
                            expanded = showThemeMenu,
                            onDismissRequest = { showThemeMenu = false }
                        ) {
                            ThemeMode.entries.forEach { mode ->
                                DropdownMenuItem(
                                    text = { Text("${mode.label} Theme") },
                                    leadingIcon = {
                                        Icon(
                                            imageVector = when (mode) {
                                                ThemeMode.LIGHT -> Icons.Default.LightMode
                                                ThemeMode.DARK -> Icons.Default.DarkMode
                                                ThemeMode.SYSTEM -> Icons.Default.BrightnessAuto
                                            },
                                            contentDescription = null
                                        )
                                    },
                                    trailingIcon = {
                                        if (themeMode == mode) {
                                            Icon(Icons.Default.Check, contentDescription = "Selected")
                                        }
                                    },
                                    onClick = {
                                        viewModel.setThemeMode(mode)
                                        showThemeMenu = false
                                    }
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = { showSyncSettings = true },
                        modifier = Modifier.testTag("sync_settings_top_icon")
                    ) {
                        Icon(Icons.Default.CloudSync, contentDescription = "Backup & Export Settings")
                    }
                    IconButton(
                        onClick = onNavigateToHistory,
                        modifier = Modifier.testTag("history_top_icon")
                    ) {
                        Icon(Icons.Default.History, contentDescription = "Files & History")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp),
            contentPadding = PaddingValues(top = 8.dp, bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // 1. SEARCH BAR
            item {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search tools, formats or recent files...") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Default.Clear, contentDescription = "Clear search")
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("home_search_input")
                )
            }

            // 2. CATEGORY CHIPS
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    UtilityCategory.entries.forEach { cat ->
                        val selected = selectedCategory == cat
                        FilterChip(
                            selected = selected,
                            onClick = { selectedCategory = cat },
                            label = {
                                Text(
                                    text = cat.label,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer
                            ),
                            modifier = Modifier.testTag("category_chip_${cat.name.lowercase()}")
                        )
                    }
                }
            }

            // 3. FAVORITES SECTION (Tools + Pinned Files)
            if (selectedCategory == UtilityCategory.ALL && (favoriteTools.isNotEmpty() || favoriteDocs.isNotEmpty())) {
                item {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Filled.Star,
                                    contentDescription = null,
                                    tint = MaterialTheme.extendedColors.warning,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = "Favorites",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                            Text(
                                text = "Tap ★ on any tool or file",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (favoriteTools.isNotEmpty()) {
                            LazyRow(
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                modifier = Modifier.testTag("favorite_tools_row")
                            ) {
                                items(favoriteTools, key = { "fav_${it.id}" }) { tool ->
                                    FavoriteToolPillCard(tool = tool)
                                }
                            }
                        }

                        if (favoriteDocs.isNotEmpty()) {
                            favoriteDocs.take(3).forEach { doc ->
                                RecentFileItem(
                                    doc = doc,
                                    onOpen = {
                                        if (doc.filePath.isNotBlank() && File(doc.filePath).exists()) {
                                            onNavigateToViewer(doc.filePath)
                                        } else if (!doc.textPayload.isNullOrBlank() && doc.textPayload.startsWith("http", true)) {
                                            FileActionsHelper.openUrlInBrowser(context, doc.textPayload)
                                        } else {
                                            onNavigateToHistory()
                                        }
                                    },
                                    onShare = {
                                        val f = if (doc.filePath.isNotBlank()) File(doc.filePath) else null
                                        if (f != null && f.exists()) {
                                            FileActionsHelper.shareFile(context, f).onFailure {
                                                scope.launch { snackbarHostState.showSnackbar(it.message ?: "Unable to share") }
                                            }
                                        } else if (!doc.textPayload.isNullOrBlank()) {
                                            FileActionsHelper.shareText(context, doc.textPayload, doc.title)
                                        } else {
                                            scope.launch { snackbarHostState.showSnackbar("File no longer exists on device") }
                                        }
                                    },
                                    onSave = {
                                        val f = if (doc.filePath.isNotBlank()) File(doc.filePath) else null
                                        if (f != null && f.exists()) {
                                            filePendingSave = f
                                            saveFileLauncher.launch(f.name)
                                        } else {
                                            scope.launch { snackbarHostState.showSnackbar("No saved file attached to this entry") }
                                        }
                                    },
                                    onToggleFavorite = { viewModel.toggleDocumentFavorite(doc) }
                                )
                            }
                        }
                    }
                }
            }

            // 4. QUICK DROP IMPORT (shown when not filtering out Documents/Media and search empty)
            if (trimmedQuery.isEmpty() && selectedCategory == UtilityCategory.ALL) {
                item {
                    DragDropBox(
                        onFilesPicked = { uris ->
                            viewModel.setImageUris(uris)
                            viewModel.setMode(ConversionMode.IMAGE_TO_PDF)
                            onNavigateToEditor()
                        },
                        onPdfPicked = { uri ->
                            viewModel.loadPdfForReorganizationFromUri(uri)
                            viewModel.setMode(ConversionMode.PDF_ORGANIZER)
                            onNavigateToReorganizer()
                        },
                        onAnyFilePicked = { uri ->
                            viewModel.inspectFileForHubFromUri(uri)
                            onNavigateToConversionHub()
                        }
                    )
                }
            }

            // 5. CATEGORIZED TOOLS
            if (filteredToolsByCategory.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Build,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "No matching tools found",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = "Try clearing your search or switching category filters.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                filteredToolsByCategory.forEach { (category, tools) ->
                    item(key = "header_${category.name}") {
                        Text(
                            text = category.label,
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }

                    items(tools.chunked(2), key = { row -> row.joinToString("_") { it.id } }) { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { tool ->
                                UtilityGridToolCard(
                                    tool = tool,
                                    isFavorite = favoriteToolIds.contains(tool.id),
                                    onToggleFavorite = { viewModel.toggleFavoriteTool(tool.id) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("tool_card_${tool.id}")
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                }
            }

            // 6. QUICK SAMPLE TEMPLATES
            if (trimmedQuery.isEmpty() && (selectedCategory == UtilityCategory.ALL || selectedCategory == UtilityCategory.DOCUMENTS)) {
                item {
                    Column {
                        Text(
                            text = "Quick Sample Templates",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            TemplateChip(
                                title = "Resume / CV",
                                icon = Icons.Default.Article,
                                onClick = {
                                    viewModel.loadSampleTemplate("Resume")
                                    viewModel.setMode(ConversionMode.TEXT_TO_PDF)
                                    onNavigateToEditor()
                                },
                                tag = "template_resume"
                            )
                            TemplateChip(
                                title = "Business Invoice",
                                icon = Icons.Default.Receipt,
                                onClick = {
                                    viewModel.loadSampleTemplate("Invoice")
                                    viewModel.setMode(ConversionMode.TEXT_TO_PDF)
                                    onNavigateToEditor()
                                },
                                tag = "template_invoice"
                            )
                            TemplateChip(
                                title = "Meeting Notes",
                                icon = Icons.Default.Description,
                                onClick = {
                                    viewModel.loadSampleTemplate("Notes")
                                    viewModel.setMode(ConversionMode.TEXT_TO_PDF)
                                    onNavigateToEditor()
                                },
                                tag = "template_notes"
                            )
                        }
                    }
                }
            }

            // 7. RECENT FILES
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (trimmedQuery.isEmpty()) "Recent Files" else "Matching Files",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface
                    )

                    if (historyDocs.isNotEmpty()) {
                        Text(
                            text = "View All (${historyDocs.size})",
                            style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .clickable { onNavigateToHistory() }
                                .padding(horizontal = 6.dp, vertical = 4.dp)
                                .testTag("view_all_history_text")
                        )
                    }
                }
            }

            if (recentDocs.isEmpty()) {
                item {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(38.dp)
                            )
                            Text(
                                text = if (trimmedQuery.isEmpty()) "No recent files yet" else "No matching recent files",
                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Scans, OCR exports, QR codes, and converted documents appear here with Open, Share & Save actions.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            } else {
                items(recentDocs, key = { "recent_${it.id}" }) { doc ->
                    RecentFileItem(
                        doc = doc,
                        onOpen = {
                            if (doc.filePath.isNotBlank() && File(doc.filePath).exists()) {
                                onNavigateToViewer(doc.filePath)
                            } else if (!doc.textPayload.isNullOrBlank() && doc.textPayload.startsWith("http", true)) {
                                FileActionsHelper.openUrlInBrowser(context, doc.textPayload)
                            } else {
                                onNavigateToHistory()
                            }
                        },
                        onShare = {
                            val f = if (doc.filePath.isNotBlank()) File(doc.filePath) else null
                            if (f != null && f.exists()) {
                                FileActionsHelper.shareFile(context, f).onFailure {
                                    scope.launch { snackbarHostState.showSnackbar(it.message ?: "Unable to share file") }
                                }
                            } else if (!doc.textPayload.isNullOrBlank()) {
                                FileActionsHelper.shareText(context, doc.textPayload, doc.title)
                            } else {
                                scope.launch { snackbarHostState.showSnackbar("File no longer exists on device") }
                            }
                        },
                        onSave = {
                            val f = if (doc.filePath.isNotBlank()) File(doc.filePath) else null
                            if (f != null && f.exists()) {
                                filePendingSave = f
                                saveFileLauncher.launch(f.name)
                            } else {
                                scope.launch { snackbarHostState.showSnackbar("No saved file attached to this entry") }
                            }
                        },
                        onToggleFavorite = { viewModel.toggleDocumentFavorite(doc) }
                    )
                }
            }
        }
    }

    if (showSyncSettings) {
        SyncSettingsBottomSheet(
            webDavConfig = webDavConfig,
            localSyncConfig = localSyncConfig,
            onSaveWebDav = { viewModel.updateWebDavConfig(it) },
            onSaveLocalSync = { viewModel.updateLocalSyncConfig(it) },
            onTestWebDav = { viewModel.testWebDavConnection(it) },
            onDismiss = { showSyncSettings = false }
        )
    }
}

@Composable
private fun resolveToolColors(role: ToolAccentRole): Pair<Color, Color> {
    val cs = MaterialTheme.colorScheme
    val ext = MaterialTheme.extendedColors
    return when (role) {
        ToolAccentRole.PRIMARY -> cs.primaryContainer to cs.onPrimaryContainer
        ToolAccentRole.SECONDARY -> cs.secondaryContainer to cs.onSecondaryContainer
        ToolAccentRole.TERTIARY -> cs.tertiaryContainer to cs.onTertiaryContainer
        ToolAccentRole.SUCCESS -> ext.successContainer to ext.onSuccessContainer
        ToolAccentRole.WARNING -> ext.warningContainer to ext.onWarningContainer
    }
}

@Composable
private fun FavoriteToolPillCard(tool: UtilityToolItem) {
    val (containerBg, containerFg) = resolveToolColors(tool.accentRole)
    Surface(
        modifier = Modifier
            .width(156.dp)
            .clip(RoundedCornerShape(18.dp))
            .clickable { tool.onClick() },
        color = containerBg.copy(alpha = 0.65f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(containerBg),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = tool.icon,
                    contentDescription = tool.title,
                    tint = containerFg,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.width(10.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = tool.title,
                    style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tool.category.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun UtilityGridToolCard(
    tool: UtilityToolItem,
    isFavorite: Boolean,
    onToggleFavorite: () -> Unit,
    modifier: Modifier = Modifier
) {
    val (containerBg, containerFg) = resolveToolColors(tool.accentRole)
    Surface(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .clickable { tool.onClick() },
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(20.dp),
        tonalElevation = 1.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(containerBg),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = tool.icon,
                        contentDescription = tool.title,
                        tint = containerFg,
                        modifier = Modifier.size(22.dp)
                    )
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (tool.badge != null) {
                        Surface(
                            color = containerBg.copy(alpha = 0.7f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = tool.badge,
                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                color = containerFg,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }

                    IconButton(
                        onClick = onToggleFavorite,
                        modifier = Modifier
                            .size(32.dp)
                            .testTag("fav_toggle_${tool.id}")
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                            contentDescription = if (isFavorite) "Remove from favorites" else "Add to favorites",
                            tint = if (isFavorite) MaterialTheme.extendedColors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = tool.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = tool.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
fun TemplateChip(
    title: String,
    icon: ImageVector,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        modifier = Modifier
            .clip(RoundedCornerShape(16.dp))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .testTag(tag),
        color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f),
        shape = RoundedCornerShape(16.dp)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
fun RecentFileItem(
    doc: ConvertedDocument,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onToggleFavorite: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable { onOpen() },
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        shape = RoundedCornerShape(18.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Text(
                        text = doc.targetType.take(4),
                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = doc.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${doc.originalType} → ${doc.targetType} • ${doc.fileSizeFormatted}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onToggleFavorite,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = if (doc.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                    contentDescription = if (doc.isFavorite) "Unfavorite file" else "Favorite file",
                    tint = if (doc.isFavorite) MaterialTheme.extendedColors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onOpen,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.FolderOpen,
                    contentDescription = "Open file",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onShare,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Share,
                    contentDescription = "Share file",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }

            IconButton(
                onClick = onSave,
                modifier = Modifier.size(36.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Save,
                    contentDescription = "Save file copy",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}
