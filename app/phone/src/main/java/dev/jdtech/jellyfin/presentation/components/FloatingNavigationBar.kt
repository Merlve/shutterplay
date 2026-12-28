package dev.jdtech.jellyfin.presentation.components

import android.os.Build
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.TabBarItem

/**
 * Extra bottom clearance needed by scrollable tab screens so the last item can scroll cleanly above
 * the floating phone navigation pill. `0.dp` on tablets and non-tab screens.
 */
val LocalFloatingNavBarBottomPadding = compositionLocalOf { 0.dp }

val FloatingNavBarHeight = 64.dp
val FloatingNavBarBottomMargin = 12.dp
val FloatingNavBarHorizontalMargin = 16.dp
val FloatingNavBarMaxWidth = 420.dp

/**
 * Floating translucent pill bottom navigation bar for compact phone layouts.
 *
 * On Android 12+ (API 31+) where [Modifier.blur] is supported, draws an aligned blurred copy of
 * [backdropLayer] behind a translucent theme surface fill; on older versions, falls back to a more
 * opaque theme fill. A single rounded pill highlight covering both icon and label slides smoothly
 * between tabs.
 */
@Composable
fun FloatingNavigationBar(
    items: List<TabBarItem>,
    selectedIndex: Int,
    onItemClick: (TabBarItem) -> Unit,
    canFocus: Boolean,
    modifier: Modifier = Modifier,
    backdropLayer: GraphicsLayer? = null,
    rootOffset: Offset = Offset.Zero,
) {
    if (items.isEmpty()) return

    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val supportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.S && backdropLayer != null
    val fillAlpha =
        when {
            supportsBlur && darkTheme -> 0.72f
            supportsBlur -> 0.78f
            darkTheme -> 0.94f
            else -> 0.95f
        }
    val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = fillAlpha)
    val borderColor =
        MaterialTheme.colorScheme.onSurface.copy(alpha = if (darkTheme) 0.16f else 0.12f)
    val highlightColor =
        MaterialTheme.colorScheme.secondaryContainer.copy(alpha = if (darkTheme) 0.88f else 0.92f)
    val selectedContentColor = MaterialTheme.colorScheme.onSecondaryContainer
    val unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant

    var pillOffsetInRoot by remember { mutableStateOf(Offset.Zero) }
    val clampedIndex = selectedIndex.coerceIn(0, items.lastIndex)

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(
                    start = FloatingNavBarHorizontalMargin,
                    end = FloatingNavBarHorizontalMargin,
                    bottom = FloatingNavBarBottomMargin,
                ),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            modifier =
                Modifier.widthIn(max = FloatingNavBarMaxWidth)
                    .fillMaxWidth()
                    .heightIn(min = FloatingNavBarHeight)
                    .shadow(
                        elevation = 10.dp,
                        shape = CircleShape,
                        ambientColor = Color.Black.copy(alpha = if (darkTheme) 0.45f else 0.18f),
                        spotColor = Color.Black.copy(alpha = if (darkTheme) 0.55f else 0.22f),
                    )
                    .clip(CircleShape)
                    .onGloballyPositioned { coords -> pillOffsetInRoot = coords.positionInRoot() }
                    .border(BorderStroke(1.dp, borderColor), CircleShape),
        ) {
            if (supportsBlur && backdropLayer != null) {
                val relativeOffset = pillOffsetInRoot - rootOffset
                Box(
                    modifier =
                        Modifier.matchParentSize()
                            .blur(20.dp, BlurredEdgeTreatment.Rectangle)
                            .drawBehind {
                                if (backdropLayer.size.width > 0 && backdropLayer.size.height > 0) {
                                    translate(
                                        left = -relativeOffset.x,
                                        top = -relativeOffset.y,
                                    ) {
                                        drawLayer(backdropLayer)
                                    }
                                }
                            },
                )
            }

            Box(
                modifier =
                    Modifier.matchParentSize()
                        .background(containerColor),
            )

            BoxWithConstraints(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(FloatingNavBarHeight)
                        .padding(4.dp),
            ) {
                val slotWidth = maxWidth / items.size
                val indicatorOffset by
                    animateDpAsState(
                        targetValue = slotWidth * clampedIndex,
                        animationSpec =
                            spring(
                                dampingRatio = Spring.DampingRatioNoBouncy,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                        label = "floating_nav_indicator",
                    )

                Box(
                    modifier =
                        Modifier.offset(x = indicatorOffset)
                            .width(slotWidth)
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(highlightColor),
                )

                Row(
                    modifier = Modifier.fillMaxSize().selectableGroup(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    items.forEachIndexed { index, item ->
                        val selected = index == clampedIndex
                        val contentColor =
                            if (selected) selectedContentColor else unselectedContentColor
                        val labelText = stringResource(item.title)

                        Column(
                            modifier =
                                Modifier.weight(1f)
                                    .fillMaxHeight()
                                    .clip(CircleShape)
                                    .focusProperties { this.canFocus = canFocus }
                                    .selectable(
                                        selected = selected,
                                        enabled = item.enabled,
                                        role = Role.Tab,
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        onClick = { onItemClick(item) },
                                    )
                                    .padding(horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                painter = painterResource(item.icon),
                                contentDescription = labelText,
                                tint = contentColor,
                                modifier = Modifier.size(22.dp),
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = labelText,
                                color = contentColor,
                                style = MaterialTheme.typography.labelSmall,
                                maxLines = 1,
                                softWrap = false,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }
    }
}
