package com.myvault.app.ui

import androidx.activity.compose.BackHandler
import android.provider.Settings
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myvault.app.data.EntryEntity
import com.myvault.app.data.ReorderLogic
import com.myvault.app.data.SpaceEntity

val paletteColors =
    listOf("#6366F1", "#EC4899", "#F59E0B", "#10B981", "#06B6D4", "#8B5CF6", "#EF4444", "#0EA5E9")

private val spaceIcons =
    listOf("📁", "📝", "💡", "🧠", "🎨", "🛠️", "📚", "🎮", "🍳", "💼", "🌱", "🔒", "🏠", "⭐")

/**
 * Counts Unicode grapheme clusters so multi-codepoint emoji (ZWJ sequences,
 * skin-tone modifiers, variation selectors) are treated as a single unit.
 *
 * This is a code-point based implementation rather than
 * `BreakIterator.getCharacterInstance()`, because the JDK 17 JVM (used by the
 * unit tests) splits ZWJ/skin-tone/variation-selector sequences into multiple
 * clusters, while Android's ICU groups them. Walking code points with the
 * emoji-aware continuation rules below gives identical, correct results on
 * both JDK 17 and Android.
 */
private fun countGraphemeClusters(text: String): Int {
    val codePoints = text.codePoints().toArray()
    if (codePoints.isEmpty()) return 0
    var count = 0
    var i = 0
    while (i < codePoints.size) {
        count++
        val base = codePoints[i]
        i++
        // Pair of regional indicators forms one flag grapheme cluster.
        if (base in 0x1F1E6..0x1F1FF && i < codePoints.size && codePoints[i] in 0x1F1E6..0x1F1FF) {
            i++
        }
        // Consume continuation code points that glue onto the current cluster.
        while (i < codePoints.size) {
            val cp = codePoints[i]
            if (cp == 0x200D) {
                // ZWJ: the following base character stays in the same cluster.
                i++
                if (i < codePoints.size) i++
                continue
            }
            if (isGraphemeContinuation(cp)) {
                i++
                continue
            }
            break
        }
    }
    return count
}

/** True for code points that continue (rather than start) a grapheme cluster. */
private fun isGraphemeContinuation(codePoint: Int): Boolean =
    codePoint == 0xFE0E || // variation selector-15
        codePoint == 0xFE0F || // variation selector-16
        codePoint == 0x20E3 || // combining enclosing keycap
        codePoint in 0x1F3FB..0x1F3FF || // skin tone modifiers
        Character.getType(codePoint) == Character.NON_SPACING_MARK.toInt() ||
        Character.getType(codePoint) == Character.COMBINING_SPACING_MARK.toInt() ||
        Character.getType(codePoint) == Character.ENCLOSING_MARK.toInt()

/** True for code points that belong to an emoji (or an emoji combining sequence). */
private fun isEmojiCodePoint(codePoint: Int): Boolean =
    codePoint in 0x1F000..0x1FAFF ||
        codePoint in 0x2190..0x21FF ||
        codePoint in 0x2300..0x23FF ||
        codePoint in 0x25A0..0x25FF ||
        codePoint in 0x2600..0x27BF ||
        codePoint in 0x2B00..0x2BFF ||
        codePoint == 0x200D || // ZWJ
        codePoint == 0x20E3 || // combining enclosing keycap
        codePoint == 0xFE0E || // variation selector-15
        codePoint == 0xFE0F || // variation selector-16
        codePoint == 0x3030 ||
        codePoint == 0x303D ||
        codePoint == 0x3297 ||
        codePoint == 0x3299

/**
 * True when [text] is exactly one emoji grapheme cluster: a single emoji,
 * including ZWJ family sequences, skin-tone modifiers, and variation selectors.
 * ASCII letters, punctuation, empty strings, and multiple emojis are rejected.
 */
fun isSingleGraphemeEmoji(text: String): Boolean {
    if (text.isEmpty()) return false
    if (countGraphemeClusters(text) != 1) return false
    val cps = text.codePoints().toArray()
    return cps.any { isEmojiCodePoint(it) } &&
        cps.all { it == 0x200D || isEmojiCodePoint(it) || isGraphemeContinuation(it) }
}

internal const val HOME_INTRO_STAGGER_LIMIT = 6

/**
 * Computes the 0f..1f entrance progress for the card at [index] during the
 * one-shot home intro. Cards past [HOME_INTRO_STAGGER_LIMIT] render at 1f
 * immediately so scrolling never replays entrance animations on recycled items.
 */
internal fun computeIntroCardProgress(introProgress: Float, index: Int): Float {
    if (index >= HOME_INTRO_STAGGER_LIMIT || introProgress >= 1f) return 1f
    val delay = index * 0.07f
    val span = (1f - (HOME_INTRO_STAGGER_LIMIT - 1) * 0.07f).coerceAtLeast(0.25f)
    return ((introProgress - delay) / span).coerceIn(0f, 1f)
}

/** A native equivalent of the web's always-dark, branded space selector. */
@Composable
fun SpacesScreen(
    appName: String,
    spaces: List<SpaceEntity>,
    entries: List<EntryEntity>,
    onOpen: (String) -> Unit,
    onSettings: () -> Unit,
    onCreate: (String, String, String, String) -> Unit,
    onUpdate: (SpaceEntity, String, String, String, String) -> Unit,
    onDelete: (SpaceEntity) -> Unit,
    hasPlayedIntro: Boolean = true,
    onIntroPlayed: () -> Unit = {},
    onReorder: (List<String>) -> Unit = {},
) {
    var creating by rememberSaveable { mutableStateOf(false) }
    var reordering by rememberSaveable { mutableStateOf(false) }
    var editing by remember { mutableStateOf<SpaceEntity?>(null) }
    var deleting by remember { mutableStateOf<SpaceEntity?>(null) }
    val countsBySpace = remember(entries) { entries.groupingBy { it.spaceId }.eachCount() }
    val context = LocalContext.current
    val reduceMotion =
        remember(context) {
            runCatching {
                Settings.Global.getFloat(
                    context.contentResolver,
                    Settings.Global.ANIMATOR_DURATION_SCALE,
                    1f,
                ) == 0f
            }.getOrDefault(false)
        }
    val introProgress =
        remember { Animatable(if (hasPlayedIntro || reduceMotion) 1f else 0f) }
    val gridState = rememberLazyGridState()
    LaunchedEffect(hasPlayedIntro, reduceMotion) {
        if (!hasPlayedIntro && !reduceMotion) {
            introProgress.animateTo(1f, tween(durationMillis = 360))
            onIntroPlayed()
        } else {
            introProgress.snapTo(1f)
            if (!hasPlayedIntro) onIntroPlayed()
        }
    }
    LaunchedEffect(creating, spaces.size) {
        if (creating) gridState.animateScrollToItem(spaces.size + 1)
    }
    LaunchedEffect(spaces.size) { if (spaces.size < 2) reordering = false }
    BackHandler(enabled = creating) { creating = false }
    BackHandler(enabled = reordering) { reordering = false }

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns =
            when {
                maxWidth >= 840.dp -> 4
                maxWidth >= 600.dp -> 3
                else -> 2
            }
        val compactHeading = maxWidth < 360.dp
        val compactHeight = maxHeight < 650.dp
        Column(Modifier.fillMaxSize()) {
            // Settings shares a real header with the vault badge, rather than
            // floating alone over an oversized, empty hero.
            Row(
                Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    Modifier.weight(1f).padding(end = 8.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    WelcomeBadge()
                }
                if (spaces.size > 1) {
                    IconButton(
                        onClick = {
                            creating = false
                            reordering = !reordering
                        },
                        modifier = Modifier.size(48.dp),
                    ) {
                        Icon(
                            if (reordering) Icons.Default.Check else Icons.Default.SwapVert,
                            contentDescription =
                                if (reordering) "Done reordering spaces" else "Reorder spaces",
                            tint =
                                if (reordering) Color(0xFFA5B4FC)
                                else Color.White.copy(alpha = 0.72f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                IconButton(onClick = onSettings, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = "Settings",
                        tint = Color.White.copy(alpha = 0.72f),
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                state = gridState,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentPadding =
                    PaddingValues(start = 16.dp, end = 16.dp, top = 28.dp, bottom = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "welcome", contentType = "welcome") {
                    Column(
                        Modifier.fillMaxWidth().graphicsLayer {
                            val p = introProgress.value
                            alpha = p
                            val s = 0.97f + 0.03f * p
                            scaleX = s
                            scaleY = s
                            translationY = (1f - p) * 18f
                        }
                    ) {
                        WelcomeHeading(appName, compact = compactHeading)
                        Spacer(Modifier.height(if (compactHeight) 8.dp else 16.dp))
                    }
                }
                itemsIndexed(
                    spaces,
                    key = { _, space -> "space-${space.id}" },
                    contentType = { _, _ -> "space-card" },
                ) { index, space ->
                    val cardModifier =
                        if (index < HOME_INTRO_STAGGER_LIMIT && !hasPlayedIntro && !reduceMotion) {
                            Modifier.animateItem().graphicsLayer {
                                val p = computeIntroCardProgress(introProgress.value, index)
                                alpha = p
                                val s = 0.97f + 0.03f * p
                                scaleX = s
                                scaleY = s
                            }
                        } else {
                            Modifier.animateItem()
                        }
                    SpaceCard(
                        space = space,
                        count = countsBySpace[space.id] ?: 0,
                        modifier = cardModifier,
                        reordering = reordering,
                        canMoveUp = index > 0,
                        canMoveDown = index < spaces.lastIndex,
                        onMoveUp = {
                            onReorder(ReorderLogic.moveItem(spaces.map { it.id }, index, index - 1))
                        },
                        onMoveDown = {
                            onReorder(ReorderLogic.moveItem(spaces.map { it.id }, index, index + 1))
                        },
                        onOpen = { onOpen(space.id) },
                        onEdit = { editing = space },
                        onDelete = { deleting = space },
                    )
                }
                if (!creating) {
                    item(key = "create-space") { NewSpaceCard { creating = true } }
                } else {
                    item(span = { GridItemSpan(maxLineSpan) }, key = "new-space-form") {
                        NewSpaceForm(
                            onCancel = { creating = false },
                            onCreate = { name, description, color, icon ->
                                creating = false
                                onCreate(name, description, color, icon)
                            },
                        )
                    }
                }
            }
        }
    }

    editing?.let { space ->
        SpaceDialog(title = "Edit space", space = space, onDismiss = { editing = null }) {
            name,
            description,
            color,
            icon ->
            onUpdate(space, name, description, color, icon)
            editing = null
        }
    }
    deleting?.let { space ->
        val count = countsBySpace[space.id] ?: 0
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("Delete ${space.name}?") },
            text = {
                Text(
                    "This permanently deletes the space and its $count ${if (count == 1) "entry" else "entries"}. This cannot be undone."
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        deleting = null
                        onDelete(space)
                    }
                ) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun WelcomeBadge() {
    Row(
        Modifier.padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Default.AutoAwesome,
            contentDescription = null,
            tint = Color(0xFFA5B4FC),
            modifier = Modifier.size(14.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            "YOUR ORGANIZED VAULT",
            color = Color.White.copy(alpha = 0.80f),
            fontSize = 11.sp,
            letterSpacing = 2.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun WelcomeHeading(appName: String, compact: Boolean) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            appName.ifBlank { "MyVault" },
            color = Color.White,
            fontSize = if (compact) 36.sp else 42.sp,
            lineHeight = if (compact) 42.sp else 48.sp,
            letterSpacing = (-1).sp,
            fontWeight = FontWeight.Black,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        Spacer(Modifier.height(16.dp))
        Text(
            "Pick a space to jump into, or create a new one. Everything you write stays neatly organized, searchable, and yours.",
            color = Color.White.copy(alpha = 0.62f),
            fontSize = 14.sp,
            lineHeight = 21.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(max = 420.dp),
        )
    }
}

@Composable
private fun SpaceCard(
    space: SpaceEntity,
    count: Int,
    modifier: Modifier = Modifier,
    reordering: Boolean = false,
    canMoveUp: Boolean = false,
    canMoveDown: Boolean = false,
    onMoveUp: () -> Unit = {},
    onMoveDown: () -> Unit = {},
    onOpen: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val badgeTint = remember(space.color) { parseColor(space.color).copy(alpha = 0.2f) }
    Box(modifier.fillMaxWidth()) {
        Surface(
            onClick = { if (!reordering) onOpen() },
            modifier = Modifier.fillMaxWidth().heightIn(min = 136.dp),
            shape = RoundedCornerShape(16.dp),
            color = Color.White.copy(alpha = if (reordering) 0.09f else 0.06f),
            border =
                BorderStroke(
                    1.dp,
                    if (reordering) Color(0xFFA5B4FC).copy(alpha = 0.55f)
                    else Color.White.copy(alpha = 0.10f),
                ),
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Surface(
                    color = badgeTint,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.size(40.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) { Text(space.icon, fontSize = 20.sp) }
                }
                Spacer(Modifier.height(1.dp))
                Text(
                    space.name,
                    color = Color.White,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "$count ${if (count == 1) "entry" else "entries"}",
                    color = Color.White.copy(alpha = 0.55f),
                    fontSize = 12.sp,
                )
                if (reordering) {
                    Row(
                        Modifier.fillMaxWidth().padding(top = 4.dp),
                        horizontalArrangement = Arrangement.End,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        IconButton(
                            onClick = onMoveUp,
                            enabled = canMoveUp,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                Icons.Default.KeyboardArrowUp,
                                contentDescription = "Move ${space.name} earlier",
                                tint =
                                    if (canMoveUp) Color.White
                                    else Color.White.copy(alpha = 0.28f),
                            )
                        }
                        IconButton(
                            onClick = onMoveDown,
                            enabled = canMoveDown,
                            modifier = Modifier.size(48.dp),
                        ) {
                            Icon(
                                Icons.Default.KeyboardArrowDown,
                                contentDescription = "Move ${space.name} later",
                                tint =
                                    if (canMoveDown) Color.White
                                    else Color.White.copy(alpha = 0.28f),
                            )
                        }
                    }
                }
            }
        }
        Box(Modifier.align(Alignment.TopEnd)) {
            if (reordering) {
                Box(Modifier.size(48.dp), contentAlignment = Alignment.Center) {
                    Icon(
                        Icons.Default.DragHandle,
                        contentDescription = null,
                        tint = Color.White.copy(alpha = 0.65f),
                    )
                }
            } else {
                IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) {
                    Icon(
                        Icons.Default.MoreVert,
                        "Options for ${space.name}",
                        tint = Color.White.copy(alpha = 0.65f),
                    )
                }
                DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                    DropdownMenuItem(
                        text = { Text("Edit space") },
                        leadingIcon = { Icon(Icons.Default.Edit, null) },
                        onClick = {
                            menu = false
                            onEdit()
                        },
                    )
                    DropdownMenuItem(
                        text = { Text("Delete space") },
                        leadingIcon = { Icon(Icons.Default.DeleteOutline, null) },
                        onClick = {
                            menu = false
                            onDelete()
                        },
                    )
                }
            }
        }
    }
}

@Composable
private fun NewSpaceCard(onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Surface(
        onClick = onClick,
        modifier =
            Modifier.fillMaxWidth()
                .heightIn(min = 136.dp)
                .semantics { contentDescription = "New space" }
                .drawWithContent {
                    drawContent()
                    drawRoundRect(
                        color = Color.White.copy(alpha = 0.28f),
                        cornerRadius = CornerRadius(16.dp.toPx()),
                        style =
                            Stroke(
                                width = 1.dp.toPx(),
                                pathEffect =
                                    PathEffect.dashPathEffect(
                                        floatArrayOf(6.dp.toPx(), 5.dp.toPx())
                                    ),
                            ),
                    )
                },
        shape = shape,
        color = Color.Transparent,
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Default.Add,
                contentDescription = null,
                tint = Color.White.copy(alpha = 0.65f),
            )
            Spacer(Modifier.height(8.dp))
            Text("New space", color = Color.White.copy(alpha = 0.65f), fontSize = 14.sp)
        }
    }
}

@Composable
private fun NewSpaceForm(
    onCancel: () -> Unit,
    onCreate: (String, String, String, String) -> Unit,
) {
    var name by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var color by rememberSaveable { mutableStateOf(paletteColors.first()) }
    var icon by rememberSaveable { mutableStateOf(spaceIcons.first()) }
    val fieldColors =
        OutlinedTextFieldDefaults.colors(
            focusedTextColor = Color.White,
            unfocusedTextColor = Color.White,
            focusedLabelColor = Color.White.copy(alpha = 0.75f),
            unfocusedLabelColor = Color.White.copy(alpha = 0.6f),
            focusedBorderColor = Color.White.copy(alpha = 0.6f),
            unfocusedBorderColor = Color.White.copy(alpha = 0.2f),
            cursorColor = Color.White,
        )
    Surface(
        modifier = Modifier.fillMaxWidth().animateContentSize(),
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.09f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.15f)),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("Space name") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
            OutlinedTextField(
                value = description,
                onValueChange = { description = it },
                label = { Text("Description (optional)") },
                singleLine = true,
                colors = fieldColors,
                modifier = Modifier.fillMaxWidth(),
            )
            Text("Icon", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
            SpaceIconChoices(icon) { icon = it }
            Text("Color", color = Color.White.copy(alpha = 0.7f), fontSize = 12.sp)
            ColorChoices(color) { color = it }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onCancel) {
                    Text("Cancel", color = Color.White.copy(alpha = 0.7f))
                }
                Spacer(Modifier.width(4.dp))
                Button(
                    onClick = { onCreate(name, description, color, icon) },
                    enabled = name.isNotBlank(),
                ) {
                    Text("Create & enter")
                }
            }
        }
    }
}

@Composable
fun SpaceDialog(
    title: String,
    space: SpaceEntity? = null,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit,
) {
    var name by rememberSaveable(space?.id) { mutableStateOf(space?.name ?: "") }
    var description by rememberSaveable(space?.id) { mutableStateOf(space?.description ?: "") }
    var color by
        rememberSaveable(space?.id) { mutableStateOf(space?.color ?: paletteColors.first()) }
    var icon by rememberSaveable(space?.id) { mutableStateOf(space?.icon ?: "📁") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            SpaceDialogContent(
                name = name,
                description = description,
                color = color,
                icon = icon,
                onNameChange = { name = it },
                onDescriptionChange = { description = it },
                onColorChange = { color = it },
                onIconChange = { icon = it },
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(name, description, color, icon) },
                enabled = name.isNotBlank(),
            ) {
                Text(if (space == null) "Create" else "Save")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } },
    )
}

@Composable
internal fun SpaceDialogContent(
    name: String,
    description: String,
    color: String,
    icon: String,
    onNameChange: (String) -> Unit,
    onDescriptionChange: (String) -> Unit,
    onColorChange: (String) -> Unit,
    onIconChange: (String) -> Unit,
) {
    Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = name,
            onValueChange = onNameChange,
            label = { Text("Space name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = description,
            onValueChange = onDescriptionChange,
            label = { Text("Description (optional)") },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 2,
        )
        Text("Icon", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        SpaceIconChoices(icon) { onIconChange(it) }
        Text("Color", fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        ColorChoices(color, onChoose = onColorChange)
    }
}

@Composable
private fun SpaceIconChoices(selected: String, onChoose: (String) -> Unit) {
    val isCustomSelected = selected.isNotEmpty() && selected !in spaceIcons
    var customEmoji by rememberSaveable(selected) { mutableStateOf(if (isCustomSelected) selected else "") }
    var customError by remember { mutableStateOf(false) }
    var showCustom by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            spaceIcons.forEach { choice ->
                IconButton(
                    onClick = { onChoose(choice) },
                    modifier =
                        Modifier.size(48.dp).semantics {
                            contentDescription = "Space icon $choice"
                            stateDescription =
                                if (selected == choice) "Selected" else "Not selected"
                        },
                ) {
                    Surface(
                        shape = CircleShape,
                        color =
                            if (selected == choice)
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                            else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                    ) {
                        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                            Text(choice, fontSize = 21.sp)
                        }
                    }
                }
            }
            IconButton(
                onClick = { showCustom = true },
                modifier =
                    Modifier.size(48.dp).semantics {
                        contentDescription = "Custom emoji"
                        stateDescription =
                            if (isCustomSelected) "Selected" else "Not selected"
                    },
            ) {
                Surface(
                    shape = CircleShape,
                    color =
                        if (isCustomSelected)
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.24f)
                        else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.7f),
                ) {
                    Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Edit,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
        if (showCustom) {
            Column(
                Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    OutlinedTextField(
                        value = customEmoji,
                        onValueChange = {
                            customEmoji = it
                            customError = false
                        },
                        label = { Text("Type or paste one emoji") },
                        singleLine = true,
                        isError = customError && customEmoji.isNotEmpty(),
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(
                        onClick = {
                            val candidate = customEmoji.trim()
                            if (isSingleGraphemeEmoji(candidate)) {
                                onChoose(candidate)
                                showCustom = false
                                customError = false
                            } else {
                                customError = true
                            }
                        },
                    ) {
                        Text("Apply")
                    }
                }
                if (customError) {
                    Text(
                        "Use exactly one emoji.",
                        color = MaterialTheme.colorScheme.error,
                        fontSize = 12.sp,
                    )
                }
            }
        }
    }
}

@Composable
fun ColorChoices(selected: String, onChoose: (String) -> Unit) {
    var pickerOpen by rememberSaveable { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            paletteColors.forEach { color ->
                ColorSwatchButton(
                    colorHex = color,
                    selected = selected.equals(color, true),
                    onClick = { onChoose(color) },
                )
            }
            CustomColorButton(onClick = { pickerOpen = true })
        }
        if (pickerOpen) {
            ColorPickerDialog(
                initialColor = selected.ifBlank { paletteColors.first() },
                onDismiss = { pickerOpen = false },
                onPick = { picked ->
                    pickerOpen = false
                    onChoose(picked)
                },
            )
        }
    }
}
