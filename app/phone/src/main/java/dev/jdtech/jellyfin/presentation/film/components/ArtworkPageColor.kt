package dev.jdtech.jellyfin.presentation.film.components

import android.graphics.Bitmap
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.material3.ColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Harmonious page and action colours derived from an item's backdrop artwork. */
data class ArtworkColors(
    val pageColor: Color,
    val surfaceContainer: Color,
    val surfaceContainerHigh: Color,
    val primary: Color,
    val onPrimary: Color,
    val secondaryContainer: Color,
    val onSecondaryContainer: Color,
)

/**
 * Samples the lower 40% of [bitmap] (where the backdrop meets the fade) and derives a readable
 * [ArtworkColors] palette for [darkTheme].
 */
fun extractArtworkColors(bitmap: Bitmap, darkTheme: Boolean): ArtworkColors {
    val width = bitmap.width
    val height = bitmap.height
    if (width <= 0 || height <= 0) {
        return deriveArtworkColors(0xFF1A1C24.toInt(), darkTheme)
    }

    val startY = (height * 0.60f).toInt().coerceIn(0, height - 1)
    val cols = min(24, width)
    val rows = min(12, height - startY)
    val stepX = max(1, width / cols)
    val stepY = max(1, (height - startY) / rows)

    var rSum = 0.0
    var gSum = 0.0
    var bSum = 0.0
    var weightSum = 0.0

    var y = startY
    while (y < height) {
        var x = 0
        while (x < width) {
            val pixel = bitmap.getPixel(x, y)
            val a = (pixel ushr 24) and 0xFF
            if (a > 128) {
                val r = (pixel ushr 16) and 0xFF
                val g = (pixel ushr 8) and 0xFF
                val b = pixel and 0xFF
                // Slightly weight pixels with colour over pure black/white so the page picks up the
                // artwork's mood without being washed out by dark letterbox bars.
                val chroma = max(r, max(g, b)) - min(r, min(g, b))
                val weight = 1.0 + (chroma / 255.0) * 1.5
                rSum += r * weight
                gSum += g * weight
                bSum += b * weight
                weightSum += weight
            }
            x += stepX
        }
        y += stepY
    }

    if (weightSum <= 0.0) {
        return deriveArtworkColors(0xFF1A1C24.toInt(), darkTheme)
    }

    val avgR = (rSum / weightSum).roundToInt().coerceIn(0, 255)
    val avgG = (gSum / weightSum).roundToInt().coerceIn(0, 255)
    val avgB = (bSum / weightSum).roundToInt().coerceIn(0, 255)
    val sampledArgb = (0xFF shl 24) or (avgR shl 16) or (avgG shl 8) or avgB
    return deriveArtworkColors(sampledArgb, darkTheme)
}

/**
 * Pure colour derivation from a sampled ARGB colour into readable light/dark page, surface, and
 * button colours.
 */
fun deriveArtworkColors(sampledArgb: Int, darkTheme: Boolean): ArtworkColors {
    val (hue, sat, light) = rgbToHsl(sampledArgb)
    val isNeutral = sat < 0.08f
    val pageSat = if (isNeutral) sat.coerceAtMost(0.06f) else sat.coerceIn(0.14f, 0.38f)
    val buttonSat = if (isNeutral) sat.coerceAtMost(0.08f) else sat.coerceIn(0.40f, 0.68f)

    return if (darkTheme) {
        val pageLightness = light.coerceIn(0.11f, 0.18f)
        val page = hslToColor(hue, pageSat, pageLightness)
        val container = hslToColor(hue, pageSat, (pageLightness + 0.06f).coerceAtMost(0.26f))
        val containerHigh = hslToColor(hue, pageSat, (pageLightness + 0.11f).coerceAtMost(0.32f))
        val primary = hslToColor(hue, buttonSat, 0.76f)
        val onPrimary = Color(0xFF111216)
        val secondaryContainer = hslToColor(hue, (pageSat + 0.08f).coerceAtMost(0.45f), 0.25f)
        val onSecondaryContainer = Color(0xFFF3F4F8)
        ArtworkColors(
            pageColor = page,
            surfaceContainer = container,
            surfaceContainerHigh = containerHigh,
            primary = primary,
            onPrimary = onPrimary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
        )
    } else {
        val pageLightness = light.coerceIn(0.86f, 0.93f)
        val page = hslToColor(hue, pageSat, pageLightness)
        val container = hslToColor(hue, pageSat, (pageLightness - 0.05f).coerceAtLeast(0.78f))
        val containerHigh = hslToColor(hue, pageSat, (pageLightness - 0.09f).coerceAtLeast(0.72f))
        val primary = hslToColor(hue, buttonSat, 0.30f)
        val onPrimary = Color(0xFFFFFFFF)
        val secondaryContainer = hslToColor(hue, (pageSat + 0.08f).coerceAtMost(0.45f), 0.80f)
        val onSecondaryContainer = Color(0xFF14151A)
        ArtworkColors(
            pageColor = page,
            surfaceContainer = container,
            surfaceContainerHigh = containerHigh,
            primary = primary,
            onPrimary = onPrimary,
            secondaryContainer = secondaryContainer,
            onSecondaryContainer = onSecondaryContainer,
        )
    }
}

@Composable
fun rememberArtworkColorScheme(extracted: ArtworkColors?, baseScheme: ColorScheme): ColorScheme {
    val animSpec = tween<Color>(durationMillis = 350)
    val pageColor by
        animateColorAsState(extracted?.pageColor ?: baseScheme.background, animSpec, label = "page")
    val surfaceContainer by
        animateColorAsState(
            extracted?.surfaceContainer ?: baseScheme.surfaceContainer,
            animSpec,
            label = "surfaceContainer",
        )
    val surfaceContainerHigh by
        animateColorAsState(
            extracted?.surfaceContainerHigh ?: baseScheme.surfaceContainerHigh,
            animSpec,
            label = "surfaceContainerHigh",
        )
    val primary by
        animateColorAsState(extracted?.primary ?: baseScheme.primary, animSpec, label = "primary")
    val onPrimary by
        animateColorAsState(
            extracted?.onPrimary ?: baseScheme.onPrimary,
            animSpec,
            label = "onPrimary",
        )
    val secondaryContainer by
        animateColorAsState(
            extracted?.secondaryContainer ?: baseScheme.secondaryContainer,
            animSpec,
            label = "secondaryContainer",
        )
    val onSecondaryContainer by
        animateColorAsState(
            extracted?.onSecondaryContainer ?: baseScheme.onSecondaryContainer,
            animSpec,
            label = "onSecondaryContainer",
        )

    val darkSurface = pageColor.luminance() < 0.5f
    val onSurface = if (darkSurface) Color(0xFFF3F4F8) else Color(0xFF14151A)
    val onSurfaceVariant = if (darkSurface) Color(0xFFC5C7D0) else Color(0xFF42454E)

    return baseScheme.copy(
        background = pageColor,
        onBackground = onSurface,
        surface = pageColor,
        onSurface = onSurface,
        onSurfaceVariant = onSurfaceVariant,
        surfaceContainerLowest = pageColor,
        surfaceContainerLow = surfaceContainer,
        surfaceContainer = surfaceContainer,
        surfaceContainerHigh = surfaceContainerHigh,
        surfaceContainerHighest = surfaceContainerHigh,
        primary = primary,
        onPrimary = onPrimary,
        secondaryContainer = secondaryContainer,
        onSecondaryContainer = onSecondaryContainer,
    )
}

internal fun rgbToHsl(argb: Int): Triple<Float, Float, Float> {
    val r = ((argb ushr 16) and 0xFF) / 255f
    val g = ((argb ushr 8) and 0xFF) / 255f
    val b = (argb and 0xFF) / 255f
    val maxC = max(r, max(g, b))
    val minC = min(r, min(g, b))
    val delta = maxC - minC
    val l = (maxC + minC) / 2f
    val s =
        if (delta == 0f) 0f
        else delta / (1f - abs(2f * l - 1f))
    val h =
        when {
            delta == 0f -> 0f
            maxC == r -> 60f * (((g - b) / delta) % 6f)
            maxC == g -> 60f * (((b - r) / delta) + 2f)
            else -> 60f * (((r - g) / delta) + 4f)
        }.let { if (it < 0f) it + 360f else it }
    return Triple(h, s.coerceIn(0f, 1f), l.coerceIn(0f, 1f))
}

internal fun hslToColor(hue: Float, sat: Float, light: Float): Color {
    val c = (1f - abs(2f * light - 1f)) * sat
    val x = c * (1f - abs((hue / 60f) % 2f - 1f))
    val m = light - c / 2f
    val (r1, g1, b1) =
        when {
            hue < 60f -> Triple(c, x, 0f)
            hue < 120f -> Triple(x, c, 0f)
            hue < 180f -> Triple(0f, c, x)
            hue < 240f -> Triple(0f, x, c)
            hue < 300f -> Triple(x, 0f, c)
            else -> Triple(c, 0f, x)
        }
    return Color(
        red = (r1 + m).coerceIn(0f, 1f),
        green = (g1 + m).coerceIn(0f, 1f),
        blue = (b1 + m).coerceIn(0f, 1f),
        alpha = 1f,
    )
}
