package dev.jdtech.jellyfin.presentation.film.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Composable
fun BaseBadge(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary,
    compact: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val size = if (compact) 18.dp else 24.dp
    Box(
        modifier =
            modifier
                .defaultMinSize(minWidth = size, minHeight = size)
                .clip(RoundedCornerShape(size / 2))
                .background(color),
    ) {
        content()
    }
}
