package com.example.ui.screens

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.MergeType
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DocumentScanner
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.TextSnippet
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.ConvertedDocument
import com.example.data.model.HistoryTaskType
import com.example.ui.theme.extendedColors
import com.example.util.FileActionsHelper
import com.example.viewmodel.PdfViewModel
import kotlinx.coroutines.launch
import java.io.File
import java.nio.charset.StandardCharsets
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    viewModel: PdfViewModel,
    onBack: () -> Unit,
    onNavigateToViewer: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler { onBack() }

    val documents by viewModel.historyDocuments.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    var searchQuery by remember { mutableStateOf("") }
    var selectedTaskFilter by remember { mutableStateOf(HistoryTaskType.ALL) }
    var showClearDialog by remember { mutableStateOf(false) }
    var docPendingSave by remember { mutableStateOf<ConvertedDocument?>(null) }
    var textPreviewDoc by remember { mutableStateOf<ConvertedDocument?>(null) }

    val saveAsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("*/*")
    ) { destUri ->
        val pending = docPendingSave
        docPendingSave = null
        if (destUri != null && pending != null) {
            val file = pending.filePath.takeIf { it.isNotBlank() }?.let { File(it) }
            if (file != null && file.exists()) {
                FileActionsHelper.saveFileToDestinationUri(context, file, destUri)
                    .onSuccess { scope.launch { snackbarHostState.showSnackbar("Saved ${file.name}") } }
                    .onFailure { scope.launch { snackbarHostState.showSnackbar(it.message ?: "Failed to save file") } }
            } else if (pending.textPayload.isNotBlank()) {
                try {
                    context.contentResolver.openOutputStream(destUri)?.use { out ->
                        out.write(pending.textPayload.toByteArray(StandardCharsets.UTF_8))
                    }
                    scope.launch { snackbarHostState.showSnackbar("Saved ${pending.title}.txt") }
                } catch (e: Exception) {
                    scope.launch { snackbarHostState.showSnackbar(e.message ?: "Failed to save text") }
                }
            } else {
                scope.launch { snackbarHostState.showSnackbar("File no longer exists on device") }
            }
        }
    }

    val filteredDocs = remember(documents, searchQuery, selectedTaskFilter) {
        documents.filter { doc ->
            val matchesFilter = selectedTaskFilter == HistoryTaskType.ALL ||
                HistoryTaskType.fromId(doc.taskType) == selectedTaskFilter
            val matchesQuery = searchQuery.isBlank() ||
                doc.title.contains(searchQuery, ignoreCase = true) ||
                doc.resultSummary.contains(searchQuery, ignoreCase = true) ||
                doc.textPayload.contains(searchQuery, ignoreCase = true)
            matchesFilter && matchesQuery
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Activity History",
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold)
                    )
                },
                navigationIcon = {
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier.testTag("history_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (documents.isNotEmpty()) {
                        IconButton(
                            onClick = { showClearDialog = true },
                            modifier = Modifier.testTag("clear_history_button")
                        ) {
                            Icon(
                                Icons.Default.DeleteSweep,
                                contentDescription = "Clear History",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface
                )
            )
        }
    ) { innerPadding ->
        Column(
            modifier = modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 16.dp)
        ) {
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Search tasks, files, or links...") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("search_history_input"),
                shape = RoundedCornerShape(12.dp)
            )

            Spacer(modifier = Modifier.height(10.dp))

            // Task Type Filter Chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HistoryTaskType.entries.forEach { taskFilter ->
                    FilterChip(
                        selected = selectedTaskFilter == taskFilter,
                        onClick = { selectedTaskFilter = taskFilter },
                        label = { Text(taskFilter.label) },
                        modifier = Modifier.testTag("history_filter_${taskFilter.id.lowercase()}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            if (filteredDocs.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Description,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(56.dp)
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        text = if (documents.isEmpty()) "No Activity Yet" else "No matching items",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Conversions, scans, OCR, QR codes, short links, compressions, merges, and edits appear here.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 24.dp)
                ) {
                    items(filteredDocs, key = { it.id }) { doc ->
                        HistoryCard(
                            doc = doc,
                            onOpen = {
                                val file = doc.filePath.takeIf { it.isNotBlank() }?.let { File(it) }
                                if (file != null && file.exists()) {
                                    onNavigateToViewer(file.absolutePath)
                                } else if (HistoryTaskType.fromId(doc.taskType) == HistoryTaskType.SHORT_LINK &&
                                    doc.textPayload.isNotBlank()
                                ) {
                                    val url = doc.textPayload.lineSequence().firstOrNull().orEmpty()
                                    FileActionsHelper.openUrlInBrowser(context, url).onFailure {
                                        textPreviewDoc = doc
                                    }
                                } else if (doc.textPayload.isNotBlank()) {
                                    textPreviewDoc = doc
                                } else {
                                    scope.launch { snackbarHostState.showSnackbar("File no longer exists on device") }
                                }
                            },
                            onShare = {
                                val file = doc.filePath.takeIf { it.isNotBlank() }?.let { File(it) }
                                if (file != null && file.exists()) {
                                    FileActionsHelper.shareFile(context, file).onFailure { err ->
                                        scope.launch { snackbarHostState.showSnackbar(err.message ?: "Unable to share file") }
                                    }
                                } else if (doc.textPayload.isNotBlank()) {
                                    FileActionsHelper.shareText(context, doc.textPayload, doc.title)
                                } else {
                                    scope.launch { snackbarHostState.showSnackbar("File no longer exists on device") }
                                }
                            },
                            onSave = {
                                val file = doc.filePath.takeIf { it.isNotBlank() }?.let { File(it) }
                                if ((file != null && file.exists()) || doc.textPayload.isNotBlank()) {
                                    docPendingSave = doc
                                    val suggestedName = file?.name ?: "${doc.title.replace(" ", "_")}.txt"
                                    saveAsLauncher.launch(suggestedName)
                                } else {
                                    scope.launch { snackbarHostState.showSnackbar("File no longer exists on device") }
                                }
                            },
                            onToggleFavorite = { viewModel.toggleDocumentFavorite(doc) },
                            onDelete = { viewModel.deleteDocument(doc.id) }
                        )
                    }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Clear All History?") },
            text = { Text("This will remove all task records from history.") },
            confirmButton = {
                TextButton(
                    onClick = {
                        viewModel.clearHistory()
                        showClearDialog = false
                    },
                    modifier = Modifier.testTag("confirm_clear_history_button")
                ) {
                    Text("Clear", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    textPreviewDoc?.let { preview ->
        AlertDialog(
            onDismissRequest = { textPreviewDoc = null },
            title = { Text(preview.title) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = HistoryTaskType.fromId(preview.taskType).label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = preview.textPayload.ifBlank { preview.resultSummary },
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        FileActionsHelper.shareText(context, preview.textPayload, preview.title)
                        Toast.makeText(context, "Sharing content", Toast.LENGTH_SHORT).show()
                        textPreviewDoc = null
                    }
                ) {
                    Text("Share")
                }
            },
            dismissButton = {
                TextButton(onClick = { textPreviewDoc = null }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
fun HistoryCard(
    doc: ConvertedDocument,
    onOpen: () -> Unit,
    onShare: () -> Unit,
    onSave: () -> Unit,
    onToggleFavorite: () -> Unit,
    onDelete: () -> Unit
) {
    val extColors = MaterialTheme.extendedColors
    val taskEnum = remember(doc.taskType) { HistoryTaskType.fromId(doc.taskType) }
    val dateString = remember(doc.timestamp) {
        SimpleDateFormat("MMM dd, yyyy • HH:mm", Locale.getDefault()).format(Date(doc.timestamp))
    }

    val iconVector: ImageVector = when (taskEnum) {
        HistoryTaskType.CONVERSION -> Icons.Default.SwapHoriz
        HistoryTaskType.SCAN -> Icons.Default.DocumentScanner
        HistoryTaskType.OCR -> Icons.Default.TextSnippet
        HistoryTaskType.QR_SCAN -> Icons.Default.QrCodeScanner
        HistoryTaskType.QR_CREATE -> Icons.Default.QrCode2
        HistoryTaskType.SHORT_LINK -> Icons.Default.Link
        HistoryTaskType.COMPRESS -> Icons.Default.Compress
        HistoryTaskType.MERGE -> Icons.AutoMirrored.Filled.MergeType
        HistoryTaskType.EDIT, HistoryTaskType.ALL -> Icons.Default.EditNote
    }

    val summaryLine = doc.resultSummary.ifBlank {
        "${doc.originalType} → ${doc.targetType} • ${doc.pageCount} page(s) • ${doc.fileSizeFormatted}"
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onOpen)
            .testTag("history_item_${doc.id}"),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.size(44.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = iconVector,
                            contentDescription = taskEnum.label,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = taskEnum.label,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Text(
                            text = dateString,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = doc.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = summaryLine,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onToggleFavorite,
                    modifier = Modifier.size(36.dp)
                ) {
                    Icon(
                        imageVector = if (doc.isFavorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                        contentDescription = if (doc.isFavorite) "Remove favorite" else "Favorite",
                        tint = if (doc.isFavorite) extColors.warning else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onOpen,
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("view_doc_button_${doc.id}")
                ) {
                    Icon(
                        Icons.Default.Visibility,
                        contentDescription = "Open",
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onShare,
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("share_doc_button_${doc.id}")
                ) {
                    Icon(
                        Icons.Default.Share,
                        contentDescription = "Share",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onSave,
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("save_doc_button_${doc.id}")
                ) {
                    Icon(
                        Icons.Default.Save,
                        contentDescription = "Save",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(19.dp)
                    )
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier
                        .size(38.dp)
                        .testTag("delete_doc_button_${doc.id}")
                ) {
                    Icon(
                        Icons.Default.Delete,
                        contentDescription = "Delete",
                        tint = MaterialTheme.colorScheme.error,
                        modifier = Modifier.size(19.dp)
                    )
                }
            }
        }
    }
}
