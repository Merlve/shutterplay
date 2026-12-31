package dev.jdtech.jellyfin.presentation.components

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.MediaRoute
import dev.jdtech.jellyfin.TabBarItem
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.domain.server.model.User

/**
 * Extra bottom clearance needed by scrollable tab screens so the last item can scroll cleanly above
 * the floating phone navigation pill. `0.dp` on tablets and non-tab screens.
 */
val LocalFloatingNavBarBottomPadding = compositionLocalOf { 0.dp }

/**
 * True when the compact phone floating bottom navigation bar provides the Profile button and the
 * floating bottom-right Search button, so Home omits them from its top header.
 */
val LocalHasBottomProfileAndSearch = compositionLocalOf { false }

val FloatingNavBarHeight = 64.dp
val FloatingNavBarBottomMargin = 12.dp
val FloatingNavBarHorizontalMargin = 16.dp
val FloatingNavBarMaxWidth = 420.dp

/**
 * Opaque floating pill bottom navigation bar for compact phone layouts.
 *
 * When [onProfileClick] is provided, a Profile button (showing [currentUser]'s avatar) sits right
 * beside "My media". A single rounded pill highlight covering both icon and label slides smoothly
 * between selectable tabs.
 */
@Composable
fun FloatingNavigationBar(
    items: List<TabBarItem>,
    selectedIndex: Int,
    onItemClick: (TabBarItem) -> Unit,
    canFocus: Boolean,
    modifier: Modifier = Modifier,
    currentUser: User? = null,
    onProfileClick: (() -> Unit)? = null,
) {
    if (items.isEmpty()) return

    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val containerColor = MaterialTheme.colorScheme.surfaceContainerHigh
    val borderColor =
        MaterialTheme.colorScheme.onSurface.copy(alpha = if (darkTheme) 0.16f else 0.12f)
    val highlightColor = MaterialTheme.colorScheme.secondaryContainer
    val selectedContentColor = MaterialTheme.colorScheme.onSecondaryContainer
    val unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant

    val clampedIndex = selectedIndex.coerceIn(0, items.lastIndex)
    val profileSlotIndex =
        if (onProfileClick != null) {
            val mediaIndex = items.indexOfFirst { it.route == MediaRoute }
            if (mediaIndex >= 0) mediaIndex + 1 else items.size
        } else {
            -1
        }
    val totalSlots = if (profileSlotIndex >= 0) items.size + 1 else items.size
    val visualSelectedIndex =
        if (profileSlotIndex >= 0 && clampedIndex >= profileSlotIndex) clampedIndex + 1
        else clampedIndex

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
                    .background(containerColor)
                    .border(BorderStroke(1.dp, borderColor), CircleShape),
        ) {
            BoxWithConstraints(
                modifier =
                    Modifier.fillMaxWidth()
                        .height(FloatingNavBarHeight)
                        .padding(4.dp),
            ) {
                val slotWidth = maxWidth / totalSlots
                val indicatorOffset by
                    animateDpAsState(
                        targetValue = slotWidth * visualSelectedIndex,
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
                    for (slotIndex in 0 until totalSlots) {
                        if (slotIndex == profileSlotIndex && onProfileClick != null) {
                            val profileLabel = stringResource(CoreR.string.ce_home_profile)
                            Column(
                                modifier =
                                    Modifier.weight(1f)
                                        .fillMaxHeight()
                                        .clip(CircleShape)
                                        .focusProperties { this.canFocus = canFocus }
                                        .clickable(
                                            role = Role.Button,
                                            onClick = onProfileClick,
                                        )
                                        .padding(horizontal = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.Center,
                            ) {
                                if (currentUser != null) {
                                    UserAvatar(
                                        user = currentUser,
                                        size = 24.dp,
                                        showLock = false,
                                        modifier = Modifier.clearAndSetSemantics {},
                                    )
                                } else {
                                    Icon(
                                        painter = painterResource(CoreR.drawable.ic_user),
                                        contentDescription = null,
                                        tint = unselectedContentColor,
                                        modifier = Modifier.size(22.dp),
                                    )
                                }
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = profileLabel,
                                    color = unselectedContentColor,
                                    style = MaterialTheme.typography.labelSmall,
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            val itemIndex =
                                if (profileSlotIndex >= 0 && slotIndex > profileSlotIndex) {
                                    slotIndex - 1
                                } else {
                                    slotIndex
                                }
                            val item = items[itemIndex]
                            val selected = itemIndex == clampedIndex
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
}
