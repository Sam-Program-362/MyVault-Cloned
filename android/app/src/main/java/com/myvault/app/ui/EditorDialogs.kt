package com.myvault.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.myvault.app.data.TagEntity
import com.myvault.app.data.TagIdentity

internal val tagPaletteColors =
    listOf(
        "#4F46E5",
        "#DB2777",
        "#B45309",
        "#047857",
        "#0E7490",
        "#7C3AED",
        "#DC2626",
        "#0369A1",
    )

@Composable
fun TagColorChoices(selected: String, onChoose: (String) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        tagPaletteColors.chunked(4).forEach { rowColors ->
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                rowColors.forEach { hex ->
                    val swatch = parseColor(hex)
                    val isSelected = selected.equals(hex, ignoreCase = true)
                    val checkColor =
                        if (swatch.luminance() > 0.25f) Color(0xFF111111) else Color.White
                    IconButton(
                        onClick = { onChoose(hex) },
                        modifier =
                            Modifier.size(48.dp).semantics {
                                contentDescription = "Tag color $hex"
                                stateDescription = if (isSelected) "Selected" else "Not selected"
                            },
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = swatch,
                            modifier = Modifier.size(32.dp),
                        ) {
                            if (isSelected) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        Icons.Default.Check,
                                        contentDescription = null,
                                        tint = checkColor,
                                        modifier = Modifier.size(18.dp),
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

@Composable
fun TagScopeBadge(
    isGlobal: Boolean,
    spaceName: String? = null,
    modifier: Modifier = Modifier,
) {
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val containerColor =
        if (isGlobal) {
            if (isDark) Color(0xFF312E81) else Color(0xFFE0E7FF)
        } else {
            if (isDark) Color(0xFF064E3B) else Color(0xFFD1FAE5)
        }
    val contentColor =
        if (isGlobal) {
            if (isDark) Color(0xFFC7D2FE) else Color(0xFF3730A3)
        } else {
            if (isDark) Color(0xFFA7F3D0) else Color(0xFF065F46)
        }
    val label =
        if (isGlobal) "Global"
        else if (!spaceName.isNullOrBlank()) "Local · $spaceName"
        else "Local"
    Surface(
        color = containerColor,
        shape = RoundedCornerShape(6.dp),
        modifier = modifier,
    ) {
        Text(
            text = label,
            color = contentColor,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
        )
    }
}

@Composable
fun TagPickerDialog(
    tags: List<TagEntity>,
    selected: List<TagEntity>,
    currentSpaceId: String? = null,
    currentSpaceName: String? = null,
    onDismiss: () -> Unit,
    onSelect: (TagEntity) -> Unit,
    onCreate: (String, String, Boolean, String?) -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add tag") },
        text = {
            TagPickerContent(
                tags = tags,
                selected = selected,
                currentSpaceId = currentSpaceId,
                currentSpaceName = currentSpaceName,
                onSelect = onSelect,
                onCreate = onCreate,
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Done")
            }
        },
    )
}

@Composable
fun TagPickerContent(
    tags: List<TagEntity>,
    selected: List<TagEntity>,
    currentSpaceId: String? = null,
    currentSpaceName: String? = null,
    initialQuery: String = "",
    onSelect: (TagEntity) -> Unit,
    onCreate: (String, String, Boolean, String?) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var color by rememberSaveable { mutableStateOf(tagPaletteColors.first()) }
    var reusable by rememberSaveable { mutableStateOf(true) }
    var localScopeSelected by rememberSaveable(currentSpaceId) { mutableStateOf(false) }

    val visibleTags = TagIdentity.visibleForSpace(tags, currentSpaceId)
    val queryKey = TagIdentity.normalizeKey(query)
    val available =
        visibleTags
            .filter { tag -> selected.none { it.id == tag.id } }
            .filter {
                if (queryKey.isEmpty()) it.reusable
                else it.normalizedKey.contains(queryKey) || it.name.contains(query.trim())
            }
            .take(8)

    val chosenSpaceId = if (localScopeSelected && currentSpaceId != null) currentSpaceId else null
    val chosenScopeKey = TagIdentity.scopeKey(chosenSpaceId)
    val exactInChosenScope =
        queryKey.isNotEmpty() &&
            tags.any { it.scopeKey == chosenScopeKey && it.normalizedKey == queryKey }

    Column(
        Modifier.verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            label = { Text("Find or create a tag") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
        )
        if (available.isEmpty()) {
            Text(
                "No matching tags.",
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                fontSize = 13.sp,
            )
        } else {
            Text(
                if (queryKey.isEmpty()) "Suggested tags" else "Existing tags",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            available.forEach { tag ->
                Row(
                    Modifier.fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable { onSelect(tag) }
                        .padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(color = parseColor(tag.color), shape = MaterialTheme.shapes.small) {
                        Text(
                            tag.name,
                            color = parseColor(tag.textColor, Color.White),
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    TagScopeBadge(
                        isGlobal = tag.isGlobal,
                        spaceName = if (tag.isGlobal) null else currentSpaceName,
                    )
                    if (!tag.reusable) {
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "One-off",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            fontSize = 12.sp,
                        )
                    }
                }
            }
        }
        if (queryKey.isNotEmpty()) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.2f))
            if (currentSpaceId != null) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        "Tag scope",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        "Global shows in all spaces · Local stays in ${currentSpaceName?.takeIf { it.isNotBlank() } ?: "this space"}",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !localScopeSelected,
                        onClick = { localScopeSelected = false },
                        label = { Text("Global") },
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors =
                            FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF4F46E5),
                                selectedLabelColor = Color.White,
                            ),
                    )
                    FilterChip(
                        selected = localScopeSelected,
                        onClick = { localScopeSelected = true },
                        label = {
                            Text(
                                currentSpaceName?.takeIf { it.isNotBlank() }?.let { "Local · $it" }
                                    ?: "This space",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        },
                        modifier = Modifier.heightIn(min = 48.dp),
                        colors =
                            FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color(0xFF047857),
                                selectedLabelColor = Color.White,
                            ),
                    )
                }
            }
            if (exactInChosenScope) {
                Text(
                    "A matching tag already exists in this scope.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontSize = 12.sp,
                )
            } else {
                Text(
                    "Create “${TagIdentity.normalizeDisplayName(query)}”",
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 14.sp,
                )
                TagColorChoices(color) { color = it }
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = reusable,
                        onCheckedChange = { reusable = it },
                        colors =
                            CheckboxDefaults.colors(
                                checkedColor = Color(0xFF4F46E5),
                                checkmarkColor = Color.White,
                            ),
                        modifier =
                            Modifier.semantics { contentDescription = "Save tag for future entries" },
                    )
                    Text("Save for future entries", fontSize = 13.sp)
                }
                Button(
                    onClick = { onCreate(query, color, reusable, chosenSpaceId) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF4F46E5),
                            contentColor = Color.White,
                        ),
                ) {
                    Text("Create & add tag", fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
