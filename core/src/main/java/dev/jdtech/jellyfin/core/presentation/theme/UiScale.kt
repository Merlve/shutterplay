package dev.jdtech.jellyfin.core.presentation.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density

/** App-wide Compose UI scale factor applied to layout (`dp`) and text (`sp`). */
const val UI_SCALE = 0.85f

/** Returns a [Density] scaled by [scale] while preserving the system `fontScale`. */
fun Density.withUiScale(scale: Float = UI_SCALE): Density =
    Density(density = density * scale, fontScale = fontScale)

/** Scales [LocalDensity] for an app root without affecting isolated component tests. */
@Composable
fun ProvideUiScale(scale: Float = UI_SCALE, content: @Composable () -> Unit) {
    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity, scale) { baseDensity.withUiScale(scale) }
    CompositionLocalProvider(LocalDensity provides scaledDensity, content = content)
}
