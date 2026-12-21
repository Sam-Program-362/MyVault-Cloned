package com.myvault.app.ui.editor

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Label
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Redo
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.myvault.app.data.MediaFiles
import com.myvault.app.data.TagEntity
import com.myvault.app.ui.editor.markdown.MarkdownDocument
import com.myvault.app.ui.editor.markdown.MarkdownBlock
import com.myvault.app.ui.editor.markdown.ImageLightboxDialog

/** The host owns persistence, file pickers, tag management and deletion confirmation. */
enum class EditorSaveState {
    Saving,
    Saved,
    Error,
}

/** Explicit host-originated change (for example, a text file import). */
data class EditorContentUpdate(
    val entryId: String,
    val sequence: Long,
    val title: String,
    val content: String,
    val cursor: Int,
)

private data class EditorPalette(
    val background: Color,
    val foreground: Color,
    val muted: Color,
    val placeholder: Color,
    val line: Color,
    val subtle: Color,
    val danger: Color,
    val menuBg: Color,
)

private val lightEditorPalette =
    EditorPalette(
        background = Color(0xFFFBFAF8),
        foreground = Color(0xFF242320),
        muted = Color(0xFF6E6D67),
        placeholder = Color(0xFF8C8B84),
        line = Color(0xFFE5E3DD),
        subtle = Color(0xFFF1EFEA),
        danger = Color(0xFFB04444),
        menuBg = Color(0xFFFFFFFF),
    )

private val darkEditorPalette =
    EditorPalette(
        background = Color(0xFF191918),
        foreground = Color(0xFFEAE9E4),
        muted = Color(0xFF9F9E96),
        placeholder = Color(0xFF7B7A73),
        line = Color(0xFF30302E),
        subtle = Color(0xFF262624),
        danger = Color(0xFFE17B7B),
        menuBg = Color(0xFF222220),
    )

/**
 * Full-page Markdown editor with a single-row compact top bar, unified document scroll, and native
 * GitHub-grade Markdown preview (full-width on phones, split pane on tablets).
 */
@Composable
fun EntryEditorScreen(
    entryId: String,
    title: String,
    content: String,
    coverImage: String?,
    pinned: Boolean,
    tags: List<TagEntity>,
    darkTheme: Boolean,
    saveState: EditorSaveState,
    onTitleChange: (String) -> Unit,
    onContentChange: (String) -> Unit,
    onClose: () -> Unit,
    onTogglePin: () -> Unit,
    onChooseCover: () -> Unit,
    onRemoveCover: () -> Unit,
    onAddTag: () -> Unit,
    onRemoveTag: (TagEntity) -> Unit,
    onImport: (TextRange) -> Unit,
    onDelete: () -> Unit,
    onInsertImage: (TextRange) -> Unit = {},
    modifier: Modifier = Modifier,
    accent: Color = MaterialTheme.colorScheme.primary,
    externalUpdate: EditorContentUpdate? = null,
) {
    val palette = if (darkTheme) darkEditorPalette else lightEditorPalette
    var previewOpen by rememberSaveable(entryId) { mutableStateOf(false) }
    var findOpen by rememberSaveable(entryId) { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }
    var findQuery by rememberSaveable(entryId) { mutableStateOf("") }
    var replaceQuery by rememberSaveable(entryId) { mutableStateOf("") }
    var wholeWord by rememberSaveable(entryId) { mutableStateOf(false) }
    var editorValue by remember(entryId) { mutableStateOf(TextFieldValue(content)) }
    val undoHistory = remember(entryId) { EditorUndoHistory(TextFieldValue(content)) }
    var editorTitle by remember(entryId) { mutableStateOf(title) }
    val context = LocalContext.current
    val markdownExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/markdown"),
    ) { uri ->
        if (uri != null) runCatching {
            context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use { writer ->
                writer.write(editorValue.text)
            }
        }
    }
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val matches =
        remember(editorValue.text, findQuery, wholeWord) {
            editorMatches(editorValue.text, findQuery, wholeWord)
        }

    LaunchedEffect(entryId, externalUpdate?.sequence) {
        if (externalUpdate != null && externalUpdate.entryId == entryId) {
            editorTitle = externalUpdate.title
            val updatedValue = TextFieldValue(
                externalUpdate.content,
                TextRange(externalUpdate.cursor.coerceIn(0, externalUpdate.content.length)),
            )
            undoHistory.record(updatedValue, force = true)
            editorValue = updatedValue
        }
    }
    BackHandler(enabled = previewOpen) { previewOpen = false }
    BackHandler(enabled = findOpen && !previewOpen) { findOpen = false }

    fun updateBody(next: TextFieldValue, forceHistory: Boolean = false) {
        val changed = next.text != editorValue.text
        undoHistory.record(next, force = forceHistory)
        editorValue = next
        if (changed) onContentChange(next.text)
    }

    fun undoBody() { undoHistory.undo()?.let { updateBody(it) } }
    fun redoBody() { undoHistory.redo()?.let { updateBody(it) } }

    fun selectPreview(open: Boolean) {
        if (open) focusManager.clearFocus()
        previewOpen = open
    }

    fun findNext() {
        val selectionEnd = editorValue.selection.max
        val next = matches.firstOrNull { it.first >= selectionEnd } ?: matches.firstOrNull()
        if (next != null) {
            editorValue = editorValue.copy(selection = TextRange(next.first, next.last + 1))
            focusRequester.requestFocus()
        }
    }

    fun replaceCurrent() {
        val start = editorValue.selection.min
        val end = editorValue.selection.max
        if (matches.any { it.first == start && it.last + 1 == end }) {
            val next = editorValue.text.replaceRange(start, end, replaceQuery)
            updateBody(TextFieldValue(next, TextRange(start + replaceQuery.length)), forceHistory = true)
        } else {
            findNext()
        }
    }

    BoxWithConstraints(modifier.fillMaxSize().imePadding().background(palette.background)) {
        val isWide = maxWidth >= 600.dp
        val showSaveLabel = maxWidth >= 420.dp
        val findMaxHeight = maxHeight * 0.4f

        Column(Modifier.fillMaxSize()) {
            // Single compact 48dp top bar at all screen widths (zero wrapping on 360dp phones).
            Row(
                modifier = Modifier.fillMaxWidth().height(48.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                EditorIcon(
                    icon = Icons.Rounded.Close,
                    label = "Close editor",
                    palette = palette,
                    onClick = onClose,
                )
                SaveIndicator(state = saveState, palette = palette, showLabel = showSaveLabel)
                Spacer(Modifier.weight(1f))
                WritePreviewPill(
                    palette = palette,
                    previewOpen = previewOpen,
                    onWrite = { selectPreview(false) },
                    onPreview = { selectPreview(true) },
                )
                if (!previewOpen) {
                    HistoryIcon(icon = Icons.Rounded.Undo, label = "Undo", enabled = undoHistory.canUndo, palette = palette, onClick = ::undoBody)
                    HistoryIcon(icon = Icons.Rounded.Redo, label = "Redo", enabled = undoHistory.canRedo, palette = palette, onClick = ::redoBody)
                }
                EditorIcon(
                    icon = Icons.Rounded.Search,
                    label = "Find and replace",
                    palette = palette,
                    active = findOpen,
                    toggle = true,
                    onClick = { findOpen = !findOpen },
                )
                Box {
                    EditorIcon(
                        icon = Icons.Rounded.MoreVert,
                        label = "More options",
                        palette = palette,
                        onClick = { menuOpen = true },
                    )
                    DropdownMenu(
                        expanded = menuOpen,
                        onDismissRequest = { menuOpen = false },
                        shape = RoundedCornerShape(12.dp),
                        containerColor = palette.menuBg,
                        border = BorderStroke(1.dp, palette.line),
                    ) {
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (pinned) "Unpin entry" else "Pin entry",
                                    color = palette.foreground,
                                    fontSize = 14.sp,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.PushPin,
                                    contentDescription = null,
                                    tint = if (pinned) accent else palette.muted,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = {
                                menuOpen = false
                                onTogglePin()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    if (coverImage == null) "Add cover image" else "Change cover image",
                                    color = palette.foreground,
                                    fontSize = 14.sp,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = null,
                                    tint = palette.muted,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = {
                                menuOpen = false
                                onChooseCover()
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Insert image into note",
                                    color = palette.foreground,
                                    fontSize = 14.sp,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.AddPhotoAlternate,
                                    contentDescription = null,
                                    tint = palette.muted,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = {
                                menuOpen = false
                                onInsertImage(editorValue.selection)
                            },
                        )
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Import text or Markdown",
                                    color = palette.foreground,
                                    fontSize = 14.sp,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.UploadFile,
                                    contentDescription = null,
                                    tint = palette.muted,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = {
                                menuOpen = false
                                onImport(editorValue.selection)
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Export to Markdown", color = palette.foreground, fontSize = 14.sp) },
                            leadingIcon = {
                                Icon(Icons.Rounded.UploadFile, contentDescription = null, tint = palette.muted, modifier = Modifier.size(18.dp))
                            },
                            onClick = {
                                menuOpen = false
                                markdownExportLauncher.launch(sanitizeMarkdownFilename(editorTitle))
                            },
                        )
                        HorizontalDivider(color = palette.line, modifier = Modifier.padding(vertical = 4.dp))
                        DropdownMenuItem(
                            text = {
                                Text(
                                    "Delete entry",
                                    color = palette.danger,
                                    fontSize = 14.sp,
                                )
                            },
                            leadingIcon = {
                                Icon(
                                    Icons.Rounded.DeleteOutline,
                                    contentDescription = null,
                                    tint = palette.danger,
                                    modifier = Modifier.size(18.dp),
                                )
                            },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            },
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = palette.line)

            if (findOpen) {
                FindBar(
                    modifier = Modifier.heightIn(max = findMaxHeight),
                    query = findQuery,
                    onQueryChange = { findQuery = it },
                    replacement = replaceQuery,
                    onReplacementChange = { replaceQuery = it },
                    wholeWord = wholeWord,
                    onWholeWordChange = { wholeWord = it },
                    matchCount = matches.size,
                    palette = palette,
                    accent = accent,
                    onFindNext = ::findNext,
                    onReplace = ::replaceCurrent,
                    onReplaceAll = {
                        val next =
                            replaceEditorMatches(
                                editorValue.text,
                                findQuery,
                                replaceQuery,
                                wholeWord,
                            )
                        updateBody(TextFieldValue(next, TextRange(next.length)), forceHistory = true)
                    },
                )
                HorizontalDivider(thickness = 1.dp, color = palette.line)
            }

            if (isWide && previewOpen) {
                Row(Modifier.weight(1f).fillMaxWidth()) {
                    WritingCanvas(
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                        palette = palette,
                        accent = accent,
                        coverImage = coverImage,
                        editorTitle = editorTitle,
                        tags = tags,
                        editorValue = editorValue,
                        focusRequester = focusRequester,
                        onTitleChange = { next ->
                            if (next != editorTitle) {
                                editorTitle = next
                                onTitleChange(next)
                            }
                        },
                        onBodyChange = ::updateBody,
                        onChooseCover = onChooseCover,
                        onRemoveCover = onRemoveCover,
                        onAddTag = onAddTag,
                        onRemoveTag = onRemoveTag,
                    )
                    VerticalDivider(thickness = 1.dp, color = palette.line)
                    PreviewCanvas(
                        modifier =
                            Modifier.weight(1f).fillMaxHeight().semantics {
                                paneTitle = "Markdown preview"
                            },
                        palette = palette,
                        accent = accent,
                        darkTheme = darkTheme,
                        coverImage = coverImage,
                        title = editorTitle,
                        tags = tags,
                        markdown = editorValue.text,
                    )
                }
            } else {
                Crossfade(
                    targetState = previewOpen,
                    animationSpec = tween(160),
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    label = "EditorModeCrossfade",
                ) { isPreview ->
                    if (isPreview) {
                        PreviewCanvas(
                            modifier =
                                Modifier.fillMaxSize().semantics {
                                    paneTitle = "Markdown preview"
                                },
                            palette = palette,
                            accent = accent,
                            darkTheme = darkTheme,
                            coverImage = coverImage,
                            title = editorTitle,
                            tags = tags,
                            markdown = editorValue.text,
                        )
                    } else {
                        WritingCanvas(
                            modifier = Modifier.fillMaxSize(),
                            palette = palette,
                            accent = accent,
                            coverImage = coverImage,
                            editorTitle = editorTitle,
                            tags = tags,
                            editorValue = editorValue,
                            focusRequester = focusRequester,
                            onTitleChange = { next ->
                                if (next != editorTitle) {
                                    editorTitle = next
                                    onTitleChange(next)
                                }
                            },
                            onBodyChange = ::updateBody,
                            onChooseCover = onChooseCover,
                            onRemoveCover = onRemoveCover,
                            onAddTag = onAddTag,
                            onRemoveTag = onRemoveTag,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun WritingCanvas(
    modifier: Modifier,
    palette: EditorPalette,
    accent: Color,
    coverImage: String?,
    editorTitle: String,
    tags: List<TagEntity>,
    editorValue: TextFieldValue,
    focusRequester: FocusRequester,
    onTitleChange: (String) -> Unit,
    onBodyChange: (TextFieldValue) -> Unit,
    onChooseCover: () -> Unit,
    onRemoveCover: () -> Unit,
    onAddTag: () -> Unit,
    onRemoveTag: (TagEntity) -> Unit,
) {
    // One continuous document scroll: Cover, Title, Tags, and Markdown Body scroll together.
    Column(modifier.verticalScroll(rememberScrollState())) {
        if (coverImage != null) {
            Box(Modifier.fillMaxWidth().height(148.dp)) {
                AsyncImage(
                    model = remember(coverImage) { MediaFiles.displayModel(coverImage) },
                    contentDescription = "Entry cover",
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop,
                )
                IconButton(
                    onClick = onRemoveCover,
                    modifier = Modifier.align(Alignment.TopEnd).size(48.dp),
                ) {
                    Box(
                        modifier =
                            Modifier.size(28.dp)
                                .background(Color.Black.copy(alpha = 0.55f), CircleShape),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Rounded.Close,
                            contentDescription = "Remove cover image",
                            tint = Color.White,
                            modifier = Modifier.size(16.dp),
                        )
                    }
                }
            }
            HorizontalDivider(thickness = 1.dp, color = palette.line)
        }

        BasicTextField(
            value = editorTitle,
            onValueChange = onTitleChange,
            maxLines = 4,
            textStyle =
                TextStyle(
                    color = palette.foreground,
                    fontSize = 24.sp,
                    lineHeight = 31.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = (-0.3).sp,
                ),
            cursorBrush = SolidColor(accent),
            modifier =
                Modifier.fillMaxWidth()
                    .padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 6.dp)
                    .semantics { contentDescription = "Entry title" },
            decorationBox = { inner ->
                Box {
                    if (editorTitle.isEmpty()) {
                        Text(
                            "Entry title",
                            color = palette.placeholder,
                            fontSize = 24.sp,
                            lineHeight = 31.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = (-0.3).sp,
                        )
                    }
                    inner()
                }
            },
        )

        // Compact metadata strip: sleek 26dp tag chips + quiet Add tag / Add cover actions.
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            tags.forEach { tag ->
                val tagColor =
                    runCatching { Color(android.graphics.Color.parseColor(tag.color)) }
                        .getOrDefault(palette.subtle)
                val tagTextColor =
                    runCatching { Color(android.graphics.Color.parseColor(tag.textColor)) }
                        .getOrDefault(palette.foreground)
                Surface(
                    color = tagColor,
                    shape = RoundedCornerShape(6.dp),
                ) {
                    Row(
                        modifier = Modifier.height(26.dp).padding(start = 8.dp, end = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = tag.name,
                            color = tagTextColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Box(
                            modifier =
                                Modifier.padding(start = 2.dp)
                                    .size(22.dp)
                                    .clip(RoundedCornerShape(4.dp))
                                    .clickable { onRemoveTag(tag) }
                                    .semantics { contentDescription = "Remove ${tag.name} tag" },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                Icons.Rounded.Close,
                                contentDescription = null,
                                modifier = Modifier.size(12.dp),
                                tint = tagTextColor.copy(alpha = 0.85f),
                            )
                        }
                    }
                }
            }
            GhostMetaChip(
                icon = Icons.Rounded.Label,
                label = "Add tag",
                palette = palette,
                onClick = onAddTag,
            )
            if (coverImage == null) {
                GhostMetaChip(
                    icon = Icons.Rounded.AddPhotoAlternate,
                    label = "Add cover",
                    palette = palette,
                    onClick = onChooseCover,
                )
            }
        }

        Spacer(Modifier.height(10.dp))

        BasicTextField(
            value = editorValue,
            onValueChange = onBodyChange,
            textStyle =
                TextStyle(
                    color = palette.foreground,
                    fontSize = 15.sp,
                    lineHeight = 25.sp,
                ),
            cursorBrush = SolidColor(accent),
            modifier =
                Modifier.fillMaxWidth()
                    .heightIn(min = 420.dp)
                    .padding(horizontal = 20.dp)
                    .focusRequester(focusRequester)
                    .semantics { contentDescription = "Entry content" },
            decorationBox = { inner ->
                Box(Modifier.fillMaxWidth()) {
                    if (editorValue.text.isEmpty()) {
                        Text(
                            "Write in Markdown — # headings, **bold**, - lists, `code`, > quotes…",
                            color = palette.placeholder,
                            fontSize = 15.sp,
                            lineHeight = 25.sp,
                        )
                    }
                    inner()
                }
            },
        )

        // Bottom runway so the last line never hugs the soft keyboard.
        Spacer(Modifier.height(160.dp))
    }
}

@Composable
private fun PreviewCanvas(
    modifier: Modifier,
    palette: EditorPalette,
    accent: Color,
    darkTheme: Boolean,
    coverImage: String?,
    title: String,
    tags: List<TagEntity>,
    markdown: String,
) {
    var lightboxImage by remember(coverImage) { mutableStateOf<MarkdownBlock.ImageBlock?>(null) }
    Column(modifier.verticalScroll(rememberScrollState())) {
        if (coverImage != null) {
            AsyncImage(
                model = remember(coverImage) { MediaFiles.displayModel(coverImage) },
                contentDescription = "Entry cover",
                modifier = Modifier.fillMaxWidth().height(160.dp).clickable {
                    lightboxImage = MarkdownBlock.ImageBlock(alt = title.ifBlank { "Entry cover" }, url = coverImage)
                },
                contentScale = ContentScale.Crop,
            )
            HorizontalDivider(thickness = 1.dp, color = palette.line)
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 18.dp)) {
            Text(
                text = title.ifBlank { "Untitled entry" },
                color = palette.foreground,
                fontSize = 24.sp,
                lineHeight = 31.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
            )
            if (tags.isNotEmpty()) {
                Row(
                    modifier =
                        Modifier.fillMaxWidth()
                            .horizontalScroll(rememberScrollState())
                            .padding(top = 10.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    tags.forEach { tag ->
                        val tagColor =
                            runCatching { Color(android.graphics.Color.parseColor(tag.color)) }
                                .getOrDefault(palette.subtle)
                        val tagTextColor =
                            runCatching { Color(android.graphics.Color.parseColor(tag.textColor)) }
                                .getOrDefault(palette.foreground)
                        Surface(color = tagColor, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = tag.name,
                                color = tagTextColor,
                                fontSize = 11.5.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            )
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            MarkdownDocument(
                markdown = markdown.ifEmpty { "*Nothing here yet.*" },
                darkTheme = darkTheme,
                accent = accent,
            )
            Spacer(Modifier.height(72.dp))
        }
    }
    lightboxImage?.let { image -> ImageLightboxDialog(image, onDismiss = { lightboxImage = null }) }
}

@Composable
private fun GhostMetaChip(
    icon: ImageVector,
    label: String,
    palette: EditorPalette,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier.height(26.dp)
                .clip(RoundedCornerShape(6.dp))
                .border(1.dp, palette.line, RoundedCornerShape(6.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = palette.muted,
            modifier = Modifier.size(13.dp),
        )
        Text(
            text = label,
            color = palette.muted,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun WritePreviewPill(
    palette: EditorPalette,
    previewOpen: Boolean,
    onWrite: () -> Unit,
    onPreview: () -> Unit,
) {
    Box(contentAlignment = Alignment.Center) {
        Box(
            modifier =
                Modifier.width(92.dp)
                    .height(32.dp)
                    .border(1.dp, palette.line, RoundedCornerShape(8.dp))
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            PillSegment(
                icon = Icons.Rounded.Edit,
                label = "Write",
                active = !previewOpen,
                palette = palette,
                onClick = onWrite,
            )
            PillSegment(
                icon = Icons.Rounded.Visibility,
                label = "Preview",
                active = previewOpen,
                palette = palette,
                onClick = onPreview,
            )
        }
    }
}

@Composable
private fun PillSegment(
    icon: ImageVector,
    label: String,
    active: Boolean,
    palette: EditorPalette,
    onClick: () -> Unit,
) {
    val bg by
        animateColorAsState(
            targetValue = if (active) palette.subtle else Color.Transparent,
            animationSpec = tween(140),
            label = "PillSegmentBg",
        )
    val fg by
        animateColorAsState(
            targetValue = if (active) palette.foreground else palette.muted,
            animationSpec = tween(140),
            label = "PillSegmentFg",
        )
    IconButton(
        onClick = onClick,
        modifier =
            Modifier.size(48.dp).semantics {
                stateDescription = if (active) "Selected" else "Not selected"
            },
    ) {
        Box(
            modifier = Modifier.size(width = 42.dp, height = 28.dp).background(bg, RoundedCornerShape(6.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = fg,
                modifier = Modifier.size(16.dp),
            )
        }
    }
}

@Composable
private fun HistoryIcon(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    palette: EditorPalette,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, enabled = enabled, modifier = Modifier.size(48.dp)) {
        Box(
            Modifier.size(40.dp).background(
                if (enabled) palette.subtle else palette.subtle.copy(alpha = 0.45f),
                RoundedCornerShape(8.dp),
            ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = if (enabled) palette.foreground else palette.muted.copy(alpha = 0.55f),
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun EditorIcon(
    icon: ImageVector,
    label: String,
    palette: EditorPalette,
    active: Boolean = false,
    activeColor: Color = palette.foreground,
    toggle: Boolean = false,
    onClick: () -> Unit,
) {
    val background by
        animateColorAsState(
            if (active && activeColor == palette.foreground) palette.subtle else Color.Transparent,
            animationSpec = tween(140),
            label = "Editor action selection",
        )
    val iconColor by
        animateColorAsState(
            if (active) activeColor else palette.muted,
            animationSpec = tween(140),
            label = "Editor action color",
        )
    IconButton(
        onClick = onClick,
        modifier =
            Modifier.size(48.dp).semantics {
                if (toggle) stateDescription = if (active) "Selected" else "Not selected"
            },
    ) {
        Box(
            Modifier.size(32.dp).background(background, RoundedCornerShape(8.dp)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = label,
                tint = iconColor,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun SaveIndicator(state: EditorSaveState, palette: EditorPalette, showLabel: Boolean) {
    val label =
        when (state) {
            EditorSaveState.Saving -> "Saving…"
            EditorSaveState.Saved -> "Saved"
            EditorSaveState.Error -> "Couldn’t save"
        }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.semantics { contentDescription = label },
    ) {
        when (state) {
            EditorSaveState.Saved ->
                Icon(
                    Icons.Rounded.Check,
                    contentDescription = null,
                    tint = palette.muted,
                    modifier = Modifier.size(14.dp),
                )
            EditorSaveState.Saving ->
                Box(Modifier.size(5.dp).background(palette.muted, CircleShape))
            EditorSaveState.Error ->
                Text("!", color = palette.danger, fontSize = 15.sp, fontWeight = FontWeight.Bold)
        }
        if (showLabel) {
            Text(
                label,
                color = if (state == EditorSaveState.Error) palette.danger else palette.muted,
                fontSize = 12.sp,
                modifier = Modifier.padding(start = 4.dp),
            )
        }
    }
}

@Composable
private fun FindBar(
    modifier: Modifier = Modifier,
    query: String,
    onQueryChange: (String) -> Unit,
    replacement: String,
    onReplacementChange: (String) -> Unit,
    wholeWord: Boolean,
    onWholeWordChange: (Boolean) -> Unit,
    matchCount: Int,
    palette: EditorPalette,
    accent: Color,
    onFindNext: () -> Unit,
    onReplace: () -> Unit,
    onReplaceAll: () -> Unit,
) {
    val fieldColors =
        OutlinedTextFieldDefaults.colors(
            focusedTextColor = palette.foreground,
            unfocusedTextColor = palette.foreground,
            cursorColor = accent,
            focusedBorderColor = accent,
            unfocusedBorderColor = palette.line,
            focusedLabelColor = palette.muted,
            unfocusedLabelColor = palette.muted,
        )
    Column(
        modifier
            .fillMaxWidth()
            .background(palette.subtle)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp, vertical = 8.dp)
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = query,
                onValueChange = onQueryChange,
                label = { Text("Find") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.weight(1f),
            )
            OutlinedTextField(
                value = replacement,
                onValueChange = onReplacementChange,
                label = { Text("Replace with") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Checkbox(
                checked = wholeWord,
                onCheckedChange = onWholeWordChange,
                modifier = Modifier.semantics { contentDescription = "Whole word" },
                colors =
                    CheckboxDefaults.colors(checkedColor = accent, uncheckedColor = palette.muted),
            )
            Text(
                "Whole word · $matchCount ${if (matchCount == 1) "match" else "matches"}",
                color = palette.muted,
                fontSize = 12.sp,
            )
            TextButton(onClick = onFindNext) { Text("Find next", color = accent) }
            TextButton(onClick = onReplace) { Text("Replace", color = accent) }
            TextButton(onClick = onReplaceAll) { Text("Replace all", color = accent) }
        }
    }
}
