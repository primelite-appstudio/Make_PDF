package com.example.ui.components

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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.FormatAlignCenter
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Landscape
import androidx.compose.material.icons.filled.Layers
import androidx.compose.material.icons.filled.Opacity
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Portrait
import androidx.compose.material.icons.filled.Title
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.PageFormatOptions

@Composable
fun FormatToolbar(
    options: PageFormatOptions,
    onOptionsChange: (PageFormatOptions) -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier
            .fillMaxWidth()
            .testTag("format_toolbar_card"),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surface
        ),
        shape = RoundedCornerShape(16.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text(
                text = "Document Formatting & Page Styling",
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = MaterialTheme.colorScheme.onSurface
            )

            // 1. PAPER STYLE & BACKGROUND
            Column {
                Text(
                    text = "Paper Style & Color Theme",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))

                val paperStyles = listOf(
                    Triple("White", "#FFFFFF", "#0F172A"),
                    Triple("Ruled Lines", "#FFFFFF", "#0F172A"),
                    Triple("Graph Grid", "#FFFFFF", "#0F172A"),
                    Triple("Ivory Cream", "#FDFBF7", "#1E293B"),
                    Triple("Parchment", "#F5E6CA", "#292524"),
                    Triple("Legal Yellow", "#FEF9C3", "#451A03"),
                    Triple("Slate", "#F1F5F9", "#0F172A"),
                    Triple("Midnight Dark", "#0F172A", "#F8FAFC")
                )

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    paperStyles.forEach { (name, hex, textHex) ->
                        val isSelected = options.paperStyle == name || (options.paperStyle == "White" && options.paperColorHex == hex && name == "White")
                        Surface(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .border(
                                    width = if (isSelected) 2.dp else 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                    shape = RoundedCornerShape(8.dp)
                                )
                                .clickable {
                                    onOptionsChange(
                                        options.copy(
                                            paperStyle = name,
                                            paperColorHex = hex,
                                            textColorHex = textHex
                                        )
                                    )
                                }
                                .testTag("paper_style_$name"),
                            color = try { Color(android.graphics.Color.parseColor(hex)) } catch (e: Exception) { MaterialTheme.colorScheme.surface }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                val swatchTextColor = try { Color(android.graphics.Color.parseColor(textHex)) } catch (e: Exception) { MaterialTheme.colorScheme.onSurface }
                                Box(
                                    modifier = Modifier
                                        .size(12.dp)
                                        .clip(CircleShape)
                                        .background(swatchTextColor)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = name,
                                    fontSize = 12.sp,
                                    color = swatchTextColor,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // 2. PAGE SIZE & ORIENTATION
            Column {
                Text(
                    text = "Page Size & Orientation",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(
                        modifier = Modifier
                            .weight(1f)
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf("A4", "US Letter", "US Legal", "A3", "A5").forEach { sizeName ->
                            FilterChip(
                                selected = options.pageSizeName == sizeName,
                                onClick = { onOptionsChange(options.copy(pageSizeName = sizeName)) },
                                label = { Text(sizeName) },
                                modifier = Modifier.testTag("page_size_$sizeName")
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(8.dp))

                    IconButton(
                        onClick = { onOptionsChange(options.copy(isLandscape = !options.isLandscape)) },
                        modifier = Modifier.testTag("orientation_toggle_button")
                    ) {
                        Icon(
                            imageVector = if (options.isLandscape) Icons.Default.Landscape else Icons.Default.Portrait,
                            contentDescription = if (options.isLandscape) "Landscape Mode" else "Portrait Mode",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(28.dp)
                        )
                    }
                }
            }

            // 3. FONT FAMILY & TYPOGRAPHY
            Column {
                Text(
                    text = "Font Family & Margins",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("SansSerif", "Serif", "Monospace").forEach { family ->
                        FilterChip(
                            selected = options.fontFamily == family,
                            onClick = { onOptionsChange(options.copy(fontFamily = family)) },
                            label = { Text(family) },
                            modifier = Modifier.testTag("font_chip_$family")
                        )
                    }
                }
            }

            // Font Size & Text Alignment
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Font Size: ${options.fontSize.toInt()} pt",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Slider(
                        value = options.fontSize,
                        onValueChange = { onOptionsChange(options.copy(fontSize = it)) },
                        valueRange = 10f..28f,
                        steps = 18,
                        modifier = Modifier.testTag("font_size_slider")
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Row(
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = { onOptionsChange(options.copy(textAlignment = "Left")) },
                        modifier = Modifier.testTag("align_left_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.FormatAlignLeft,
                            contentDescription = "Left Align",
                            tint = if (options.textAlignment == "Left") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = { onOptionsChange(options.copy(textAlignment = "Center")) },
                        modifier = Modifier.testTag("align_center_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.FormatAlignCenter,
                            contentDescription = "Center Align",
                            tint = if (options.textAlignment == "Center") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    IconButton(
                        onClick = { onOptionsChange(options.copy(textAlignment = "Right")) },
                        modifier = Modifier.testTag("align_right_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.FormatAlignRight,
                            contentDescription = "Right Align",
                            tint = if (options.textAlignment == "Right") MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Margins & Line Spacing
            Column {
                Text(
                    text = "Page Margins & Line Height",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(6.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf(
                        Pair(0, "Borderless (0pt)"),
                        Pair(18, "Narrow (18pt)"),
                        Pair(36, "Standard (36pt)"),
                        Pair(54, "Wide (54pt)")
                    ).forEach { (marginVal, label) ->
                        FilterChip(
                            selected = options.marginPt == marginVal,
                            onClick = { onOptionsChange(options.copy(marginPt = marginVal)) },
                            label = { Text(label, fontSize = 11.sp) }
                        )
                    }
                }
            }

            // 4. WATERMARK SETTINGS (EXPANDED PER USER BRIEF)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Watermark Customization",
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.primary
                )

                // Watermark Text Input
                OutlinedTextField(
                    value = options.watermarkText,
                    onValueChange = { onOptionsChange(options.copy(watermarkText = it)) },
                    label = { Text("Watermark Text (e.g. CONFIDENTIAL, DRAFT, SAMPLE)") },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("watermark_text_input"),
                    leadingIcon = {
                        Icon(Icons.Default.Title, contentDescription = null)
                    }
                )

                if (options.watermarkText.isNotBlank()) {
                    // Spread Out on every part of the page (Tiled Multi-Watermarks)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Spread Out Across Entire Page",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold)
                            )
                            Text(
                                text = if (options.watermarkTiled) "Repeated multi-watermarks pattern" else "Single center watermark",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = options.watermarkTiled,
                            onCheckedChange = { onOptionsChange(options.copy(watermarkTiled = it)) },
                            modifier = Modifier.testTag("watermark_tiled_switch")
                        )
                    }

                    // Watermark Font Size Slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Watermark Font Size: ${options.watermarkFontSize.toInt()} pt",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                listOf(Pair(28f, "Small"), Pair(48f, "Medium"), Pair(72f, "Large"), Pair(96f, "Huge")).forEach { (size, label) ->
                                    Text(
                                        text = label,
                                        fontSize = 10.sp,
                                        fontWeight = if (options.watermarkFontSize == size) FontWeight.Bold else FontWeight.Normal,
                                        color = if (options.watermarkFontSize == size) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(4.dp))
                                            .clickable { onOptionsChange(options.copy(watermarkFontSize = size)) }
                                            .padding(horizontal = 4.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                        Slider(
                            value = options.watermarkFontSize,
                            onValueChange = { onOptionsChange(options.copy(watermarkFontSize = it)) },
                            valueRange = 20f..100f,
                            steps = 16,
                            modifier = Modifier.testTag("watermark_font_size_slider")
                        )
                    }

                    // Watermark Transparency / Opacity Slider
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Transparency: ${(options.watermarkOpacity * 100).toInt()}% Opacity",
                                style = MaterialTheme.typography.bodySmall
                            )
                            Icon(
                                imageVector = Icons.Default.Opacity,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = options.watermarkOpacity,
                            onValueChange = { onOptionsChange(options.copy(watermarkOpacity = it)) },
                            valueRange = 0.05f..0.85f,
                            steps = 15,
                            modifier = Modifier.testTag("watermark_opacity_slider")
                        )
                    }

                    // Watermark Colors Palette
                    Column {
                        Text(
                            text = "Watermark Color",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(4.dp))

                        val watermarkColors = listOf(
                            Pair("#EF4444", "Red"),
                            Pair("#DC2626", "Crimson"),
                            Pair("#64748B", "Slate"),
                            Pair("#1E293B", "Charcoal"),
                            Pair("#2563EB", "Blue"),
                            Pair("#059669", "Emerald"),
                            Pair("#D97706", "Amber"),
                            Pair("#7C3AED", "Purple")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            watermarkColors.forEach { (colorHex, colorName) ->
                                val isSelected = options.watermarkColorHex.equals(colorHex, ignoreCase = true)
                                val color = try { Color(android.graphics.Color.parseColor(colorHex)) } catch (e: Exception) { MaterialTheme.colorScheme.error }
                                Box(
                                    modifier = Modifier
                                        .size(32.dp)
                                        .clip(CircleShape)
                                        .background(color)
                                        .border(
                                            width = if (isSelected) 3.dp else 1.dp,
                                            color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                                            shape = CircleShape
                                        )
                                        .clickable {
                                            onOptionsChange(options.copy(watermarkColorHex = colorHex))
                                        }
                                        .testTag("watermark_color_$colorName"),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Default.Check,
                                            contentDescription = colorName,
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(16.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. HEADER & FOOTER TEMPLATES
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Header & Footer Options",
                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                OutlinedTextField(
                    value = options.headerText,
                    onValueChange = { onOptionsChange(options.copy(headerText = it)) },
                    label = { Text("Header Text (Top of page)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = options.footerText,
                    onValueChange = { onOptionsChange(options.copy(footerText = it)) },
                    label = { Text("Footer Template ({page} and {total} supported)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        }
    }
}
