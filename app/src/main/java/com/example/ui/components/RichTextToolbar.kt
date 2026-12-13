package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.FormatAlignLeft
import androidx.compose.material.icons.automirrored.filled.FormatAlignRight
import androidx.compose.material.icons.automirrored.filled.FormatListBulleted
import androidx.compose.material.icons.automirrored.filled.Redo
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.FindReplace
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.FormatAlignJustify
import androidx.compose.material.icons.filled.FormatBold
import androidx.compose.material.icons.filled.FormatColorFill
import androidx.compose.material.icons.filled.FormatColorText
import androidx.compose.material.icons.filled.FormatItalic
import androidx.compose.material.icons.filled.FormatListNumbered
import androidx.compose.material.icons.filled.FormatStrikethrough
import androidx.compose.material.icons.filled.FormatUnderlined
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.util.ActiveTypingStyle
import com.example.util.HeadingLevel
import com.example.util.ListStyle
import com.example.util.RichAlignment

data class EditorInkSwatch(val label: String, val argb: Int?)

val editorTextSwatches = listOf(
    EditorInkSwatch("Default", null),
    EditorInkSwatch("Ink Black", 0xFF111827.toInt()),
    EditorInkSwatch("Blue", 0xFF1D4ED8.toInt()),
    EditorInkSwatch("Red", 0xFFDC2626.toInt()),
    EditorInkSwatch("Green", 0xFF15803D.toInt()),
    EditorInkSwatch("Purple", 0xFF7E22CE.toInt())
)

val editorHighlightSwatches = listOf(
    EditorInkSwatch("None", null),
    EditorInkSwatch("Yellow", 0xFFFEF08A.toInt()),
    EditorInkSwatch("Mint", 0xFFBBF7D0.toInt()),
    EditorInkSwatch("Sky", 0xFFBAE6FD.toInt()),
    EditorInkSwatch("Pink", 0xFFFBCFE8.toInt())
)

@Composable
fun RichTextToolbar(
    activeStyle: ActiveTypingStyle,
    currentHeading: HeadingLevel,
    currentAlignment: RichAlignment,
    canUndo: Boolean,
    canRedo: Boolean,
    showFindReplace: Boolean,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onToggleFindReplace: () -> Unit,
    onToggleBold: () -> Unit,
    onToggleItalic: () -> Unit,
    onToggleUnderline: () -> Unit,
    onToggleStrikethrough: () -> Unit,
    onSelectHeading: (HeadingLevel) -> Unit,
    onSelectAlignment: (RichAlignment) -> Unit,
    onToggleList: (ListStyle) -> Unit,
    onSelectFontFamily: (String) -> Unit,
    onSelectFontSize: (Float) -> Unit,
    onSelectTextColor: (Int?) -> Unit,
    onSelectHighlightColor: (Int?) -> Unit
) {
    var showHeadingMenu by remember { mutableStateOf(false) }
    var showFontMenu by remember { mutableStateOf(false) }
    var showSizeMenu by remember { mutableStateOf(false) }
    var showTextColorMenu by remember { mutableStateOf(false) }
    var showHighlightMenu by remember { mutableStateOf(false) }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            ToolbarIconToggle(
                icon = Icons.AutoMirrored.Filled.Undo,
                description = "Undo",
                selected = false,
                enabled = canUndo,
                tag = "editor_undo_button",
                onClick = onUndo
            )
            ToolbarIconToggle(
                icon = Icons.AutoMirrored.Filled.Redo,
                description = "Redo",
                selected = false,
                enabled = canRedo,
                tag = "editor_redo_button",
                onClick = onRedo
            )
            ToolbarIconToggle(
                icon = Icons.Default.FindReplace,
                description = "Find and Replace",
                selected = showFindReplace,
                tag = "editor_find_replace_toggle",
                onClick = onToggleFindReplace
            )

            ToolbarDivider()

            // Heading Selector
            Box {
                FilterChip(
                    selected = currentHeading != HeadingLevel.BODY,
                    onClick = { showHeadingMenu = true },
                    label = { Text(currentHeading.label, fontWeight = FontWeight.Bold) },
                    modifier = Modifier.testTag("editor_heading_chip")
                )
                DropdownMenu(
                    expanded = showHeadingMenu,
                    onDismissRequest = { showHeadingMenu = false }
                ) {
                    HeadingLevel.entries.forEach { lvl ->
                        DropdownMenuItem(
                            text = { Text(lvl.label, fontWeight = if (lvl == currentHeading) FontWeight.Bold else FontWeight.Normal) },
                            onClick = {
                                showHeadingMenu = false
                                onSelectHeading(lvl)
                            }
                        )
                    }
                }
            }

            ToolbarDivider()

            ToolbarIconToggle(
                icon = Icons.Default.FormatBold,
                description = "Bold",
                selected = activeStyle.bold,
                tag = "editor_bold_button",
                onClick = onToggleBold
            )
            ToolbarIconToggle(
                icon = Icons.Default.FormatItalic,
                description = "Italic",
                selected = activeStyle.italic,
                tag = "editor_italic_button",
                onClick = onToggleItalic
            )
            ToolbarIconToggle(
                icon = Icons.Default.FormatUnderlined,
                description = "Underline",
                selected = activeStyle.underline,
                tag = "editor_underline_button",
                onClick = onToggleUnderline
            )
            ToolbarIconToggle(
                icon = Icons.Default.FormatStrikethrough,
                description = "Strikethrough",
                selected = activeStyle.strikethrough,
                tag = "editor_strike_button",
                onClick = onToggleStrikethrough
            )

            ToolbarDivider()

            // Font family
            Box {
                FilterChip(
                    selected = activeStyle.fontFamily != null,
                    onClick = { showFontMenu = true },
                    label = { Text(activeStyle.fontFamily ?: "Sans") },
                    modifier = Modifier.testTag("editor_font_family_chip")
                )
                DropdownMenu(
                    expanded = showFontMenu,
                    onDismissRequest = { showFontMenu = false }
                ) {
                    listOf("SansSerif", "Serif", "Monospace").forEach { fam ->
                        DropdownMenuItem(
                            text = { Text(fam) },
                            onClick = {
                                showFontMenu = false
                                onSelectFontFamily(fam)
                            }
                        )
                    }
                }
            }

            // Font size
            Box {
                FilterChip(
                    selected = activeStyle.fontSizePt != null,
                    onClick = { showSizeMenu = true },
                    label = { Text("${activeStyle.fontSizePt?.toInt() ?: 14}pt") },
                    modifier = Modifier.testTag("editor_font_size_chip")
                )
                DropdownMenu(
                    expanded = showSizeMenu,
                    onDismissRequest = { showSizeMenu = false }
                ) {
                    listOf(10f, 12f, 14f, 16f, 18f, 22f, 26f, 32f).forEach { sz ->
                        DropdownMenuItem(
                            text = { Text("${sz.toInt()} pt") },
                            onClick = {
                                showSizeMenu = false
                                onSelectFontSize(sz)
                            }
                        )
                    }
                }
            }

            // Text Color
            Box {
                ToolbarIconToggle(
                    icon = Icons.Default.FormatColorText,
                    description = "Text Color",
                    selected = activeStyle.textColorArgb != null,
                    tintOverride = activeStyle.textColorArgb?.let { Color(it) },
                    tag = "editor_text_color_button",
                    onClick = { showTextColorMenu = true }
                )
                DropdownMenu(
                    expanded = showTextColorMenu,
                    onDismissRequest = { showTextColorMenu = false }
                ) {
                    editorTextSwatches.forEach { swatch ->
                        DropdownMenuItem(
                            text = { Text(swatch.label) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(
                                            swatch.argb?.let { Color(it) } ?: MaterialTheme.colorScheme.onSurface
                                        )
                                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                )
                            },
                            onClick = {
                                showTextColorMenu = false
                                onSelectTextColor(swatch.argb)
                            }
                        )
                    }
                }
            }

            // Highlight Color
            Box {
                ToolbarIconToggle(
                    icon = Icons.Default.FormatColorFill,
                    description = "Highlight Color",
                    selected = activeStyle.highlightColorArgb != null,
                    tag = "editor_highlight_color_button",
                    onClick = { showHighlightMenu = true }
                )
                DropdownMenu(
                    expanded = showHighlightMenu,
                    onDismissRequest = { showHighlightMenu = false }
                ) {
                    editorHighlightSwatches.forEach { swatch ->
                        DropdownMenuItem(
                            text = { Text(swatch.label) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(18.dp)
                                        .clip(CircleShape)
                                        .background(
                                            swatch.argb?.let { Color(it) } ?: MaterialTheme.colorScheme.surface
                                        )
                                        .border(1.dp, MaterialTheme.colorScheme.outline, CircleShape)
                                )
                            },
                            onClick = {
                                showHighlightMenu = false
                                onSelectHighlightColor(swatch.argb)
                            }
                        )
                    }
                }
            }

            ToolbarDivider()

            ToolbarIconToggle(
                icon = Icons.AutoMirrored.Filled.FormatListBulleted,
                description = "Bullet List",
                selected = false,
                tag = "editor_bullet_list_button",
                onClick = { onToggleList(ListStyle.BULLET) }
            )
            ToolbarIconToggle(
                icon = Icons.Default.FormatListNumbered,
                description = "Numbered List",
                selected = false,
                tag = "editor_numbered_list_button",
                onClick = { onToggleList(ListStyle.NUMBERED) }
            )

            ToolbarDivider()

            ToolbarIconToggle(
                icon = Icons.AutoMirrored.Filled.FormatAlignLeft,
                description = "Align Left",
                selected = currentAlignment == RichAlignment.LEFT,
                tag = "editor_align_left_button",
                onClick = { onSelectAlignment(RichAlignment.LEFT) }
            )
            ToolbarIconToggle(
                icon = Icons.Default.FormatAlignCenter,
                description = "Align Center",
                selected = currentAlignment == RichAlignment.CENTER,
                tag = "editor_align_center_button",
                onClick = { onSelectAlignment(RichAlignment.CENTER) }
            )
            ToolbarIconToggle(
                icon = Icons.AutoMirrored.Filled.FormatAlignRight,
                description = "Align Right",
                selected = currentAlignment == RichAlignment.RIGHT,
                tag = "editor_align_right_button",
                onClick = { onSelectAlignment(RichAlignment.RIGHT) }
            )
            ToolbarIconToggle(
                icon = Icons.Default.FormatAlignJustify,
                description = "Justify",
                selected = currentAlignment == RichAlignment.JUSTIFY,
                tag = "editor_align_justify_button",
                onClick = { onSelectAlignment(RichAlignment.JUSTIFY) }
            )
        }
    }
}

@Composable
private fun ToolbarIconToggle(
    icon: ImageVector,
    description: String,
    selected: Boolean,
    enabled: Boolean = true,
    tintOverride: Color? = null,
    tag: String,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .testTag(tag),
        shape = RoundedCornerShape(8.dp),
        color = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = description,
                modifier = Modifier.size(20.dp),
                tint = when {
                    !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.35f)
                    tintOverride != null -> tintOverride
                    selected -> MaterialTheme.colorScheme.onPrimaryContainer
                    else -> MaterialTheme.colorScheme.onSurface
                }
            )
        }
    }
}

@Composable
private fun ToolbarDivider() {
    Box(
        modifier = Modifier
            .padding(horizontal = 4.dp)
            .width(1.dp)
            .height(22.dp)
            .background(MaterialTheme.colorScheme.outlineVariant)
    )
}

@Composable
fun FindReplaceBar(
    findQuery: String,
    replaceQuery: String,
    matchCount: Int,
    activeMatchIndex: Int,
    onFindQueryChange: (String) -> Unit,
    onReplaceQueryChange: (String) -> Unit,
    onPrevMatch: () -> Unit,
    onNextMatch: () -> Unit,
    onReplaceOne: () -> Unit,
    onReplaceAll: () -> Unit,
    onClose: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                OutlinedTextField(
                    value = findQuery,
                    onValueChange = onFindQueryChange,
                    label = { Text("Find") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("find_query_input")
                )
                Text(
                    text = if (matchCount == 0) "0/0" else "${activeMatchIndex + 1}/$matchCount",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                IconButton(onClick = onPrevMatch, enabled = matchCount > 0) {
                    Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous match")
                }
                IconButton(onClick = onNextMatch, enabled = matchCount > 0) {
                    Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next match")
                }
                IconButton(onClick = onClose) {
                    Icon(Icons.Default.Close, contentDescription = "Close find and replace")
                }
            }

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = replaceQuery,
                    onValueChange = onReplaceQueryChange,
                    label = { Text("Replace with") },
                    singleLine = true,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("replace_query_input")
                )
                OutlinedButton(
                    onClick = onReplaceOne,
                    enabled = matchCount > 0,
                    modifier = Modifier.testTag("replace_one_button")
                ) {
                    Text("Replace")
                }
                Button(
                    onClick = onReplaceAll,
                    enabled = matchCount > 0,
                    modifier = Modifier.testTag("replace_all_button")
                ) {
                    Text("All")
                }
            }
        }
    }
}
