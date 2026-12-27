package dev.jdtech.jellyfin.core.presentation.theme

import android.content.Context
import android.content.res.Configuration
import kotlin.math.roundToInt

/** App-wide UI scale factor applied to layout (`dp`) and text (`sp`) via `densityDpi`. */
const val UI_SCALE = 0.85f

/**
 * Returns a [Context] whose `densityDpi` is scaled by [scale] while preserving `fontScale`.
 * Applied in `attachBaseContext` so screens, Compose dialogs, and View dialogs all scale together
 * without affecting `SurfaceView` video or subtitle rendering.
 */
fun Context.withUiScale(scale: Float = UI_SCALE): Context {
    val config = Configuration(resources.configuration)
    config.densityDpi = (config.densityDpi * scale).roundToInt().coerceAtLeast(1)
    return createConfigurationContext(config)
}
