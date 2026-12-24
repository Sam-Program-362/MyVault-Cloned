package com.myvault.app.ui.editor.markdown

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BrokenImage
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.SubcomposeAsyncImage
import com.myvault.app.data.MediaFiles
import kotlinx.coroutines.delay

private const val INLINE_CODE_TAG = "INLINE_CODE"

data class MarkdownThemeColors(
    val foreground: Color,
    val muted: Color,
    val accent: Color,
    val line: Color,
    val codeSurface: Color,
    val codeHeader: Color,
    val codeBorder: Color,
    val inlineCodeBg: Color,
    val inlineCodeBorder: Color,
    val inlineCodeFg: Color,
    val copiedColor: Color,
    val darkTheme: Boolean,
)

fun markdownThemeColors(darkTheme: Boolean, accent: Color): MarkdownThemeColors =
    if (darkTheme) {
        MarkdownThemeColors(
            foreground = Color(0xFFEAE9E4),
            muted = Color(0xFF9F9E96),
            accent = accent,
            line = Color.White.copy(alpha = 0.10f),
            codeSurface = Color(0xFF141413),
            codeHeader = Color(0xFF232321),
            codeBorder = Color(0xFF32322F),
            inlineCodeBg = Color(0xFF2B2B28),
            inlineCodeBorder = Color(0xFF3D3D39),
            inlineCodeFg = Color(0xFFE6E5DF),
            copiedColor = Color(0xFF3FB950),
            darkTheme = true,
        )
    } else {
        MarkdownThemeColors(
            foreground = Color(0xFF242320),
            muted = Color(0xFF6E6D67),
            accent = accent,
            line = Color(0xFF292825).copy(alpha = 0.11f),
            codeSurface = Color(0xFFF4F3EF),
            codeHeader = Color(0xFFEAE8E2),
            codeBorder = Color(0xFFE2E0D9),
            inlineCodeBg = Color(0xFFECEAE4),
            inlineCodeBorder = Color(0xFFDCDAD2),
            inlineCodeFg = Color(0xFF24292F),
            copiedColor = Color(0xFF1A7F37),
            darkTheme = false,
        )
    }

@Composable
fun MarkdownDocument(
    markdown: String,
    darkTheme: Boolean,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val colors = remember(darkTheme, accent) { markdownThemeColors(darkTheme, accent) }
    val blocks = remember(markdown) { MarkdownParser.parse(markdown) }
    var lightboxImage by remember { mutableStateOf<MarkdownBlock.ImageBlock?>(null) }

    SelectionContainer(modifier = modifier.fillMaxWidth()) {
        Column(modifier = Modifier.fillMaxWidth()) {
            MarkdownBlocks(
                blocks = blocks,
                colors = colors,
                inQuote = false,
                onImageClick = { lightboxImage = it },
            )
        }
    }

    lightboxImage?.let { img ->
        ImageLightboxDialog(
            image = img,
            onDismiss = { lightboxImage = null },
        )
    }
}

@Composable
private fun MarkdownBlocks(
    blocks: List<MarkdownBlock>,
    colors: MarkdownThemeColors,
    inQuote: Boolean,
    onImageClick: (MarkdownBlock.ImageBlock) -> Unit,
) {
    blocks.forEachIndexed { idx, block ->
        val isFirst = idx == 0
        val isLast = idx == blocks.lastIndex
        when (block) {
            is MarkdownBlock.Heading -> HeadingBlockView(block, colors, isFirst)
            is MarkdownBlock.Paragraph -> ParagraphBlockView(block, colors, inQuote, isLast)
            is MarkdownBlock.BulletItem -> BulletItemView(block, colors, inQuote)
            is MarkdownBlock.OrderedItem -> OrderedItemView(block, colors, inQuote)
            is MarkdownBlock.TaskItem -> TaskItemView(block, colors, inQuote)
            is MarkdownBlock.Blockquote -> BlockquoteView(block, colors, inQuote, onImageClick)
            is MarkdownBlock.CodeBlock -> CodeBlockView(block, colors, inQuote)
            MarkdownBlock.HorizontalRule ->
                HorizontalDivider(
                    modifier =
                        Modifier.fillMaxWidth()
                            .padding(vertical = if (inQuote) 12.dp else 18.dp),
                    thickness = 1.dp,
                    color = colors.line,
                )
            is MarkdownBlock.ImageBlock -> ImageBlockView(block, colors, onClick = { onImageClick(block) })
            is MarkdownBlock.Table -> TableBlockView(block, colors, inQuote)
        }
    }
}

internal fun computeTableColumnWidthsDp(
    headers: List<String>,
    rows: List<List<String>>,
): List<Float> =
    headers.indices.map { colIdx ->
        var maxLen = headers.getOrElse(colIdx) { "" }.trim().length
        var maxWordLen =
            headers.getOrElse(colIdx) { "" }
                .split(Regex("\\s+"))
                .maxOfOrNull { it.length } ?: 0
        for (row in rows) {
            val cell = row.getOrElse(colIdx) { "" }.trim()
            if (cell.length > maxLen) maxLen = cell.length
            val longestToken = cell.split(Regex("\\s+")).maxOfOrNull { it.length } ?: 0
            if (longestToken > maxWordLen) maxWordLen = longestToken
        }
        val minForWord = (maxWordLen * 7.4f + 24f).coerceIn(104f, 190f)
        val desired = (maxLen * 7.2f + 26f).coerceIn(104f, 224f)
        maxOf(minForWord, desired).coerceAtMost(224f)
    }

@Composable
private fun TableBlockView(block: MarkdownBlock.Table, colors: MarkdownThemeColors, inQuote: Boolean) {
    val headerBg = if (colors.darkTheme) Color.White.copy(alpha = 0.07f) else Color.Black.copy(alpha = 0.035f)
    val foreground = if (inQuote) colors.foreground.copy(alpha = 0.88f) else colors.foreground
    val rows = listOf(block.headers) + block.rows
    val colWidthsDp = remember(block.headers, block.rows) { computeTableColumnWidthsDp(block.headers, block.rows) }
    val dividerCount = (block.headers.size - 1).coerceAtLeast(0)
    val totalTableWidthDp = colWidthsDp.sum() + dividerCount.toFloat()

    Box(
        modifier =
            Modifier.fillMaxWidth()
                .padding(vertical = 10.dp)
                .horizontalScroll(rememberScrollState()),
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = Color.Transparent,
            border = BorderStroke(1.dp, colors.line),
        ) {
            Column(modifier = Modifier.width(totalTableWidthDp.dp)) {
                rows.forEachIndexed { rowIndex, row ->
                    if (rowIndex > 0) {
                        HorizontalDivider(thickness = 1.dp, color = colors.line)
                    }
                    Row(
                        modifier =
                            Modifier.fillMaxWidth()
                                .height(IntrinsicSize.Min)
                                .background(if (rowIndex == 0) headerBg else Color.Transparent),
                    ) {
                        block.headers.indices.forEach { columnIndex ->
                            if (columnIndex > 0) {
                                Box(
                                    modifier =
                                        Modifier.fillMaxHeight()
                                            .width(1.dp)
                                            .background(colors.line),
                                )
                            }
                            val alignment = block.alignments.getOrElse(columnIndex) { TableAlignment.LEFT }
                            val textAlign = when (alignment) {
                                TableAlignment.LEFT -> TextAlign.Start
                                TableAlignment.CENTER -> TextAlign.Center
                                TableAlignment.RIGHT -> TextAlign.End
                            }
                            Box(
                                modifier =
                                    Modifier.width(colWidthsDp[columnIndex].dp)
                                        .fillMaxHeight()
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                contentAlignment = Alignment.TopStart,
                            ) {
                                val cellText = row.getOrElse(columnIndex) { "" }
                                val cellInlines = remember(cellText) { MarkdownParser.parseInlines(cellText) }
                                RichInlineText(
                                    inlines = cellInlines,
                                    style =
                                        TextStyle(
                                            color = foreground,
                                            fontSize = 13.sp,
                                            lineHeight = 19.sp,
                                            fontWeight = if (rowIndex == 0) FontWeight.SemiBold else FontWeight.Normal,
                                            textAlign = textAlign,
                                        ),
                                    colors = colors,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeadingBlockView(
    block: MarkdownBlock.Heading,
    colors: MarkdownThemeColors,
    isFirst: Boolean,
) {
    val (fontSize, lineHeight, weight, letterSpacing, topPad, bottomPad) =
        when (block.level) {
            1 -> HeadingMetrics(24f, 32f, FontWeight.Bold, -0.35f, if (isFirst) 0f else 22f, 10f)
            2 -> HeadingMetrics(20f, 28f, FontWeight.SemiBold, -0.25f, if (isFirst) 0f else 20f, 8f)
            3 -> HeadingMetrics(17f, 24f, FontWeight.SemiBold, -0.15f, if (isFirst) 0f else 16f, 6f)
            else -> HeadingMetrics(15f, 22f, FontWeight.SemiBold, 0f, if (isFirst) 0f else 14f, 4f)
        }
    val textColor = if (block.level == 4) colors.foreground.copy(alpha = 0.9f) else colors.foreground
    Column(Modifier.fillMaxWidth().padding(top = topPad.dp, bottom = bottomPad.dp)) {
        RichInlineText(
            inlines = block.inlines,
            style =
                TextStyle(
                    color = textColor,
                    fontSize = fontSize.sp,
                    lineHeight = lineHeight.sp,
                    fontWeight = weight,
                    letterSpacing = letterSpacing.sp,
                ),
            colors = colors,
        )
        if (block.level == 1) {
            Spacer(Modifier.height(6.dp))
            HorizontalDivider(thickness = 1.dp, color = colors.line)
        }
    }
}

private data class HeadingMetrics(
    val fontSize: Float,
    val lineHeight: Float,
    val weight: FontWeight,
    val letterSpacing: Float,
    val topPad: Float,
    val bottomPad: Float,
)

@Composable
private fun ParagraphBlockView(
    block: MarkdownBlock.Paragraph,
    colors: MarkdownThemeColors,
    inQuote: Boolean,
    isLast: Boolean,
) {
    val textColor = if (inQuote) colors.foreground.copy(alpha = 0.88f) else colors.foreground
    RichInlineText(
        inlines = block.inlines,
        style = TextStyle(color = textColor, fontSize = 15.sp, lineHeight = 24.sp),
        colors = colors,
        modifier = Modifier.fillMaxWidth().padding(bottom = if (isLast && inQuote) 0.dp else 10.dp),
    )
}

@Composable
private fun BulletItemView(
    block: MarkdownBlock.BulletItem,
    colors: MarkdownThemeColors,
    inQuote: Boolean,
) {
    val textColor = if (inQuote) colors.foreground.copy(alpha = 0.88f) else colors.foreground
    val indent = (block.depth * 20).dp
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = indent, bottom = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier.width(20.dp).padding(top = 7.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            when (block.depth) {
                0 ->
                    Box(
                        Modifier.size(4.5.dp)
                            .background(colors.foreground.copy(alpha = 0.55f), CircleShape)
                    )
                1 ->
                    Box(
                        Modifier.size(4.5.dp)
                            .border(1.2.dp, colors.foreground.copy(alpha = 0.48f), CircleShape)
                    )
                else ->
                    Box(
                        Modifier.size(4.dp)
                            .background(
                                colors.foreground.copy(alpha = 0.45f),
                                RoundedCornerShape(1.dp),
                            )
                    )
            }
        }
        RichInlineText(
            inlines = block.inlines,
            style = TextStyle(color = textColor, fontSize = 15.sp, lineHeight = 24.sp),
            colors = colors,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun OrderedItemView(
    block: MarkdownBlock.OrderedItem,
    colors: MarkdownThemeColors,
    inQuote: Boolean,
) {
    val textColor = if (inQuote) colors.foreground.copy(alpha = 0.88f) else colors.foreground
    val indent = (block.depth * 20).dp
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = indent, bottom = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Text(
            text = "${block.number}.",
            color = colors.muted,
            fontSize = 14.sp,
            lineHeight = 24.sp,
            modifier = Modifier.widthIn(min = 24.dp).padding(end = 6.dp),
        )
        RichInlineText(
            inlines = block.inlines,
            style = TextStyle(color = textColor, fontSize = 15.sp, lineHeight = 24.sp),
            colors = colors,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun TaskItemView(
    block: MarkdownBlock.TaskItem,
    colors: MarkdownThemeColors,
    inQuote: Boolean,
) {
    val textColor =
        when {
            block.checked -> colors.muted
            inQuote -> colors.foreground.copy(alpha = 0.88f)
            else -> colors.foreground
        }
    val indent = (block.depth * 20).dp
    Row(
        modifier = Modifier.fillMaxWidth().padding(start = indent, bottom = 6.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier.width(22.dp).padding(top = 4.dp),
            contentAlignment = Alignment.TopStart,
        ) {
            Box(
                modifier =
                    Modifier.size(15.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (block.checked) colors.accent else Color.Transparent)
                        .border(
                            1.2.dp,
                            if (block.checked) colors.accent else colors.muted.copy(alpha = 0.6f),
                            RoundedCornerShape(4.dp),
                        ),
                contentAlignment = Alignment.Center,
            ) {
                if (block.checked) {
                    Icon(
                        Icons.Rounded.Check,
                        contentDescription = "Completed",
                        tint = Color.White,
                        modifier = Modifier.size(11.dp),
                    )
                }
            }
        }
        RichInlineText(
            inlines = block.inlines,
            style =
                TextStyle(
                    color = textColor,
                    fontSize = 15.sp,
                    lineHeight = 24.sp,
                    textDecoration =
                        if (block.checked) TextDecoration.LineThrough else TextDecoration.None,
                ),
            colors = colors,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun BlockquoteView(
    block: MarkdownBlock.Blockquote,
    colors: MarkdownThemeColors,
    inQuote: Boolean,
    onImageClick: (MarkdownBlock.ImageBlock) -> Unit,
) {
    Row(
        modifier =
            Modifier.fillMaxWidth()
                .padding(top = if (inQuote) 4.dp else 6.dp, bottom = if (inQuote) 6.dp else 12.dp)
                .height(IntrinsicSize.Min)
                .clip(RoundedCornerShape(topEnd = 8.dp, bottomEnd = 8.dp))
                .background(colors.foreground.copy(alpha = 0.03f)),
    ) {
        Box(
            modifier =
                Modifier.width(3.dp)
                    .fillMaxHeight()
                    .background(colors.foreground.copy(alpha = 0.22f), RoundedCornerShape(2.dp))
        )
        Column(
            modifier =
                Modifier.weight(1f)
                    .padding(start = 12.dp, end = 10.dp, top = 8.dp, bottom = 8.dp)
        ) {
            MarkdownBlocks(
                blocks = block.children,
                colors = colors,
                inQuote = true,
                onImageClick = onImageClick,
            )
        }
    }
}

@Composable
private fun CodeBlockView(
    block: MarkdownBlock.CodeBlock,
    colors: MarkdownThemeColors,
    inQuote: Boolean,
) {
    val clipboard = LocalClipboardManager.current
    var copied by remember(block.code) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(1800)
            copied = false
        }
    }
    val label = block.language.trim().ifEmpty { "TEXT" }.uppercase()
    val highlighted =
        remember(block.code, block.language, colors.darkTheme) {
            SyntaxHighlighter.highlight(block.code, block.language, colors.darkTheme)
        }

    Surface(
        modifier =
            Modifier.fillMaxWidth()
                .padding(
                    top = if (inQuote) 6.dp else 8.dp,
                    bottom = if (inQuote) 6.dp else 14.dp,
                ),
        shape = RoundedCornerShape(12.dp),
        color = colors.codeSurface,
        border = BorderStroke(1.dp, colors.codeBorder),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(36.dp)
                        .background(colors.codeHeader)
                        .padding(start = 12.dp, end = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Box(
                    modifier =
                        Modifier.clip(RoundedCornerShape(5.dp))
                            .background(
                                if (colors.darkTheme) Color.White.copy(alpha = 0.07f)
                                else Color.Black.copy(alpha = 0.05f)
                            )
                            .padding(horizontal = 7.dp, vertical = 2.dp),
                ) {
                    Text(
                        text = label,
                        color = colors.muted,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.6.sp,
                    )
                }
                Row(
                    modifier =
                        Modifier.clip(RoundedCornerShape(6.dp))
                            .clickable {
                                clipboard.setText(AnnotatedString(block.code))
                                copied = true
                            }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector =
                            if (copied) Icons.Rounded.Check else Icons.Rounded.ContentCopy,
                        contentDescription = if (copied) "Copied code" else "Copy code",
                        tint = if (copied) colors.copiedColor else colors.muted,
                        modifier = Modifier.size(13.dp),
                    )
                    Text(
                        text = if (copied) "Copied" else "Copy",
                        color = if (copied) colors.copiedColor else colors.muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
            HorizontalDivider(thickness = 1.dp, color = colors.codeBorder)
            val isPlainText =
                block.language.trim().lowercase().let { it.isEmpty() || it == "text" || it == "txt" || it == "plain" }
            val codeBoxModifier =
                if (isPlainText) {
                    Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp)
                } else {
                    Modifier.fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 14.dp, vertical = 12.dp)
                }
            Box(modifier = codeBoxModifier) {
                Text(
                    text = highlighted,
                    style =
                        TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 13.sp,
                            lineHeight = 20.sp,
                        ),
                    softWrap = isPlainText,
                )
            }
        }
    }
}

@Composable
private fun ImageBlockView(
    block: MarkdownBlock.ImageBlock,
    colors: MarkdownThemeColors,
    onClick: () -> Unit,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 10.dp)) {
        Surface(
            modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick),
            shape = RoundedCornerShape(12.dp),
            color = colors.codeSurface,
            border = BorderStroke(1.dp, colors.codeBorder),
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                SubcomposeAsyncImage(
                    model = remember(block.url) { MediaFiles.displayModel(block.url) },
                    contentDescription = block.alt.ifBlank { "Attached image" },
                    contentScale = ContentScale.Fit,
                    modifier =
                        Modifier.fillMaxWidth()
                            .heightIn(min = 120.dp, max = 260.dp)
                            .clip(RoundedCornerShape(12.dp)),
                    loading = {
                        Box(
                            Modifier.fillMaxWidth().height(160.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("Loading image…", color = colors.muted, fontSize = 12.sp)
                        }
                    },
                    error = {
                        Row(
                            modifier = Modifier.fillMaxWidth().height(88.dp).padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                Icons.Rounded.BrokenImage,
                                contentDescription = null,
                                tint = colors.muted,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("Image unavailable", color = colors.muted, fontSize = 12.sp)
                        }
                    },
                )
                Box(
                    modifier =
                        Modifier.align(Alignment.TopEnd)
                            .padding(8.dp)
                            .size(28.dp)
                            .background(Color.Black.copy(alpha = 0.52f), CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        Icons.Rounded.ZoomIn,
                        contentDescription = "Zoom image",
                        tint = Color.White.copy(alpha = 0.9f),
                        modifier = Modifier.size(15.dp),
                    )
                }
            }
        }
        if (block.alt.isNotBlank()) {
            Text(
                text = block.alt,
                color = colors.muted,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 6.dp, start = 4.dp, end = 4.dp),
            )
        }
    }
}


internal fun computeInlineCodeFontSizeSp(parentFontSizeSp: Float): Float {
    if (!parentFontSizeSp.isFinite() || parentFontSizeSp <= 0f) return 13f
    return (parentFontSizeSp * 0.867f).coerceIn(11.5f, 21f)
}

internal fun computeInlineCodePillVerticalBounds(
    lineBaseline: Float,
    lineTop: Float,
    lineBottom: Float,
    codeFontSizePx: Float,
    vOutsetPx: Float,
): Pair<Float, Float> {
    val ascent = codeFontSizePx * 0.88f
    val descent = codeFontSizePx * 0.26f
    val top = (lineBaseline - ascent - vOutsetPx).coerceAtLeast(lineTop - vOutsetPx)
    val bottom = (lineBaseline + descent + vOutsetPx).coerceAtMost(lineBottom + vOutsetPx)
    return top to bottom
}

@Composable
private fun RichInlineText(
    inlines: List<MarkdownInline>,
    style: TextStyle,
    colors: MarkdownThemeColors,
    modifier: Modifier = Modifier,
) {
    val parentFontSizeSp = if (style.fontSize.isSp) style.fontSize.value else 15f
    val codeFontSizeSp = computeInlineCodeFontSizeSp(parentFontSizeSp)
    val annotated =
        remember(inlines, colors, codeFontSizeSp) {
            buildInlineAnnotatedString(inlines, colors, codeFontSizeSp)
        }
    var textLayout by remember { mutableStateOf<TextLayoutResult?>(null) }

    Text(
        text = annotated,
        style = style,
        onTextLayout = { textLayout = it },
        modifier =
            modifier.drawBehind {
                val layout = textLayout ?: return@drawBehind
                if (annotated.isEmpty()) return@drawBehind
                val codeRanges = annotated.getStringAnnotations(INLINE_CODE_TAG, 0, annotated.length)
                if (codeRanges.isEmpty()) return@drawBehind
                val radiusPx = 6.dp.toPx()
                val strokePx = 1.dp.toPx()
                val vOutsetPx = 1.8.dp.toPx()
                val hOutsetPx = 2.dp.toPx()
                val codeFontSizePx = codeFontSizeSp.sp.toPx()

                for (range in codeRanges) {
                    val start = range.start.coerceIn(0, annotated.length - 1)
                    val end = (range.end - 1).coerceIn(start, annotated.length - 1)
                    val startLine = layout.getLineForOffset(start)
                    val endLine = layout.getLineForOffset(end)

                    for (line in startLine..endLine) {
                        val segStart = if (line == startLine) start else layout.getLineStart(line)
                        val segEnd =
                            if (line == endLine) end
                            else (layout.getLineEnd(line, visibleEnd = true) - 1).coerceAtLeast(segStart)
                        if (segEnd < segStart) continue

                        val startBox = layout.getBoundingBox(segStart)
                        val endBox = layout.getBoundingBox(segEnd)
                        val left = minOf(startBox.left, endBox.left) - hOutsetPx
                        val right = maxOf(startBox.right, endBox.right) + hOutsetPx
                        val (top, bottom) =
                            computeInlineCodePillVerticalBounds(
                                lineBaseline = layout.getLineBaseline(line),
                                lineTop = layout.getLineTop(line),
                                lineBottom = layout.getLineBottom(line),
                                codeFontSizePx = codeFontSizePx,
                                vOutsetPx = vOutsetPx,
                            )

                        if (right > left && bottom > top) {
                            val size = Size(right - left, bottom - top)
                            val topLeft = Offset(left, top)
                            val corner = CornerRadius(radiusPx, radiusPx)
                            drawRoundRect(
                                color = colors.inlineCodeBg,
                                topLeft = topLeft,
                                size = size,
                                cornerRadius = corner,
                            )
                            drawRoundRect(
                                color = colors.inlineCodeBorder,
                                topLeft = topLeft,
                                size = size,
                                cornerRadius = corner,
                                style = Stroke(width = strokePx),
                            )
                        }
                    }
                }
            },
    )
}

private fun buildInlineAnnotatedString(
    inlines: List<MarkdownInline>,
    colors: MarkdownThemeColors,
    codeFontSizeSp: Float = 13f,
): AnnotatedString = buildAnnotatedString {
    fun appendNodes(nodes: List<MarkdownInline>) {
        for (node in nodes) {
            when (node) {
                is MarkdownInline.Text -> append(node.text)
                is MarkdownInline.Bold -> {
                    pushStyle(SpanStyle(fontWeight = FontWeight.Bold))
                    appendNodes(node.children)
                    pop()
                }
                is MarkdownInline.Italic -> {
                    pushStyle(SpanStyle(fontStyle = FontStyle.Italic))
                    appendNodes(node.children)
                    pop()
                }
                is MarkdownInline.Strikethrough -> {
                    pushStyle(SpanStyle(textDecoration = TextDecoration.LineThrough))
                    appendNodes(node.children)
                    pop()
                }
                is MarkdownInline.Code -> {
                    pushStringAnnotation(tag = INLINE_CODE_TAG, annotation = node.code)
                    pushStyle(
                        SpanStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = codeFontSizeSp.sp,
                            color = colors.inlineCodeFg,
                        )
                    )
                    append("\u00A0${node.code}\u00A0")
                    pop()
                    pop()
                }
                is MarkdownInline.Link -> {
                    pushStyle(
                        SpanStyle(
                            color = colors.accent,
                            fontWeight = FontWeight.Medium,
                            textDecoration = TextDecoration.Underline,
                        )
                    )
                    append(node.label)
                    pop()
                }
            }
        }
    }
    appendNodes(inlines)
}
