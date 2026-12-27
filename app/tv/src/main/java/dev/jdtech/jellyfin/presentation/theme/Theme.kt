package dev.jdtech.jellyfin.presentation.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.contentColorFor
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.tv.material3.LocalContentColor as LocalContentColorTv
import androidx.tv.material3.MaterialTheme as MaterialThemeTv
import androidx.tv.material3.contentColorFor as contentColorForTv
import dev.jdtech.jellyfin.core.presentation.theme.LocalUseSystemFont
import dev.jdtech.jellyfin.core.presentation.theme.Spacings
import dev.jdtech.jellyfin.core.presentation.theme.withUiScale

@Composable
fun FindroidTheme(
    useSystemFont: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val typography = remember(useSystemFont) { appTypography(useSystemFont) }
    val typographyTv = remember(typography) { appTypographyTv(typography) }
    val baseDensity = LocalDensity.current
    val scaledDensity = remember(baseDensity) { baseDensity.withUiScale() }
    MaterialTheme(colorScheme = darkScheme, typography = typography, shapes = shapes) {
        MaterialThemeTv(colorScheme = darkSchemeTv, typography = typographyTv, shapes = shapesTv) {
            CompositionLocalProvider(
                LocalContentColor provides contentColorFor(MaterialTheme.colorScheme.background),
                LocalContentColorTv provides
                    contentColorForTv(MaterialThemeTv.colorScheme.background),
                LocalSpacings provides Spacings,
                LocalUseSystemFont provides useSystemFont,
                LocalDensity provides scaledDensity,
            ) {
                Box(modifier = Modifier.background(MaterialTheme.colorScheme.surface)) { content() }
            }
        }
    }
}
