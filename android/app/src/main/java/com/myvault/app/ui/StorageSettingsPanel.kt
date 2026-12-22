package com.myvault.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Wallpaper
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.SubcomposeAsyncImage
import com.myvault.app.data.MediaFiles
import com.myvault.app.data.MediaUsageRef
import com.myvault.app.data.StoredMediaItem

@Composable
fun StorageSettingsPanel(
    items: List<StoredMediaItem>,
    onDeleteItem: (StoredMediaItem) -> Unit,
    onCleanupUnused: () -> Unit,
    modifier: Modifier = Modifier,
    onOpenEntry: (String) -> Unit = {},
) {
    var inspectingItem by remember { mutableStateOf<StoredMediaItem?>(null) }
    var confirmDeleteItem by remember { mutableStateOf<StoredMediaItem?>(null) }
    val totalBytes = remember(items) { items.sumOf { it.sizeBytes } }
    val inUseItems = remember(items) { items.filter { it.inUse } }
    val unusedItems = remember(items) { items.filterNot { it.inUse } }
    val unusedBytes = remember(unusedItems) { unusedItems.sumOf { it.sizeBytes } }
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
    val primaryBadgeFg = if (isDark) Color(0xFFA5B4FC) else Color(0xFF4338CA)
    val unusedBadgeFg = if (isDark) Color(0xFFF59E0B) else Color(0xFF9A3412)
    val unusedKpiColor = if (isDark) Color(0xFFF59E0B) else Color(0xFFB45309)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        // Summary card
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(12.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.18f)),
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Private App Storage",
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Surface(
                        shape = RoundedCornerShape(6.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    ) {
                        Text(
                            text = "On-device",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = primaryBadgeFg,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    StorageMetricCell(
                        label = "Total",
                        value = MediaFiles.formatFileSize(totalBytes),
                        subtext = "${items.size} ${if (items.size == 1) "file" else "files"}",
                        modifier = Modifier.weight(1f),
                    )
                    StorageMetricCell(
                        label = "In use",
                        value = "${inUseItems.size}",
                        subtext = MediaFiles.formatFileSize(inUseItems.sumOf { it.sizeBytes }),
                        modifier = Modifier.weight(1f),
                    )
                    StorageMetricCell(
                        label = "Unused",
                        value = "${unusedItems.size}",
                        subtext = MediaFiles.formatFileSize(unusedBytes),
                        highlightColor = if (unusedItems.isNotEmpty()) unusedKpiColor else null,
                        modifier = Modifier.weight(1f),
                    )
                }

                Button(
                    onClick = onCleanupUnused,
                    enabled = unusedItems.isNotEmpty(),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    colors =
                        ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF4F46E5),
                            contentColor = Color.White,
                        ),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CleaningServices,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text =
                            if (unusedItems.isNotEmpty())
                                "Clean up ${unusedItems.size} unused (${MediaFiles.formatFileSize(unusedBytes)})"
                            else "No unused images to clean up",
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        Text(
            text =
                "Images added as covers, wallpapers, or note attachments are copied privately into MyVault. Tap any image to inspect where it is used.",
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            fontSize = 12.5.sp,
            lineHeight = 18.sp,
        )

        if (items.isEmpty()) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(12.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
            ) {
                Column(
                    modifier = Modifier.fillMaxWidth().padding(vertical = 28.dp, horizontal = 20.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.PhotoLibrary,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.65f),
                        modifier = Modifier.size(28.dp),
                    )
                    Text(
                        text = "No private images stored yet",
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Covers, wallpapers, and embedded note images will appear here.",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline.copy(alpha = 0.14f))
            Text(
                text = "Stored images",
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items.forEach { item ->
                    StoredMediaRow(
                        item = item,
                        primaryBadgeFg = primaryBadgeFg,
                        unusedBadgeFg = unusedBadgeFg,
                        onInspectClick = { inspectingItem = item },
                        onDeleteClick = {
                            if (item.inUse) confirmDeleteItem = item else onDeleteItem(item)
                        },
                    )
                }
            }
        }
    }

    inspectingItem?.let { item ->
        ImageUsageDetailsDialog(
            item = item,
            primaryBadgeFg = primaryBadgeFg,
            unusedBadgeFg = unusedBadgeFg,
            onDismiss = { inspectingItem = null },
            onOpenEntry = { entryId ->
                inspectingItem = null
                onOpenEntry(entryId)
            },
            onRequestDelete = {
                inspectingItem = null
                if (item.inUse) confirmDeleteItem = item else onDeleteItem(item)
            },
        )
    }

    confirmDeleteItem?.let { item ->
        DeleteInUseImageDialog(
            item = item,
            onDismiss = { confirmDeleteItem = null },
            onConfirmDelete = {
                confirmDeleteItem = null
                onDeleteItem(item)
            },
        )
    }
}

@Composable
private fun ImageUsageDetailsDialog(
    item: StoredMediaItem,
    primaryBadgeFg: Color,
    unusedBadgeFg: Color,
    onDismiss: () -> Unit,
    onOpenEntry: (String) -> Unit,
    onRequestDelete: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = item.fileName,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
            )
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .height(150.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center,
                ) {
                    SubcomposeAsyncImage(
                        model = remember(item.uri) { MediaFiles.displayModel(item.uri) },
                        contentDescription = item.fileName,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxWidth().height(150.dp).clip(RoundedCornerShape(10.dp)),
                        error = {
                            Icon(
                                imageVector = Icons.Rounded.Image,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                modifier = Modifier.size(32.dp),
                            )
                        },
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    val badgeBg =
                        if (item.inUse) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        else Color(0xFFD97706).copy(alpha = 0.14f)
                    val badgeFg = if (item.inUse) primaryBadgeFg else unusedBadgeFg
                    Surface(shape = RoundedCornerShape(5.dp), color = badgeBg) {
                        Text(
                            text = item.usageLabel,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp),
                        )
                    }
                    Text(
                        text = MediaFiles.formatFileSize(item.sizeBytes),
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                if (item.usedAsWallpaper) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(8.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Wallpaper,
                                contentDescription = null,
                                tint = primaryBadgeFg,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Used as app background wallpaper",
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                    }
                }

                if (item.usages.isNotEmpty()) {
                    Text(
                        text = "Referenced in ${item.usages.size} ${if (item.usages.size == 1) "entry" else "entries"}",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        item.usages.forEach { usage ->
                            UsageEntryRow(
                                usage = usage,
                                primaryBadgeFg = primaryBadgeFg,
                                onClick = { onOpenEntry(usage.entryId) },
                            )
                        }
                    }
                } else if (!item.usedAsWallpaper) {
                    Text(
                        text = "Not referenced by any entry or wallpaper. Safe to delete.",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Close")
            }
        },
        dismissButton = {
            TextButton(onClick = onRequestDelete, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        },
    )
}

@Composable
private fun UsageEntryRow(
    usage: MediaUsageRef,
    primaryBadgeFg: Color,
    onClick: () -> Unit,
) {
    Surface(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .clickable(role = Role.Button, onClick = onClick),
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = usage.entryTitle,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = usage.spaceName,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Surface(
                        shape = RoundedCornerShape(4.dp),
                        color = MaterialTheme.colorScheme.primary.copy(alpha = 0.12f),
                    ) {
                        Text(
                            text = usage.roleLabel,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Medium,
                            color = primaryBadgeFg,
                            modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp),
                        )
                    }
                }
            }
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = "Open ${usage.entryTitle}",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun DeleteInUseImageDialog(
    item: StoredMediaItem,
    onDismiss: () -> Unit,
    onConfirmDelete: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Delete image in use?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (item.usedAsWallpaper || item.usages.isNotEmpty()) {
                    Text(
                        text = "This image is currently used in:",
                        fontSize = 13.sp,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (item.usedAsWallpaper) {
                            Text(
                                text = "• App background wallpaper",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                        }
                        item.usages.take(5).forEach { usage ->
                            Text(
                                text = "• ${usage.entryTitle} (${usage.roleLabel})",
                                fontSize = 12.5.sp,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        if (item.usages.size > 5) {
                            Text(
                                text = "• …and ${item.usages.size - 5} more entries",
                                fontSize = 12.5.sp,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        text =
                            "Deleting it permanently removes the file from private app storage and leaves broken image links in those places.",
                        fontSize = 12.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        lineHeight = 18.sp,
                    )
                } else {
                    Text(
                        "This image is currently referenced (${item.usageLabel.lowercase()}). Deleting it will remove the file permanently from private app storage."
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = onConfirmDelete,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Delete", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.heightIn(min = 48.dp),
            ) {
                Text("Cancel")
            }
        },
    )
}

@Composable
private fun StorageMetricCell(
    label: String,
    value: String,
    subtext: String,
    modifier: Modifier = Modifier,
    highlightColor: Color? = null,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.14f)),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = value,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = highlightColor ?: MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtext,
                fontSize = 11.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun StoredMediaRow(
    item: StoredMediaItem,
    primaryBadgeFg: Color,
    unusedBadgeFg: Color,
    onInspectClick: () -> Unit,
    onDeleteClick: () -> Unit,
) {
    val usagePreview =
        remember(item.usages, item.usedAsWallpaper) {
            when {
                item.usages.isNotEmpty() -> {
                    val first = item.usages.first().entryTitle
                    if (item.usages.size == 1) first else "$first +${item.usages.size - 1} more"
                }
                item.usedAsWallpaper -> "App background wallpaper"
                else -> null
            }
        }
    Surface(
        modifier =
            Modifier.fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .clickable(role = Role.Button, onClick = onInspectClick),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.16f)),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(start = 10.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier =
                    Modifier.size(48.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                SubcomposeAsyncImage(
                    model = remember(item.uri) { MediaFiles.displayModel(item.uri) },
                    contentDescription = item.fileName,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.size(48.dp).clip(RoundedCornerShape(8.dp)),
                    error = {
                        Icon(
                            imageVector = Icons.Rounded.Image,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                            modifier = Modifier.size(20.dp),
                        )
                    },
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = item.fileName,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    val badgeBg =
                        if (item.inUse) MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)
                        else Color(0xFFD97706).copy(alpha = 0.14f)
                    val badgeFg = if (item.inUse) primaryBadgeFg else unusedBadgeFg
                    Surface(shape = RoundedCornerShape(5.dp), color = badgeBg) {
                        Text(
                            text = item.usageLabel,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Medium,
                            color = badgeFg,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                        )
                    }
                    Text(
                        text = MediaFiles.formatFileSize(item.sizeBytes),
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (usagePreview != null) {
                    Text(
                        text = usagePreview,
                        fontSize = 11.5.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            IconButton(
                onClick = onDeleteClick,
                modifier = Modifier.size(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.DeleteOutline,
                    contentDescription = "Delete ${item.fileName}",
                    tint =
                        if (item.inUse) MaterialTheme.colorScheme.onSurfaceVariant
                        else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
    }
}
