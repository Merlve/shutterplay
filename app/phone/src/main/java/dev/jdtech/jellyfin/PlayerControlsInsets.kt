package dev.jdtech.jellyfin

import android.graphics.Rect
import android.view.View
import androidx.core.graphics.Insets
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding

/**
 * CE (#455): the padding that keeps the player's controls clear of the display cutout and of every
 * system bar the window reports as visible. In split-screen the status bar and the taskbar stay up
 * whatever the player asks; with the bars hidden their insets are 0 and only the cutout counts.
 */
internal fun playerControlsInsets(windowInsets: WindowInsetsCompat): Insets =
    windowInsets.getInsets(
        WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
    )

/**
 * Applies cutout and visible system-bar insets to the top and bottom control bars only, leaving the
 * main controls overlay unpadded so the centre transport controls (play/pause) share the exact
 * window centre with the buffering spinner in both landscape rotations and on cutout-free screens.
 */
internal fun applyEdgeBarInsets(
    topBar: View,
    topBarBasePadding: Rect,
    seekRow: View,
    seekRowBasePadding: Rect,
    insets: Insets,
) {
    topBar.updatePadding(
        left = topBarBasePadding.left + insets.left,
        top = topBarBasePadding.top + insets.top,
        right = topBarBasePadding.right + insets.right,
    )
    seekRow.updatePadding(
        left = seekRowBasePadding.left + insets.left,
        right = seekRowBasePadding.right + insets.right,
        bottom = seekRowBasePadding.bottom + insets.bottom,
    )
}
