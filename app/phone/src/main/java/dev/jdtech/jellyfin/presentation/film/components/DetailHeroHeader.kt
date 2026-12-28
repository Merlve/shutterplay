package dev.jdtech.jellyfin.presentation.film.components

import android.graphics.Bitmap
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.domain.catalog.model.Item
import dev.jdtech.jellyfin.presentation.cast.CastTopBarButton
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.presentation.utils.Layout
import dev.jdtech.jellyfin.presentation.utils.drawFadeIntoPage
import dev.jdtech.jellyfin.presentation.utils.parallaxLayoutModifier
import dev.jdtech.jellyfin.presentation.utils.rememberSafePadding
import dev.jdtech.jellyfin.utils.copyOnLongClick

/**
 * Tall (~60% screen height) edge-to-edge backdrop header for phone Movie and Show detail pages.
 * Smoothly fades into [pageColor] at the bottom with the item's Jellyfin logo (or centered text
 * title fallback) centred over the fade.
 */
@Composable
fun DetailHeroHeader(
    item: Item,
    scrollState: ScrollState,
    artwork: ArtworkState,
    pageColor: Color,
    onBitmapLoaded: (Bitmap) -> Unit,
    originalTitle: String? = null,
) {
    val safePadding = rememberSafePadding()
    val logoUri = item.images.logo
    var logoFailed by remember(item.id, logoUri) { mutableStateOf(false) }

    if (!artwork.hasArtwork) {
        Column(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(
                        start = safePadding.start + MaterialTheme.spacings.default,
                        top = safePadding.top + Layout.topBarHeight + MaterialTheme.spacings.medium,
                        end = safePadding.end + MaterialTheme.spacings.default,
                        bottom = MaterialTheme.spacings.medium,
                    ),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            DetailLogoOrTitle(
                name = item.name,
                originalTitle = originalTitle,
                logoUri = logoUri,
                logoFailed = logoFailed,
                onLogoError = { logoFailed = true },
            )
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val windowHeight =
            with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
        val headerHeight = maxOf(360.dp, windowHeight * 0.60f)

        Box(modifier = Modifier.fillMaxWidth().height(headerHeight).clipToBounds()) {
            ArtworkBackdrop(
                state = artwork,
                modifier =
                    Modifier.fillMaxSize()
                        .parallaxLayoutModifier(scrollState = scrollState, rate = 2),
                alignment = Alignment.TopCenter,
                onBitmapLoaded = onBitmapLoaded,
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawFadeIntoPage(
                    background = pageColor,
                    fadeTop = size.height * 0.55f,
                    fadeBottom = size.height,
                )
            }
            Column(
                modifier =
                    Modifier.align(Alignment.BottomCenter)
                        .fillMaxWidth()
                        .padding(
                            start = safePadding.start + MaterialTheme.spacings.default,
                            end = safePadding.end + MaterialTheme.spacings.default,
                            bottom = MaterialTheme.spacings.medium,
                        ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DetailLogoOrTitle(
                    name = item.name,
                    originalTitle = originalTitle,
                    logoUri = logoUri,
                    logoFailed = logoFailed,
                    onLogoError = { logoFailed = true },
                )
            }
        }
    }
}

@Composable
private fun DetailLogoOrTitle(
    name: String,
    originalTitle: String?,
    logoUri: String?,
    logoFailed: Boolean,
    onLogoError: () -> Unit,
) {
    if (logoUri != null && !logoFailed) {
        AsyncImage(
            model = logoUri,
            contentDescription = name,
            onError = { onLogoError() },
            contentScale = ContentScale.Fit,
            modifier = Modifier.fillMaxWidth(0.78f).heightIn(max = 96.dp),
        )
    } else {
        Text(
            text = name,
            modifier = Modifier.copyOnLongClick(name),
            overflow = TextOverflow.Ellipsis,
            maxLines = 3,
            textAlign = TextAlign.Center,
            style = MaterialTheme.typography.headlineMedium,
        )
        if (!originalTitle.isNullOrBlank() && originalTitle != name) {
            Text(
                text = originalTitle,
                modifier = Modifier.copyOnLongClick(originalTitle),
                overflow = TextOverflow.Ellipsis,
                maxLines = 1,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Plain-icon top bar for phone Movie and Show detail pages: Back on the left, Watched and
 * Favourite on the right, with a soft shadow for legibility over artwork and no circle backgrounds.
 */
@Composable
fun DetailTopBar(
    played: Boolean,
    favorite: Boolean,
    onBackClick: () -> Unit,
    onMarkAsPlayedClick: () -> Unit,
    onMarkAsFavoriteClick: () -> Unit,
    backgroundAlpha: () -> Float = { 0f },
    overArtwork: Boolean = true,
    showItemActions: Boolean = true,
) {
    val safePadding = rememberSafePadding()
    val backgroundColor = MaterialTheme.colorScheme.background
    val iconColor = if (overArtwork) Color.White else MaterialTheme.colorScheme.onSurface
    val activeAccent = MaterialTheme.colorScheme.primary
    val plainColors =
        IconButtonDefaults.iconButtonColors(
            containerColor = Color.Transparent,
            contentColor = iconColor,
        )

    Box(modifier = Modifier.fillMaxWidth()) {
        if (overArtwork) {
            Box(
                modifier =
                    Modifier.matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Black.copy(alpha = 0.35f), Color.Transparent),
                            ),
                        ),
            )
        }
        Box(
            modifier =
                Modifier.matchParentSize()
                    .graphicsLayer { alpha = backgroundAlpha() }
                    .background(
                        Brush.verticalGradient(0.85f to backgroundColor, 1f to Color.Transparent),
                    ),
        )
        Row(
            modifier =
                Modifier.fillMaxWidth()
                    .padding(
                        start = safePadding.start + MaterialTheme.spacings.small,
                        top = safePadding.top + MaterialTheme.spacings.small,
                        end = safePadding.end + MaterialTheme.spacings.small,
                        bottom = MaterialTheme.spacings.small,
                    ),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.extraSmall),
        ) {
            IconButton(onClick = onBackClick, colors = plainColors) {
                ShadowedTopBarIcon(
                    painter = painterResource(CoreR.drawable.ic_arrow_left),
                    contentDescription = stringResource(CoreR.string.navigate_back),
                    tint = iconColor,
                    showShadow = overArtwork,
                )
            }
            Spacer(modifier = Modifier.weight(1f))
            if (showItemActions) {
                IconToggleButton(
                    checked = played,
                    onCheckedChange = { onMarkAsPlayedClick() },
                    colors =
                        IconButtonDefaults.iconToggleButtonColors(
                            containerColor = Color.Transparent,
                            checkedContainerColor = Color.Transparent,
                            contentColor = iconColor,
                            checkedContentColor = activeAccent,
                        ),
                ) {
                    ShadowedTopBarIcon(
                        painter = painterResource(CoreR.drawable.ic_check),
                        contentDescription = stringResource(CoreR.string.check_button_description),
                        tint = if (played) activeAccent else iconColor,
                        showShadow = overArtwork,
                    )
                }
                IconButton(onClick = onMarkAsFavoriteClick, colors = plainColors) {
                    ShadowedTopBarIcon(
                        painter =
                            painterResource(
                                if (favorite) CoreR.drawable.ic_heart_filled
                                else CoreR.drawable.ic_heart,
                            ),
                        contentDescription =
                            stringResource(CoreR.string.favorite_button_description),
                        tint = if (favorite) activeAccent else iconColor,
                        showShadow = overArtwork,
                    )
                }
            }
            CastTopBarButton(colors = plainColors, overArtwork = overArtwork)
        }
    }
}

@Composable
private fun ShadowedTopBarIcon(
    painter: Painter,
    contentDescription: String?,
    tint: Color,
    showShadow: Boolean,
) {
    Box(
        modifier =
            if (showShadow) {
                Modifier.drawBehind {
                    drawCircle(
                        brush =
                            Brush.radialGradient(
                                colors =
                                    listOf(
                                        Color.Black.copy(alpha = 0.28f),
                                        Color.Transparent,
                                    ),
                            ),
                        radius = size.maxDimension * 0.75f,
                    )
                }
            } else {
                Modifier
            },
        contentAlignment = Alignment.Center,
    ) {
        if (showShadow) {
            Icon(
                painter = painter,
                contentDescription = null,
                tint = Color.Black.copy(alpha = 0.55f),
                modifier = Modifier.size(24.dp).offset(x = 0.dp, y = 1.dp),
            )
        }
        Icon(
            painter = painter,
            contentDescription = contentDescription,
            tint = tint,
            modifier = Modifier.size(24.dp),
        )
    }
}
