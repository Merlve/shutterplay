package dev.jdtech.jellyfin.presentation.film.components

import android.graphics.Bitmap
import android.os.Environment
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil3.compose.AsyncImage
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.downloader.DownloaderState
import dev.jdtech.jellyfin.domain.catalog.model.Episode
import dev.jdtech.jellyfin.domain.catalog.model.Item
import dev.jdtech.jellyfin.domain.catalog.model.Movie
import dev.jdtech.jellyfin.domain.catalog.model.Show
import dev.jdtech.jellyfin.domain.catalog.model.Trailer
import dev.jdtech.jellyfin.domain.catalog.model.getVersions
import dev.jdtech.jellyfin.domain.catalog.model.isDownloaded
import dev.jdtech.jellyfin.domain.common.model.MediaSourceId
import dev.jdtech.jellyfin.domain.common.rule.Ticks
import dev.jdtech.jellyfin.domain.downloads.model.DownloadStageView
import dev.jdtech.jellyfin.domain.downloads.model.DownloadState
import dev.jdtech.jellyfin.domain.downloads.model.downloadState
import dev.jdtech.jellyfin.presentation.cast.CastTopBarButton
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.presentation.utils.Layout
import dev.jdtech.jellyfin.presentation.utils.LocalServerStatus
import dev.jdtech.jellyfin.presentation.utils.WidthClass
import dev.jdtech.jellyfin.presentation.utils.currentWidthClass
import dev.jdtech.jellyfin.presentation.utils.drawFadeIntoPage
import dev.jdtech.jellyfin.presentation.utils.parallaxLayoutModifier
import dev.jdtech.jellyfin.presentation.utils.rememberSafePadding
import dev.jdtech.jellyfin.utils.copyOnLongClick

/** Maximum width of the centred detail body column on landscape and tablet screens. */
val DetailContentMaxWidth: Dp = 640.dp

/** Maximum width of the Play button and circular action row on landscape and tablet screens. */
val DetailActionsMaxWidth: Dp = 440.dp

private val DetailLogoMaxWidth: Dp = 560.dp

/**
 * Centres detail page content with a comfortable maximum width on wide screens (phone landscape,
 * tablets, unfolded foldables) while keeping compact portrait phones full-width and unchanged.
 */
@Composable
fun DetailCenteredContent(
    paddingStart: Dp,
    paddingEnd: Dp,
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    val compact = currentWidthClass() == WidthClass.Compact
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Column(
            modifier =
                Modifier.then(
                        if (compact) Modifier.fillMaxWidth()
                        else Modifier.widthIn(max = DetailContentMaxWidth).fillMaxWidth(),
                    )
                    .padding(start = paddingStart, end = paddingEnd),
            content = content,
        )
    }
}

/**
 * Edge-to-edge backdrop header for Movie, Show, Season, and Episode detail pages. Smoothly fades
 * into [pageColor] at the bottom with the item's Jellyfin logo (or centred text title fallback)
 * centred over the fade.
 */
@Composable
fun DetailHeroHeader(
    item: Item,
    scrollState: ScrollState,
    artwork: ArtworkState,
    pageColor: Color,
    onBitmapLoaded: (Bitmap) -> Unit,
    originalTitle: String? = null,
    logoUri: String? = item.images.logo,
    fallbackTitle: String = item.name,
    onLogoClick: (() -> Unit)? = null,
) {
    DetailHeroHeaderBase(
        item = item,
        artwork = artwork,
        pageColor = pageColor,
        originalTitle = originalTitle,
        logoUri = logoUri,
        fallbackTitle = fallbackTitle,
        onLogoClick = onLogoClick,
        backdropModifier = Modifier.fillMaxSize().parallaxLayoutModifier(scrollState = scrollState, rate = 2),
        onBitmapLoaded = onBitmapLoaded,
    )
}

@Composable
fun DetailHeroHeader(
    item: Item,
    lazyListState: LazyListState,
    artwork: ArtworkState,
    pageColor: Color,
    onBitmapLoaded: (Bitmap) -> Unit,
    originalTitle: String? = null,
    logoUri: String? = item.images.logo,
    fallbackTitle: String = item.name,
    onLogoClick: (() -> Unit)? = null,
) {
    DetailHeroHeaderBase(
        item = item,
        artwork = artwork,
        pageColor = pageColor,
        originalTitle = originalTitle,
        logoUri = logoUri,
        fallbackTitle = fallbackTitle,
        onLogoClick = onLogoClick,
        backdropModifier =
            Modifier.fillMaxSize().parallaxLayoutModifier(lazyListState = lazyListState, rate = 2),
        onBitmapLoaded = onBitmapLoaded,
    )
}

@Composable
private fun DetailHeroHeaderBase(
    item: Item,
    artwork: ArtworkState,
    pageColor: Color,
    originalTitle: String?,
    logoUri: String?,
    fallbackTitle: String,
    onLogoClick: (() -> Unit)?,
    backdropModifier: Modifier,
    onBitmapLoaded: (Bitmap) -> Unit,
) {
    val safePadding = rememberSafePadding()
    val compact = currentWidthClass() == WidthClass.Compact
    var logoFailed by remember(item.id, logoUri) { mutableStateOf(false) }

    if (!artwork.hasArtwork) {
        Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
            Column(
                modifier =
                    Modifier.then(
                            if (compact) Modifier.fillMaxWidth()
                            else Modifier.widthIn(max = DetailLogoMaxWidth).fillMaxWidth(),
                        )
                        .padding(
                            start = safePadding.start + MaterialTheme.spacings.default,
                            top = safePadding.top + Layout.topBarHeight + MaterialTheme.spacings.medium,
                            end = safePadding.end + MaterialTheme.spacings.default,
                            bottom = MaterialTheme.spacings.medium,
                        ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DetailLogoOrTitle(
                    name = fallbackTitle,
                    originalTitle = originalTitle,
                    logoUri = logoUri,
                    logoFailed = logoFailed,
                    onLogoError = { logoFailed = true },
                    onClick = onLogoClick,
                )
            }
        }
        return
    }

    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
        val windowHeight =
            with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
        val headerHeight =
            if (compact) {
                maxOf(240.dp, windowHeight * 0.40f)
            } else {
                maxOf(220.dp, (windowHeight * 0.40f).coerceAtMost(460.dp))
            }

        Box(modifier = Modifier.fillMaxWidth().height(headerHeight).clipToBounds()) {
            ArtworkBackdrop(
                state = artwork,
                modifier = backdropModifier,
                alignment = Alignment.TopCenter,
                onBitmapLoaded = onBitmapLoaded,
            )
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawFadeIntoPage(
                    background = pageColor,
                    fadeTop = size.height * 0.50f,
                    fadeBottom = size.height,
                )
            }
            Column(
                modifier =
                    Modifier.align(Alignment.BottomCenter)
                        .then(
                            if (compact) Modifier.fillMaxWidth()
                            else Modifier.widthIn(max = DetailLogoMaxWidth).fillMaxWidth(),
                        )
                        .padding(
                            start = safePadding.start + MaterialTheme.spacings.default,
                            end = safePadding.end + MaterialTheme.spacings.default,
                            bottom = MaterialTheme.spacings.medium,
                        ),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DetailLogoOrTitle(
                    name = fallbackTitle,
                    originalTitle = originalTitle,
                    logoUri = logoUri,
                    logoFailed = logoFailed,
                    onLogoError = { logoFailed = true },
                    onClick = onLogoClick,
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
    onClick: (() -> Unit)? = null,
) {
    val clickModifier =
        if (onClick != null) {
            Modifier.clip(MaterialTheme.shapes.small)
                .clickable(role = Role.Button, onClick = onClick)
                .heightIn(min = 48.dp)
                .padding(
                    horizontal = MaterialTheme.spacings.small,
                    vertical = MaterialTheme.spacings.extraSmall,
                )
        } else {
            Modifier
        }

    if (logoUri != null && !logoFailed) {
        Box(modifier = clickModifier, contentAlignment = Alignment.Center) {
            AsyncImage(
                model = logoUri,
                contentDescription = name,
                onError = { onLogoError() },
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxWidth(0.78f).heightIn(max = 96.dp),
            )
        }
    } else {
        Column(
            modifier = clickModifier,
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(
                text = name,
                modifier = if (onClick == null) Modifier.copyOnLongClick(name) else Modifier,
                overflow = TextOverflow.Ellipsis,
                maxLines = 3,
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.headlineMedium,
            )
            if (!originalTitle.isNullOrBlank() && originalTitle != name) {
                Text(
                    text = originalTitle,
                    modifier =
                        if (onClick == null) Modifier.copyOnLongClick(originalTitle) else Modifier,
                    overflow = TextOverflow.Ellipsis,
                    maxLines = 1,
                    textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Minimal top bar for phone Movie and Show detail pages: Back arrow on the left (no Home,
 * Watched, or Favourite buttons), with a soft shadow for legibility over artwork.
 */
@Composable
fun DetailTopBar(
    onBackClick: () -> Unit,
    backgroundAlpha: () -> Float = { 0f },
    overArtwork: Boolean = true,
) {
    val safePadding = rememberSafePadding()
    val backgroundColor = MaterialTheme.colorScheme.background
    val iconColor = if (overArtwork) Color.White else MaterialTheme.colorScheme.onSurface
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
            CastTopBarButton(colors = plainColors, overArtwork = overArtwork)
        }
    }
}

/**
 * Wide, centred, fully rounded Play button above an evenly spaced centred row of circular action
 * buttons: Watched, Favourite, Download, and (for shows) Play Random Episode.
 */
@Composable
fun DetailActionButtons(
    item: Item,
    onPlayClick: (startFromBeginning: Boolean) -> Unit,
    onMarkAsPlayedClick: () -> Unit,
    onMarkAsFavoriteClick: () -> Unit,
    onDownloadClick: () -> Unit,
    onDownloadCancelClick: () -> Unit,
    onDownloadDeleteClick: () -> Unit,
    modifier: Modifier = Modifier,
    downloaderState: DownloaderState? = null,
    downloaderStateProvider: (() -> DownloaderState)? = null,
    canPlay: Boolean = true,
    canDownload: Boolean = item.canDownload,
    isDownloaded: Boolean = item.isDownloaded(),
    onPlayVersionClick: ((startFromBeginning: Boolean, mediaSourceId: MediaSourceId) -> Unit)? =
        null,
    hasMoreToDownload: Boolean = false,
    onShuffleClick: (() -> Unit)? = null,
    trailers: List<Trailer> = emptyList(),
    onTrailerClick: ((uri: String) -> Unit)? = null,
    onExportClick: (() -> Unit)? = null,
) {
    val currentDownloaderState = downloaderStateProvider?.invoke() ?: downloaderState
    val context = LocalContext.current
    val serverAway = LocalServerStatus.current.confirmedUnreachable

    val resolvedTrailers =
        remember(item, trailers) {
            if (trailers.isNotEmpty()) {
                trailers
            } else {
                val all =
                    when (item) {
                        is Movie -> item.trailers
                        is Show -> item.trailers
                        is Episode -> item.trailers
                        else -> emptyList()
                    }
                val first =
                    when (item) {
                        is Movie -> item.trailer
                        is Show -> item.trailer
                        else -> null
                    }
                all.ifEmpty { listOfNotNull(first?.let { Trailer(name = null, url = it) }) }
            }
        }
    var trailerMenuOpen by remember { mutableStateOf(false) }

    var cancelDownloadDialogOpen by remember { mutableStateOf(false) }
    var deleteDownloadDialogOpen by remember { mutableStateOf(false) }

    val versions = remember(item.sources) { item.getVersions() }
    var versionDialogStartFromBeginning by remember { mutableStateOf<Boolean?>(null) }
    val onPlay = { startFromBeginning: Boolean ->
        if (onPlayVersionClick != null && versions.size > 1) {
            versionDialogStartFromBeginning = startFromBeginning
        } else {
            onPlayClick(startFromBeginning)
        }
    }

    val storageLocations = remember { context.getExternalFilesDirs(null) }
    val isDownloading = currentDownloaderState?.isDownloading == true
    val runtimeMinutesLeft =
        remember(item.playbackPositionTicks, item.runtimeTicks) {
            Ticks.toMinutes(item.runtimeTicks - item.playbackPositionTicks)
        }

    val compact = currentWidthClass() == WidthClass.Compact
    val controlsModifier =
        if (compact) Modifier.fillMaxWidth()
        else Modifier.widthIn(max = DetailActionsMaxWidth).fillMaxWidth()

    Column(
        modifier = modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.medium),
    ) {
        Button(
            onClick = { onPlay(false) },
            enabled = item.canPlay && canPlay,
            shape = CircleShape,
            contentPadding = PaddingValues(vertical = 14.dp, horizontal = 24.dp),
            modifier = controlsModifier,
        ) {
            Icon(
                painter = painterResource(CoreR.drawable.ic_play),
                contentDescription = stringResource(CoreR.string.play_button_description),
            )
            Spacer(modifier = Modifier.size(MaterialTheme.spacings.small))
            Text(
                text =
                    if (item.playbackPositionTicks > 0) {
                        stringResource(CoreR.string.runtime_minutes_left, runtimeMinutesLeft)
                    } else {
                        stringResource(CoreR.string.play)
                    },
            )
        }

        Row(
            modifier = controlsModifier,
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DetailCircleActionButton(
                painter = painterResource(CoreR.drawable.ic_check),
                contentDescription = stringResource(CoreR.string.check_button_description),
                selected = item.played,
                onClick = onMarkAsPlayedClick,
                role = null,
                modifier =
                    Modifier.semantics {
                        role = Role.Checkbox
                        toggleableState = ToggleableState(item.played)
                    },
            )

            DetailCircleActionButton(
                painter =
                    painterResource(
                        if (item.favorite) CoreR.drawable.ic_heart_filled else CoreR.drawable.ic_heart,
                    ),
                contentDescription = stringResource(CoreR.string.favorite_button_description),
                selected = item.favorite,
                onClick = onMarkAsFavoriteClick,
            )

            val downloadEnabled =
                isDownloading ||
                    isDownloaded ||
                    (currentDownloaderState != null && canDownload && !serverAway)
            val isDownloadFailed = currentDownloaderState?.stage == DownloadStageView.FAILED
            val isDownloadQueued = currentDownloaderState?.stage == DownloadStageView.QUEUED
            val downloadAction: () -> Unit = {
                when {
                    isDownloadFailed -> onDownloadClick()
                    isDownloading -> cancelDownloadDialogOpen = true
                    isDownloaded && !hasMoreToDownload -> deleteDownloadDialogOpen = true
                    canDownload && !serverAway -> onDownloadClick()
                    isDownloaded -> deleteDownloadDialogOpen = true
                }
            }
            val downloadIcon =
                when {
                    isDownloadFailed -> CoreR.drawable.ic_rotate_ccw
                    isDownloading -> CoreR.drawable.ic_x
                    isDownloaded && !hasMoreToDownload -> CoreR.drawable.ic_trash
                    else -> CoreR.drawable.ic_download
                }
            val downloadDescription =
                when {
                    isDownloadFailed -> stringResource(CoreR.string.retry)
                    isDownloading -> stringResource(CoreR.string.cancel_download_button)
                    isDownloaded && !hasMoreToDownload ->
                        stringResource(CoreR.string.delete_download)
                    else -> stringResource(CoreR.string.download_button_description)
                }
            DetailCircleActionButton(
                painter = painterResource(downloadIcon),
                contentDescription = downloadDescription,
                selected = isDownloaded && !isDownloading,
                enabled = downloadEnabled,
                progress =
                    if (isDownloading && !isDownloadQueued && !isDownloadFailed) {
                        currentDownloaderState?.progress?.coerceIn(0f, 1f)
                    } else {
                        null
                    },
                indeterminate = isDownloadQueued,
                onClick = downloadAction,
            )

            if (isDownloaded && !isDownloading && onExportClick != null) {
                DetailCircleActionButton(
                    painter = painterResource(CoreR.drawable.ic_save),
                    contentDescription = "Export",
                    selected = false,
                    onClick = onExportClick,
                )
            }

            if (resolvedTrailers.isNotEmpty() && onTrailerClick != null && !serverAway) {
                Box {
                    DetailCircleActionButton(
                        painter = painterResource(CoreR.drawable.ic_film),
                        contentDescription = "Play trailer",
                        selected = false,
                        onClick = {
                            if (resolvedTrailers.size == 1) {
                                onTrailerClick(resolvedTrailers.first().url)
                            } else {
                                trailerMenuOpen = true
                            }
                        },
                    )
                    DropdownMenu(
                        expanded = trailerMenuOpen,
                        onDismissRequest = { trailerMenuOpen = false },
                    ) {
                        resolvedTrailers.forEachIndexed { index, trailer ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        text =
                                            trailer.name
                                                ?: stringResource(
                                                    CoreR.string.item_trailer_number,
                                                    index + 1,
                                                ),
                                    )
                                },
                                onClick = {
                                    trailerMenuOpen = false
                                    onTrailerClick(trailer.url)
                                },
                            )
                        }
                    }
                }
            }

            if (onShuffleClick != null) {
                DetailCircleActionButton(
                    painter = painterResource(CoreR.drawable.ic_shuffle),
                    contentDescription = stringResource(CoreR.string.shuffle),
                    selected = false,
                    enabled = item.canPlay && canPlay,
                    onClick = onShuffleClick,
                )
            }
        }

        if (currentDownloaderState != null) {
            AnimatedVisibility(currentDownloaderState.isDownloading) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    DownloaderCard(
                        state = currentDownloaderState,
                        onCancelClick = { cancelDownloadDialogOpen = true },
                        onRetryClick = onDownloadClick,
                    )
                }
            }
        }
        if (
            currentDownloaderState != null &&
                !currentDownloaderState.isDownloading &&
                isDownloaded
        ) {
            val localSource =
                item.sources.firstOrNull { it.downloadState == DownloadState.FINISHED }
            if (localSource != null) {
                val label =
                    remember(localSource.path) {
                        val dir = storageLocations.firstOrNull { dir ->
                            dir != null && localSource.path.startsWith(dir.path)
                        }
                        val isExternal =
                            dir != null && Environment.isExternalStorageRemovable(dir)
                        context.getString(
                            CoreR.string.downloaded_to,
                            if (isExternal) context.getString(CoreR.string.external)
                            else context.getString(CoreR.string.internal),
                        )
                    }
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }

    if (cancelDownloadDialogOpen) {
        CancelDownloadDialog(
            onCancel = {
                onDownloadCancelClick()
                cancelDownloadDialogOpen = false
            },
            onDismiss = { cancelDownloadDialogOpen = false },
        )
    }

    if (deleteDownloadDialogOpen) {
        DeleteDownloadDialog(
            onDelete = {
                onDownloadDeleteClick()
                deleteDownloadDialogOpen = false
            },
            onDismiss = { deleteDownloadDialogOpen = false },
        )
    }

    versionDialogStartFromBeginning?.let { startFromBeginning ->
        VersionDialog(
            versions = versions,
            onSelect = { mediaSourceId ->
                versionDialogStartFromBeginning = null
                onPlayVersionClick?.invoke(startFromBeginning, mediaSourceId)
            },
            onDismiss = { versionDialogStartFromBeginning = null },
        )
    }
}

@Composable
private fun DetailCircleActionButton(
    painter: Painter,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    progress: Float? = null,
    indeterminate: Boolean = false,
    role: Role? = Role.Button,
) {
    val darkSurface = MaterialTheme.colorScheme.background.luminance() < 0.5f
    val onSurface = MaterialTheme.colorScheme.onSurface
    val containerColor =
        if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            onSurface.copy(alpha = if (darkSurface) 0.14f else 0.08f)
        }
    val borderColor =
        if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            onSurface.copy(alpha = if (darkSurface) 0.30f else 0.22f)
        }
    val contentColor =
        if (selected) {
            MaterialTheme.colorScheme.onPrimary
        } else {
            onSurface
        }

    Box(
        modifier =
            modifier
                .sizeIn(minWidth = 48.dp, minHeight = 48.dp)
                .clip(CircleShape)
                .clickable(enabled = enabled, role = role, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Surface(
            shape = CircleShape,
            color = containerColor,
            contentColor = contentColor,
            border = BorderStroke(1.dp, borderColor),
            modifier = Modifier.size(42.dp).alpha(if (enabled) 1f else 0.38f),
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (indeterminate) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(34.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                } else if (progress != null) {
                    CircularProgressIndicator(
                        progress = { progress },
                        modifier = Modifier.size(34.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Icon(
                    painter = painter,
                    contentDescription = contentDescription,
                    modifier = Modifier.size(18.dp),
                )
            }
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
