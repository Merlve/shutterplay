package dev.jdtech.jellyfin.presentation.film

import android.content.Intent
import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.testTagsAsResourceId
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.PreviewScreenSizes
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.jdtech.jellyfin.PlayerActivity
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.downloader.DownloaderState
import dev.jdtech.jellyfin.core.presentation.dummy.dummyShow
import dev.jdtech.jellyfin.core.presentation.spoiler.LocalSpoilers
import dev.jdtech.jellyfin.core.presentation.spoiler.revealOnLongClick
import dev.jdtech.jellyfin.core.presentation.spoiler.spoilerFreeEpisodeLine
import dev.jdtech.jellyfin.domain.catalog.model.Item
import dev.jdtech.jellyfin.domain.catalog.model.ItemKind
import dev.jdtech.jellyfin.domain.catalog.model.Show
import dev.jdtech.jellyfin.domain.common.model.ItemId
import dev.jdtech.jellyfin.domain.common.model.asString
import dev.jdtech.jellyfin.domain.common.rule.Ticks
import dev.jdtech.jellyfin.film.presentation.DownloadPrompt
import dev.jdtech.jellyfin.film.presentation.show.ShowAction
import dev.jdtech.jellyfin.film.presentation.show.ShowEvent
import dev.jdtech.jellyfin.film.presentation.show.ShowState
import dev.jdtech.jellyfin.film.presentation.show.ShowViewModel
import dev.jdtech.jellyfin.presentation.cast.LocalCastPlayback
import dev.jdtech.jellyfin.presentation.film.components.ActorsRow
import dev.jdtech.jellyfin.presentation.film.components.AirScheduleText
import dev.jdtech.jellyfin.presentation.film.components.ArtworkColors
import dev.jdtech.jellyfin.presentation.film.components.ArtworkPlacement
import dev.jdtech.jellyfin.presentation.film.components.CriticRating
import dev.jdtech.jellyfin.presentation.film.components.DetailActionButtons
import dev.jdtech.jellyfin.presentation.film.components.DetailHeroHeader
import dev.jdtech.jellyfin.presentation.film.components.DetailTopBar
import dev.jdtech.jellyfin.presentation.film.components.Direction
import dev.jdtech.jellyfin.presentation.film.components.DownloadQualityDialog
import dev.jdtech.jellyfin.presentation.film.components.DownloadUnwatchedDialog
import dev.jdtech.jellyfin.presentation.film.components.ExternalLinksRow
import dev.jdtech.jellyfin.presentation.film.components.ExternalRatingsRow
import dev.jdtech.jellyfin.presentation.film.components.InfoText
import dev.jdtech.jellyfin.presentation.film.components.ItemCard
import dev.jdtech.jellyfin.presentation.film.components.ItemPoster
import dev.jdtech.jellyfin.presentation.film.components.ItemsRow
import dev.jdtech.jellyfin.presentation.film.components.LoadingOrError
import dev.jdtech.jellyfin.presentation.film.components.OverviewText
import dev.jdtech.jellyfin.presentation.film.components.SeasonSelectionDialog
import dev.jdtech.jellyfin.presentation.film.components.TaglineText
import dev.jdtech.jellyfin.presentation.film.components.extractArtworkColors
import dev.jdtech.jellyfin.presentation.film.components.rememberArtworkColorScheme
import dev.jdtech.jellyfin.presentation.film.components.rememberArtworkState
import dev.jdtech.jellyfin.presentation.film.components.rememberTopBarBackgroundAlpha
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.presentation.utils.LightStatusBarOverArtwork
import dev.jdtech.jellyfin.presentation.utils.rememberSafePadding
import dev.jdtech.jellyfin.presentation.utils.useWideItemLayout
import dev.jdtech.jellyfin.utils.AfterFirstFrame
import dev.jdtech.jellyfin.utils.ObserveAsEvents
import dev.jdtech.jellyfin.utils.ReloadOnResume
import dev.jdtech.jellyfin.utils.copyOnLongClick
import dev.jdtech.jellyfin.utils.getShowDateString

@Composable
fun ShowScreen(
    showId: ItemId,
    navigateBack: () -> Unit,
    navigateHome: () -> Unit,
    navigateToItem: (item: Item) -> Unit,
    navigateToPerson: (personId: ItemId) -> Unit,
    downloadsOnly: Boolean = false,
    viewModel: ShowViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val castPlayback = LocalCastPlayback.current
    val uriHandler = LocalUriHandler.current

    val state by viewModel.state.collectAsStateWithLifecycle()

    ReloadOnResume(
        shouldReload = { viewModel.shouldReload(showId, downloadsOnly, stopEventFollows = true) },
    ) {
        viewModel.loadShow(showId = showId, downloadsOnly = downloadsOnly)
    }

    // CE (#332): the rows below the page only once the show is on screen.
    AfterFirstFrame(state.show?.id) { id -> viewModel.loadRelated(id) }

    ObserveAsEvents(viewModel.events) { event ->
        when (event) {
            is ShowEvent.DownloadResult -> {
                val message =
                    when {
                        event.started == 0 && event.skipped > 0 ->
                            context.getString(CoreR.string.download_all_already_downloaded)
                        event.failed > 0 ->
                            context.getString(
                                CoreR.string.download_started_with_errors,
                                event.started,
                                event.failed,
                            )
                        event.skipped > 0 ->
                            context.getString(
                                CoreR.string.download_started_with_skipped,
                                event.started,
                                event.skipped,
                            )
                        else -> context.getString(CoreR.string.download_started, event.started)
                    }
                Toast.makeText(context, message, Toast.LENGTH_LONG).show()
            }
        }
    }

    // CE (#636): the questions of a season download, shared by the phone and wide layouts: which
    // episodes (only when some are watched), then the quality.
    val downloadPrompt by viewModel.downloadPrompt.collectAsStateWithLifecycle()
    when (val prompt = downloadPrompt) {
        is DownloadPrompt.Episodes ->
            DownloadUnwatchedDialog(
                choice = prompt.choice,
                onSelect = { unwatchedOnly -> viewModel.chooseEpisodes(unwatchedOnly) },
                onDismiss = { viewModel.dismissDownloadPrompt() },
            )
        // #1294: the versions of the first episode it queues; the others follow the pick.
        is DownloadPrompt.Quality ->
            DownloadQualityDialog(
                capped = state.cappedDownloads,
                onSelect = { maxBitrate -> viewModel.chooseQuality(maxBitrate) },
                onDismiss = { viewModel.dismissDownloadPrompt() },
                item = prompt.first,
                onSelectVersion = { maxBitrate, sourceId ->
                    viewModel.chooseQuality(maxBitrate, sourceId)
                },
                firstOfSeveral = true,
            )
        DownloadPrompt.Loading,
        null -> Unit
    }

    ShowScreenLayout(
        state = state,
        onAction = { action ->
            when (action) {
                is ShowAction.Play -> {
                    // CE (#626): on the Cast receiver when one is connected.
                    if (!castPlayback.play(showId, ItemKind.SERIES, false, null, shuffle = false)) {
                        val intent = Intent(context, PlayerActivity::class.java)
                        intent.putExtra("itemId", showId.asString())
                        intent.putExtra("itemKind", ItemKind.SERIES.serialName)
                        context.startActivity(intent)
                    }
                }
                // CE (#638): every season's episodes, Specials left out, in random order.
                is ShowAction.Shuffle -> {
                    // On the Cast receiver when one is connected, as Play does (#626).
                    if (!castPlayback.play(showId, ItemKind.SERIES, false, null, shuffle = true)) {
                        val intent = Intent(context, PlayerActivity::class.java)
                        intent.putExtra("itemId", showId.asString())
                        intent.putExtra("itemKind", ItemKind.SERIES.serialName)
                        intent.putExtra("shuffle", true)
                        context.startActivity(intent)
                    }
                }
                is ShowAction.PlayTrailer -> {
                    try {
                        uriHandler.openUri(action.trailer)
                    } catch (e: IllegalArgumentException) {
                        Toast.makeText(context, e.localizedMessage, Toast.LENGTH_SHORT).show()
                    }
                }
                is ShowAction.PlayExtra -> playExtra(context, action.extraId)
                is ShowAction.OpenExternalLink -> openExternalLink(context, uriHandler, action.url)
                is ShowAction.OnBackClick -> navigateBack()
                is ShowAction.OnHomeClick -> navigateHome()
                is ShowAction.NavigateToItem -> navigateToItem(action.item)
                is ShowAction.NavigateToPerson -> navigateToPerson(action.personId)
                else -> Unit
            }
            viewModel.onAction(action)
        },
        onDownloadSeasons = { seasonIds -> viewModel.downloadSeasons(seasonIds) },
        onDeleteShowDownloads = { viewModel.deleteShowDownloads() },
    )
}

/** The seasons row, found by the profile journey as a resource id (#1159). */
private const val SHOW_SEASONS_TAG = "ce_show_seasons"

@Composable
private fun ShowScreenLayout(
    state: ShowState,
    onAction: (ShowAction) -> Unit,
    onDownloadSeasons: (seasonIds: Set<ItemId>) -> Unit,
    onDeleteShowDownloads: () -> Unit,
) {
    // CE: medium and expanded windows get the hero layout (docs/tablet/4-design.md §6).
    if (useWideItemLayout()) {
        ShowWideLayout(state, onAction, onDownloadSeasons, onDeleteShowDownloads)
        return
    }

    val safePadding = rememberSafePadding()

    val paddingStart = safePadding.start + MaterialTheme.spacings.default
    val paddingEnd = safePadding.end + MaterialTheme.spacings.default
    val paddingBottom = safePadding.bottom + MaterialTheme.spacings.default

    val scrollState = rememberScrollState()
    // CE (#437): the artwork under the top bar, if any; shared by the header and the bar.
    val artwork = rememberArtworkState(state.show, ArtworkPlacement.Header)
    val darkTheme = MaterialTheme.colorScheme.background.luminance() < 0.5f
    var extractedColors by remember(state.show?.id, darkTheme) { mutableStateOf<ArtworkColors?>(null) }
    val artworkColorScheme = rememberArtworkColorScheme(extractedColors, MaterialTheme.colorScheme)
    val coroutineScope = rememberCoroutineScope()

    var seasonSelectionDialogOpen by remember { mutableStateOf(false) }

    MaterialTheme(colorScheme = artworkColorScheme) {
        CompositionLocalProvider(LocalContentColor provides artworkColorScheme.onBackground) {
            Box(modifier = Modifier.fillMaxSize().background(artworkColorScheme.background)) {
                state.show?.let { show ->
                    Column(modifier = Modifier.fillMaxWidth().verticalScroll(scrollState)) {
                        DetailHeroHeader(
                            item = show,
                            scrollState = scrollState,
                            artwork = artwork,
                            pageColor = artworkColorScheme.background,
                            originalTitle = show.originalTitle,
                            onBitmapLoaded = { bitmap ->
                                coroutineScope.launch {
                                    extractedColors =
                                        withContext(Dispatchers.Default) {
                                            extractArtworkColors(bitmap, darkTheme)
                                        }
                                }
                            },
                        )
                Column(modifier = Modifier.padding(start = paddingStart, end = paddingEnd)) {
                    Spacer(Modifier.height(MaterialTheme.spacings.small))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement =
                            Arrangement.spacedBy(
                                MaterialTheme.spacings.small,
                                Alignment.CenterHorizontally,
                            ),
                        verticalArrangement =
                            Arrangement.spacedBy(MaterialTheme.spacings.extraSmall),
                        itemVerticalAlignment = Alignment.CenterVertically,
                    ) {
                        val dateText = getShowDateString(show)
                        Text(
                            text = dateText,
                            modifier = Modifier.copyOnLongClick(dateText),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        val runtimeText =
                            stringResource(
                                CoreR.string.runtime_minutes,
                                Ticks.toMinutes(show.runtimeTicks),
                            )
                        Text(
                            text = runtimeText,
                            modifier = Modifier.copyOnLongClick(runtimeText),
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        show.officialRating?.let { officialRating ->
                            Text(
                                text = officialRating,
                                modifier = Modifier.copyOnLongClick(officialRating),
                                style = MaterialTheme.typography.bodyMedium,
                            )
                        }
                        show.communityRating?.let { communityRating ->
                            val ratingText = "%.1f".format(communityRating)
                            Row(
                                modifier = Modifier.copyOnLongClick(ratingText),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    painter = painterResource(CoreR.drawable.ic_star),
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.tertiary,
                                )
                                Spacer(Modifier.width(MaterialTheme.spacings.extraSmall))
                                Text(
                                    text = "%.1f".format(communityRating),
                                    style = MaterialTheme.typography.bodyMedium,
                                )
                            }
                        }
                        CriticRating(show.criticRating)
                    }
                    Box(
                        modifier = Modifier.fillMaxWidth(),
                        contentAlignment = Alignment.Center,
                    ) {
                        AirScheduleText(show)
                    }
                    Spacer(Modifier.height(MaterialTheme.spacings.small))
                    // CE (#331)
                    ExternalRatingsRow(
                        state.externalRatings,
                        Modifier.align(Alignment.CenterHorizontally)
                            .padding(bottom = MaterialTheme.spacings.small),
                    )
                    DetailActionButtons(
                        item = show,
                        downloaderState =
                            if (state.seasons.isNotEmpty()) DownloaderState() else null,
                        onPlayClick = { startFromBeginning ->
                            onAction(ShowAction.Play(startFromBeginning = startFromBeginning))
                        },
                        onShuffleClick = { onAction(ShowAction.Shuffle) },
                        onMarkAsPlayedClick = {
                            when (show.played) {
                                true -> onAction(ShowAction.UnmarkAsPlayed)
                                false -> onAction(ShowAction.MarkAsPlayed)
                            }
                        },
                        onMarkAsFavoriteClick = {
                            when (show.favorite) {
                                true -> onAction(ShowAction.UnmarkAsFavorite)
                                false -> onAction(ShowAction.MarkAsFavorite)
                            }
                        },
                        onDownloadClick = {
                            if (state.downloadableSeasons.isNotEmpty()) {
                                seasonSelectionDialogOpen = true
                            }
                        },
                        onDownloadCancelClick = {},
                        onDownloadDeleteClick = onDeleteShowDownloads,
                        onTrailerClick = { uri -> onAction(ShowAction.PlayTrailer(uri)) },
                        modifier = Modifier.fillMaxWidth(),
                        canPlay = state.seasons.isNotEmpty(),
                        canDownload = state.canDownload,
                        isDownloaded = state.hasDownloads,
                        hasMoreToDownload =
                            state.seasonDownloadInfo.values.any {
                                it.canDownload && it.downloadedCount < it.totalCount
                            },
                    )
                    Spacer(Modifier.height(MaterialTheme.spacings.small))
                    show.tagline?.let { tagline ->
                        TaglineText(tagline)
                        Spacer(Modifier.height(MaterialTheme.spacings.small))
                    }
                    OverviewText(text = show.overview, maxCollapsedLines = 3)
                    Spacer(Modifier.height(MaterialTheme.spacings.medium))
                    InfoText(
                        genres = show.genres,
                        director = state.director,
                        writers = state.writers,
                        studios = show.studios,
                        studiosAreNetworks = true,
                    )
                    ShowLinks(show, onAction)
                    Spacer(Modifier.height(MaterialTheme.spacings.medium))
                    state.nextUp?.let { nextUp ->
                        // CE (#618): a hidden Next Up is only its number, until held.
                        val hidden = LocalSpoilers.current.hides(nextUp)
                        Text(
                            text = stringResource(CoreR.string.next_up),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(MaterialTheme.spacings.small))
                        Column(
                            modifier =
                                Modifier.fillMaxWidth(0.7f)
                                    .widthIn(max = 294.dp)
                                    .clip(MaterialTheme.shapes.small)
                                    .then(
                                        if (hidden) {
                                            Modifier.revealOnLongClick(nextUp) {
                                                onAction(ShowAction.NavigateToItem(nextUp))
                                            }
                                        } else {
                                            Modifier.clickable {
                                                onAction(ShowAction.NavigateToItem(nextUp))
                                            }
                                        },
                                    ),
                        ) {
                            ItemPoster(
                                item = nextUp,
                                direction = Direction.HORIZONTAL,
                                modifier =
                                    Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium),
                            )
                            Spacer(Modifier.height(MaterialTheme.spacings.extraSmall))
                            Text(
                                text = spoilerFreeEpisodeLine(nextUp, hidden),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.height(MaterialTheme.spacings.medium))
                    }
                }

                if (state.seasons.isNotEmpty()) {
                    Column(modifier = Modifier.padding(start = paddingStart, end = paddingEnd)) {
                        Text(
                            text = stringResource(CoreR.string.seasons),
                            style = MaterialTheme.typography.titleMedium,
                        )
                        Spacer(Modifier.height(MaterialTheme.spacings.small))
                    }
                    LazyRow(
                        contentPadding = PaddingValues(start = paddingStart, end = paddingEnd),
                        horizontalArrangement =
                            Arrangement.spacedBy(MaterialTheme.spacings.default),
                        // #1159: the baseline profile journey finds the seasons by this tag.
                        modifier =
                            Modifier.semantics { testTagsAsResourceId = true }
                                .testTag(SHOW_SEASONS_TAG),
                    ) {
                        items(items = state.seasons, key = { item -> item.id }) { season ->
                            ItemCard(
                                item = season,
                                direction = Direction.VERTICAL,
                                onClick = { onAction(ShowAction.NavigateToItem(season)) },
                            )
                        }
                    }
                    Spacer(Modifier.height(MaterialTheme.spacings.medium))
                }

                if (state.actors.isNotEmpty()) {
                    ActorsRow(
                        actors = state.actors,
                        onActorClick = { personId ->
                            onAction(ShowAction.NavigateToPerson(personId))
                        },
                        contentPadding = PaddingValues(start = paddingStart, end = paddingEnd),
                    )
                    Spacer(Modifier.height(MaterialTheme.spacings.medium))
                }
                ShowRelatedRows(
                    state = state,
                    onAction = onAction,
                    contentPadding = PaddingValues(start = paddingStart, end = paddingEnd),
                )
                Spacer(Modifier.height(paddingBottom))
            }
        }
            ?: run {
                LoadingOrError(
                    error = state.error,
                    onRetryClick = { onAction(ShowAction.OnRetryClick) },
                )
            }

        LightStatusBarOverArtwork(artwork.hasArtwork, rememberTopBarBackgroundAlpha(scrollState))
        DetailTopBar(
            onBackClick = { onAction(ShowAction.OnBackClick) },
            backgroundAlpha = rememberTopBarBackgroundAlpha(scrollState),
            overArtwork = artwork.hasArtwork,
        )

        if (seasonSelectionDialogOpen && state.downloadableSeasons.isNotEmpty()) {
            SeasonSelectionDialog(
                seasons = state.downloadableSeasons,
                onConfirm = { selectedSeasonIds ->
                    onDownloadSeasons(selectedSeasonIds)
                    seasonSelectionDialogOpen = false
                },
                onDismiss = { seasonSelectionDialogOpen = false },
                seasonDownloadInfo = state.seasonDownloadInfo,
            )
        }
            }
        }
    }
}

/** CE (#332): the show's outside links, below the info text. */
@Composable
internal fun ShowLinks(show: Show, onAction: (ShowAction) -> Unit) {
    if (show.externalLinks.isEmpty()) return
    Spacer(Modifier.height(MaterialTheme.spacings.medium))
    ExternalLinksRow(show.externalLinks) { url -> onAction(ShowAction.OpenExternalLink(url)) }
}

/** CE (#332): extras and "More like this", loaded after the page. */
@Composable
internal fun ShowRelatedRows(
    state: ShowState,
    onAction: (ShowAction) -> Unit,
    contentPadding: PaddingValues,
) {
    ItemsRow(
        title = stringResource(CoreR.string.item_extras),
        items = state.related.extras,
        direction = Direction.HORIZONTAL,
        onItemClick = { onAction(ShowAction.PlayExtra(it.id)) },
        contentPadding = contentPadding,
    )
    ItemsRow(
        title = stringResource(CoreR.string.item_more_like_this),
        items = state.related.similar,
        direction = Direction.VERTICAL,
        onItemClick = { onAction(ShowAction.NavigateToItem(it)) },
        contentPadding = contentPadding,
    )
}

@PreviewScreenSizes
@Composable
private fun EpisodeScreenLayoutPreview() {
    FindroidTheme {
        ShowScreenLayout(
            state = ShowState(show = dummyShow),
            onAction = {},
            onDownloadSeasons = {},
            onDeleteShowDownloads = {},
        )
    }
}
