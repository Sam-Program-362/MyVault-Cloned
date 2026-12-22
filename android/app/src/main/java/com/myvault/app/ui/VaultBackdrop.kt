package com.myvault.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import coil.size.Precision
import com.myvault.app.data.AppSettings
import com.myvault.app.data.MediaFiles

private const val WALLPAPER_MAX_WIDTH_PX = 1080
private const val WALLPAPER_MAX_HEIGHT_PX = 1920

/** The web's subtle accent glows, or a user's locally stored wallpaper, behind native screens. */
@Composable
fun VaultBackdrop(settings: AppSettings, dark: Boolean, splash: Boolean) {
    val isDark = dark || splash
    val base = if (isDark) Color(0xFF191918) else Color(0xFFF6F5F2)
    val accent = remember(settings.accent) { parseColor(settings.accent) }
    val wallpaper =
        settings.wallpaperUri.takeIf { settings.wallpaperEnabled && !it.isNullOrBlank() }
    val blurDp = settings.wallpaperBlur.coerceIn(0, 20).dp
    val opacity = settings.wallpaperOpacity.coerceIn(0, 100) / 100f

    // Isolate the static backdrop onto its own graphics layer so foreground
    // LazyVerticalGrid / LazyColumn scrolling never forces per-frame re-blurring.
    Box(Modifier.fillMaxSize().background(base)) {
        if (wallpaper == null) {
            Canvas(Modifier.fillMaxSize()) {
                val radius = maxOf(size.width, size.height) * 0.65f
                val glowAlpha = if (isDark) 0.16f else 0.08f
                drawRect(
                    brush =
                        Brush.radialGradient(
                            colors = listOf(accent.copy(alpha = glowAlpha), Color.Transparent),
                            center = Offset(size.width * 0.2f, size.height * 0.2f),
                            radius = radius,
                        )
                )
                drawRect(
                    brush =
                        Brush.radialGradient(
                            colors =
                                listOf(accent.copy(alpha = glowAlpha * 0.65f), Color.Transparent),
                            center = Offset(size.width * 0.8f, 0f),
                            radius = radius * 0.9f,
                        )
                )
            }
        } else {
            val context = LocalContext.current
            val wallpaperRequest =
                remember(wallpaper, context) {
                    ImageRequest.Builder(context)
                        .data(MediaFiles.displayModel(wallpaper))
                        .size(WALLPAPER_MAX_WIDTH_PX, WALLPAPER_MAX_HEIGHT_PX)
                        .precision(Precision.INEXACT)
                        .crossfade(false)
                        .build()
                }
            val wallpaperModifier =
                Modifier.fillMaxSize()
                    .graphicsLayer {
                        this.alpha = opacity
                        compositingStrategy = CompositingStrategy.Offscreen
                    }
                    .let { mod -> if (blurDp > 0.dp) mod.blur(blurDp) else mod }
            AsyncImage(
                model = wallpaperRequest,
                contentDescription = null,
                modifier = wallpaperModifier,
                contentScale = ContentScale.Crop,
            )
            Box(
                Modifier.fillMaxSize()
                    .background(
                        if (isDark) Color.Black.copy(alpha = 0.4f)
                        else Color.White.copy(alpha = 0.3f)
                    )
            )
            // Protect system-bar icon contrast even over an extreme wallpaper without
            // introducing an opaque status/navigation strip or device-specific heights.
            val edge =
                if (isDark) Color.Black.copy(alpha = 0.48f) else Color.White.copy(alpha = 0.65f)
            val edgeBrush =
                remember(edge) {
                    Brush.verticalGradient(
                        0f to edge,
                        0.25f to Color.Transparent,
                        0.75f to Color.Transparent,
                        1f to edge,
                    )
                }
            Box(Modifier.fillMaxSize().background(edgeBrush))
        }
    }
}
