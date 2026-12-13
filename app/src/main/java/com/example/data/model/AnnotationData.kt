package com.example.data.model

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color

data class DrawPoint(
    val offset: Offset,
    val isStart: Boolean = false
)

data class DrawingPath(
    val points: List<Offset>,
    val color: Color = Color.Red,
    val strokeWidth: Float = 5f,
    val isHighlighter: Boolean = false
)

data class TextStamp(
    val id: String = java.util.UUID.randomUUID().toString(),
    val text: String,
    val xRatio: Float, // 0.0 to 1.0 on page
    val yRatio: Float, // 0.0 to 1.0 on page
    val color: Color = Color.Red,
    val isSignature: Boolean = false,
    val fontSize: Float = 16f,
    val backgroundColor: Color? = null, // e.g. White to mask existing text
    val isBold: Boolean = false
)

data class RedactionRect(
    val id: String = java.util.UUID.randomUUID().toString(),
    val leftRatio: Float,
    val topRatio: Float,
    val rightRatio: Float,
    val bottomRatio: Float,
    val isBlackout: Boolean = true // true = black, false = whiteout
)

data class PageAnnotations(
    val pageIndex: Int,
    val paths: List<DrawingPath> = emptyList(),
    val stamps: List<TextStamp> = emptyList(),
    val redactions: List<RedactionRect> = emptyList()
)
