package dev.jdtech.jellyfin.core.presentation.theme

import androidx.compose.ui.unit.Density

/** App-wide Compose UI scale factor applied to layout (`dp`) and text (`sp`). */
const val UI_SCALE = 0.85f

/** Returns a [Density] scaled by [scale] while preserving the system `fontScale`. */
fun Density.withUiScale(scale: Float = UI_SCALE): Density =
    Density(density = density * scale, fontScale = fontScale)
