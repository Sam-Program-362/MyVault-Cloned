package com.myvault.app.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.IntRect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.offset
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

// ---------------------------------------------------------------------------
// Shared soft rounded-square swatch design language
// ---------------------------------------------------------------------------

/**
 * A soft rounded-square color swatch (~34dp visual inside a 48dp touch target)
 * with a crisp selected ring and checkmark. Used across the accent, space, and
 * tag color pickers so the whole app shares one cohesive swatch aesthetic.
 */
@Composable
internal fun ColorSwatchButton(
    colorHex: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val color = parseColor(colorHex)
    val checkColor = if (color.luminance() > 0.179f) Color(0xFF171717) else Color.White
    IconButton(
        onClick = onClick,
        modifier =
            modifier
                .size(48.dp)
                .semantics {
                    contentDescription = "Color $colorHex"
                    stateDescription = if (selected) "Selected" else "Not selected"
                },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = color,
                modifier = Modifier.size(34.dp),
                border =
                if (selected)
                    BorderStroke(2.5.dp, MaterialTheme.colorScheme.primary)
                else
                    null,
            ) {
                if (selected) {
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

/** Trigger that opens the HSV/HUE color picker; renders as a soft rounded square. */
@Composable
internal fun CustomColorButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    IconButton(
        onClick = onClick,
        modifier =
            modifier
                .size(48.dp)
                .semantics { contentDescription = "Pick a custom color" },
    ) {
        Surface(
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.surfaceVariant,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.size(34.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.Default.Palette,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp),
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// HSV <-> #RRGGBB color math (pure, unit-testable)
// ---------------------------------------------------------------------------

fun hexToRgb(hex: String): Triple<Int, Int, Int> {
    val clean = sanitizeHexColor(hex)
    val r = clean.substring(1, 3).toInt(16)
    val g = clean.substring(3, 5).toInt(16)
    val b = clean.substring(5, 7).toInt(16)
    return Triple(r, g, b)
}

fun rgbToHex(r: Int, g: Int, b: Int): String {
    val clamp: (Int) -> Int = { it.coerceIn(0, 255) }
    return "#%02X%02X%02X".format(clamp(r), clamp(g), clamp(b))
}

/** Converts a `#RRGGBB` string to `[hue (0..360), saturation (0..1), value (0..1)]`. */
fun hexToHsv(hex: String): FloatArray {
    val (r, g, b) = hexToRgb(hex)
    val rf = r / 255f
    val gf = g / 255f
    val bf = b / 255f
    val max = maxOf(rf, gf, bf)
    val min = minOf(rf, gf, bf)
    val delta = max - min
    val saturation = if (max == 0f) 0f else delta / max
    val value = max
    val hue: Float =
        if (delta == 0f) {
            0f
        } else {
            val raw =
                when {
                    max == rf -> ((gf - bf) / delta) % 6f
                    max == gf -> ((bf - rf) / delta) + 2f
                    else -> ((rf - gf) / delta) + 4f
                }
            val h = raw * 60f
            if (h < 0f) h + 360f else h
        }
    return floatArrayOf(hue, saturation, value)
}

/** Converts `[hue, saturation, value]` back to a `#RRGGBB` string. */
fun hsvToHex(h: Float, s: Float, v: Float): String {
    val hh = h.coerceIn(0f, 360f)
    val ss = s.coerceIn(0f, 1f)
    val vv = v.coerceIn(0f, 1f)
    val chroma = vv * ss
    val x = chroma * (1f - abs((hh / 60f) % 2f - 1f))
    val m = vv - chroma
    val (r, g, b) =
        when {
            hh < 60f -> Triple(chroma, x, 0f)
            hh < 120f -> Triple(x, chroma, 0f)
            hh < 180f -> Triple(0f, chroma, x)
            hh < 240f -> Triple(0f, x, chroma)
            hh < 300f -> Triple(x, 0f, chroma)
            else -> Triple(chroma, 0f, x)
        }
    return rgbToHex(
        ((r + m) * 255f).roundToInt().coerceIn(0, 255),
        ((g + m) * 255f).roundToInt().coerceIn(0, 255),
        ((b + m) * 255f).roundToInt().coerceIn(0, 255),
    )
}

/** WCAG 2.x contrast ratio between [fg] and [bg], in the range 1..21. */
fun wcagContrastRatio(fg: Color, bg: Color): Float {
    val l1 = relativeLuminance(fg)
    val l2 = relativeLuminance(bg)
    val lighter = maxOf(l1, l2)
    val darker = minOf(l1, l2)
    return (lighter + 0.05f) / (darker + 0.05f)
}

private fun relativeLuminance(c: Color): Float {
    val r = linearizeChannel(c.red)
    val g = linearizeChannel(c.green)
    val b = linearizeChannel(c.blue)
    return 0.2126f * r + 0.7152f * g + 0.0722f * b
}

private fun linearizeChannel(channel: Float): Float =
    if (channel <= 0.03928f) channel / 12.92f
    else ((channel + 0.055f) / 1.055f).pow(2.4f)

// ---------------------------------------------------------------------------
// HSV/HUE color picker
// ---------------------------------------------------------------------------

/**
 * Zero-dependency HSV/HUE color picker: a 2D Saturation/Value gradient with a
 * draggable crosshair thumb, a 1D Hue spectrum slider with a draggable
 * indicator, a live preview swatch, a synced `#RRGGBB` hex field, and a subtle
 * WCAG contrast readout against light and dark backgrounds.
 */
@Composable
fun ColorPickerDialog(
    initialColor: String,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    var color by rememberSaveable(initialColor) { mutableStateOf(sanitizeHexColor(initialColor)) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pick a color") },
        text = { ColorPickerContent(color = color, onColorChange = { color = it }) },
        confirmButton = {
            TextButton(onClick = { onPick(color) }, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Pick")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("Cancel")
            }
        },
    )
}

@Composable
fun ColorPickerContent(
    color: String,
    onColorChange: (String) -> Unit,
) {
    val safeColor = sanitizeHexColor(color)
    val hsv = remember(safeColor) { hexToHsv(safeColor) }
    val hue = hsv[0]
    val saturation = hsv[1]
    val value = hsv[2]

    var hexDraft by remember { mutableStateOf(safeColor) }
    LaunchedEffect(safeColor) { hexDraft = safeColor }

    var svSize by remember { mutableStateOf(IntSize.Zero) }
    var hueSize by remember { mutableStateOf(IntSize.Zero) }

    val svImage = remember(hue) { buildSvImage(hue) }
    val hueImage = remember { buildHueImage() }

    Column(
        Modifier.fillMaxWidth().padding(4.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // 2D Saturation / Value gradient.
        Box(
            Modifier.fillMaxWidth()
                .height(180.dp)
                .clip(RoundedCornerShape(12.dp)),
        ) {
            Canvas(
                Modifier
                    .fillMaxSize()
                    .onSizeChanged { svSize = it.size }
                    .pointerInput(svSize) {
                        detectDragGestures { change, _ ->
                            val w = svSize.width.coerceAtLeast(1)
                            val h = svSize.height.coerceAtLeast(1)
                            val ns = (change.position.x / w).coerceIn(0f, 1f)
                            val nv = 1f - (change.position.y / h).coerceIn(0f, 1f)
                            onColorChange(hsvToHex(hue, ns, nv))
                            change.consume()
                        }
                    },
            ) {
                drawImage(svImage, dst = IntRect(0, 0, size.width, size.height))
            }
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            x = ((saturation * svSize.width) - 11.dp.toPx() / 2).roundToInt(),
                            y = (((1f - value) * svSize.height) - 11.dp.toPx() / 2).roundToInt(),
                        )
                    },
            ) {
                Surface(
                    shape = CircleShape,
                    color = Color.White,
                    border = BorderStroke(2.5.dp, Color.Black.copy(alpha = 0.35f)),
                    modifier = Modifier.size(22.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Surface(
                            shape = CircleShape,
                            color = parseColor(safeColor),
                            modifier = Modifier.size(11.dp),
                        ) { }
                    }
                }
            }
        }

        // 1D Hue spectrum slider.
        Box(
            Modifier.fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(vertical = 6.dp),
        ) {
            Canvas(
                Modifier
                    .fillMaxWidth()
                    .height(24.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .onSizeChanged { hueSize = it.size }
                    .pointerInput(hueSize) {
                        detectDragGestures { change, _ ->
                            val w = hueSize.width.coerceAtLeast(1)
                            val nh = ((change.position.x / w).coerceIn(0f, 1f)) * 360f
                            onColorChange(hsvToHex(nh, saturation, value))
                            change.consume()
                        }
                    },
            ) {
                drawImage(hueImage, dst = IntRect(0, 0, size.width, size.height))
            }
            Box(
                Modifier
                    .align(Alignment.TopStart)
                    .offset {
                        IntOffset(
                            x = ((hue / 360f) * hueSize.width - 9.dp.toPx() / 2).roundToInt(),
                            y = (hueSize.height - 18.dp.toPx()) / 2,
                        )
                    },
            ) {
                Surface(
                    shape = RoundedCornerShape(5.dp),
                    color = Color.White,
                    border = BorderStroke(2.dp, Color.Black.copy(alpha = 0.3f)),
                    modifier = Modifier.size(width = 16.dp, height = 18.dp),
                ) { }
            }
        }

        // Live preview + synced hex input.
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = parseColor(safeColor),
                modifier = Modifier.size(34.dp),
            ) { }
            OutlinedTextField(
                value = hexDraft,
                onValueChange = {
                    hexDraft = it
                    if (HEX_COLOR_REGEX.matches(it.trim())) onColorChange(it.trim())
                },
                label = { Text("#RRGGBB") },
                singleLine = true,
                isError = hexDraft.isNotEmpty() && !HEX_COLOR_REGEX.matches(hexDraft.trim()),
                modifier = Modifier.weight(1f),
            )
        }

        val contrastLight = wcagContrastRatio(parseColor(safeColor), Color.White)
        val contrastDark = wcagContrastRatio(parseColor(safeColor), Color(0xFF121212))
        Text(
            "Aa  ${"%.2f".format(contrastLight)}:1 light · ${"%.2f".format(contrastDark)}:1 dark",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

private fun buildSvImage(hue: Float): ImageBitmap {
    val w = 256
    val h = 256
    return ImageBitmap(w, h).apply {
        for (x in 0 until w) {
            val sat = x / 255f
            for (y in 0 until h) {
                val value = 1f - (y / 255f)
                setPixel(x, y, Color.hsv(hue, sat, value).toArgb())
            }
        }
    }
}

private fun buildHueImage(): ImageBitmap {
    val w = 256
    return ImageBitmap(w, 1).apply {
        for (x in 0 until w) {
            setPixel(x, 0, Color.hsv((x / 255f) * 360f, 1f, 1f).toArgb())
        }
    }
}
