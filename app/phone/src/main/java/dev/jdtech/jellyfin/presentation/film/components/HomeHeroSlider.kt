package dev.jdtech.jellyfin.presentation.film.components

import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.os.Build
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import coil3.SingletonImageLoader
import coil3.compose.AsyncImage
import coil3.request.ImageRequest
import coil3.request.allowHardware
import coil3.toBitmap
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.dummy.dummyMovies
import dev.jdtech.jellyfin.core.presentation.spoiler.LocalSpoilers
import dev.jdtech.jellyfin.domain.catalog.model.Episode
import dev.jdtech.jellyfin.domain.catalog.model.Item
import dev.jdtech.jellyfin.domain.catalog.model.Movie
import dev.jdtech.jellyfin.domain.catalog.model.Show
import dev.jdtech.jellyfin.domain.common.rule.Ticks
import dev.jdtech.jellyfin.film.presentation.home.HomeAction
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.presentation.utils.Layout
import dev.jdtech.jellyfin.presentation.utils.LightStatusBarWhile
import dev.jdtech.jellyfin.presentation.utils.rememberSafePadding
import dev.jdtech.jellyfin.utils.copyOnLongClick
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.absoluteValue
import kotlin.math.max
import kotlinx.coroutines.flow.first

internal const val HERO_AUTO_ADVANCE_MS = 5000L
internal const val HERO_SLIDE_TRANSITION_MS = 550
internal const val HERO_INDICATORS_TAG = "home_hero_indicators"
internal const val HERO_LOGO_TAG = "home_hero_logo"
private val HERO_LOGO_MAX_WIDTH = 260.dp
private val HERO_LOGO_MIN_HEIGHT = 48.dp
private val HERO_LOGO_MAX_HEIGHT = 76.dp
private const val LOGO_SAMPLE_GRID = 32
private const val LOGO_ALPHA_THRESHOLD = 64
private const val LOGO_LIGHT_LUMINANCE_THRESHOLD = 0.72f
private const val LOGO_DARK_LUMINANCE_THRESHOLD = 0.18f
private const val LOGO_MONOCHROME_SATURATION_THRESHOLD = 0.22f
private const val LOGO_METRICS_CACHE_LIMIT = 64

internal enum class HeroLogoTreatment {
    /** Logo already has good contrast against the background; render untouched. */
    NONE,

    /** Monochrome low-contrast logo (e.g. white on light, black on dark); tint to onBackground. */
    TINT_ON_BACKGROUND,

    /** Colorful low-contrast logo; keep colors and add a subtle contrast drop shadow behind it. */
    DROP_SHADOW,
}

internal data class HeroLogoMetrics(val averageLuminance: Float, val averageSaturation: Float)

private val heroLogoMetricsCache = ConcurrentHashMap<String, HeroLogoMetrics>()

private fun cacheHeroLogoMetrics(uri: String, metrics: HeroLogoMetrics) {
    if (heroLogoMetricsCache.size >= LOGO_METRICS_CACHE_LIMIT) {
        heroLogoMetricsCache.clear()
    }
    heroLogoMetricsCache[uri] = metrics
}

internal fun measureHeroLogoMetrics(bitmap: Bitmap): HeroLogoMetrics? {
    if (bitmap.isRecycled || bitmap.width <= 0 || bitmap.height <= 0) return null
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && bitmap.config == Bitmap.Config.HARDWARE) {
        return null
    }

    val stepX = max(1, bitmap.width / LOGO_SAMPLE_GRID)
    val stepY = max(1, bitmap.height / LOGO_SAMPLE_GRID)
    var luminanceSum = 0f
    var saturationSum = 0f
    var weightSum = 0f

    var y = 0
    while (y < bitmap.height) {
        var x = 0
        while (x < bitmap.width) {
            val pixel = bitmap.getPixel(x, y)
            val alpha = AndroidColor.alpha(pixel)
            if (alpha >= LOGO_ALPHA_THRESHOLD) {
                val weight = alpha / 255f
                val r = AndroidColor.red(pixel) / 255f
                val g = AndroidColor.green(pixel) / 255f
                val b = AndroidColor.blue(pixel) / 255f
                val luminance = 0.2126f * r + 0.7152f * g + 0.0722f * b
                val maxChannel = maxOf(r, g, b)
                val minChannel = minOf(r, g, b)
                val saturation =
                    if (maxChannel > 0f) (maxChannel - minChannel) / maxChannel else 0f
                luminanceSum += luminance * weight
                saturationSum += saturation * weight
                weightSum += weight
            }
            x += stepX
        }
        y += stepY
    }

    if (weightSum <= 0f) return null
    return HeroLogoMetrics(
        averageLuminance = luminanceSum / weightSum,
        averageSaturation = saturationSum / weightSum,
    )
}

internal fun chooseHeroLogoTreatment(
    metrics: HeroLogoMetrics?,
    darkTheme: Boolean,
): HeroLogoTreatment {
    if (metrics == null) return HeroLogoTreatment.NONE
    return if (!darkTheme) {
        if (metrics.averageLuminance >= LOGO_LIGHT_LUMINANCE_THRESHOLD) {
            if (metrics.averageSaturation <= LOGO_MONOCHROME_SATURATION_THRESHOLD) {
                HeroLogoTreatment.TINT_ON_BACKGROUND
            } else {
                HeroLogoTreatment.DROP_SHADOW
            }
        } else {
            HeroLogoTreatment.NONE
        }
    } else {
        if (metrics.averageLuminance <= LOGO_DARK_LUMINANCE_THRESHOLD) {
            if (metrics.averageSaturation <= LOGO_MONOCHROME_SATURATION_THRESHOLD) {
                HeroLogoTreatment.TINT_ON_BACKGROUND
            } else {
                HeroLogoTreatment.DROP_SHADOW
            }
        } else {
            HeroLogoTreatment.NONE
        }
    }
}

internal fun heroLogoUri(item: Item): String? =
    when (item) {
        is Episode -> item.images.showLogo
        else -> item.images.logo
    }?.takeIf { it.isNotBlank() }

internal fun heroVirtualPageCount(itemCount: Int): Int =
    if (itemCount > 1) Int.MAX_VALUE else itemCount.coerceAtLeast(0)

internal fun heroInitialPage(itemCount: Int): Int {
    if (itemCount <= 1) return 0
    val mid = Int.MAX_VALUE / 2
    return mid - (mid % itemCount)
}

internal fun heroLogicalIndex(virtualPage: Int, itemCount: Int): Int {
    if (itemCount <= 0) return 0
    val mod = virtualPage % itemCount
    return if (mod < 0) mod + itemCount else mod
}

internal fun heroNextLogicalIndex(currentLogicalIndex: Int, itemCount: Int): Int {
    if (itemCount <= 1) return 0
    return (heroLogicalIndex(currentLogicalIndex, itemCount) + 1) % itemCount
}

internal fun formatHeroRuntime(runtimeTicks: Long): String? {
    val minutes = Ticks.toMinutes(runtimeTicks)
    if (minutes <= 0L) return null
    val hours = minutes / 60L
    val remaining = minutes % 60L
    return when {
        hours <= 0L -> "${minutes}m"
        remaining == 0L -> "${hours}h"
        else -> "${hours}h ${remaining}m"
    }
}

@Immutable
internal data class HeroMetadata(
    val rating: String?,
    val year: String?,
    val runtime: String?,
    val ageRating: String?,
) {
    val detailParts: List<String>
        get() = listOfNotNull(year, runtime, ageRating)

    val isEmpty: Boolean
        get() = rating == null && detailParts.isEmpty()
}

internal fun extractHeroMetadata(item: Item): HeroMetadata {
    val rating =
        when (item) {
            is Movie -> item.communityRating
            is Show -> item.communityRating
            else -> null
        }?.takeIf { it > 0f }?.let { String.format(Locale.US, "%.1f", it) }

    val year =
        when (item) {
            is Movie -> item.productionYear ?: item.premiereDate?.year
            is Show -> item.productionYear
            is Episode -> item.premiereDate?.year
            else -> null
        }?.toString()

    val runtime = formatHeroRuntime(item.runtimeTicks)

    val ageRating =
        when (item) {
            is Movie -> item.officialRating
            is Show -> item.officialRating
            else -> null
        }?.trim()?.takeIf { it.isNotEmpty() }

    return HeroMetadata(
        rating = rating,
        year = year,
        runtime = runtime,
        ageRating = ageRating,
    )
}

/**
 * Full-bleed edge-to-edge hero suggestions slider for Home.
 *
 * Shows a ~60% screen-height backdrop fading smoothly into the page background, with lower-left
 * title, metadata, and 2-line overview, and bottom-right page indicators where the active pill
 * fills over [HERO_AUTO_ADVANCE_MS] in the draw phase without recomposing the page.
 */
@Composable
fun HomeHeroSlider(
    items: List<Item>,
    itemsPadding: PaddingValues,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
    isAtTop: Boolean = false,
    isUnderStatusBar: () -> Boolean = { isAtTop },
    isVisible: () -> Boolean = { true },
    isParentScrolling: () -> Boolean = { false },
) {
    if (items.isEmpty()) return

    val itemIds = remember(items) { items.map { it.id } }
    key(itemIds) {
        HomeHeroSliderContent(
            items = items,
            itemsPadding = itemsPadding,
            onAction = onAction,
            modifier = modifier,
            isAtTop = isAtTop,
            isUnderStatusBar = isUnderStatusBar,
            isVisible = isVisible,
            isParentScrolling = isParentScrolling,
        )
    }
}

@Composable
private fun HomeHeroSliderContent(
    items: List<Item>,
    itemsPadding: PaddingValues,
    onAction: (HomeAction) -> Unit,
    modifier: Modifier = Modifier,
    isAtTop: Boolean,
    isUnderStatusBar: () -> Boolean,
    isVisible: () -> Boolean,
    isParentScrolling: () -> Boolean,
) {
    val context = LocalContext.current
    val layoutDirection = LocalLayoutDirection.current
    val safePadding = rememberSafePadding(handleStartInsets = false)
    val windowHeight =
        with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() }
    val heroHeight = maxOf(280.dp, windowHeight * 0.60f)

    val pageCount = heroVirtualPageCount(items.size)
    val initialPage = remember(items.size) { heroInitialPage(items.size) }
    val pagerState = rememberPagerState(initialPage = initialPage, pageCount = { pageCount })

    var isTouched by remember { mutableStateOf(false) }
    val isDragged by pagerState.interactionSource.collectIsDraggedAsState()
    val visible by remember(isVisible) { derivedStateOf { isVisible() } }
    val parentScrolling by remember(isParentScrolling) { derivedStateOf { isParentScrolling() } }
    val underStatusBar by remember(isUnderStatusBar) { derivedStateOf { isUnderStatusBar() } }

    val lifecycleOwner = LocalLifecycleOwner.current
    var isAppInForeground by
        remember(lifecycleOwner) {
            mutableStateOf(lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED))
        }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, _ ->
            isAppInForeground =
                lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val settledLogicalIndex = heroLogicalIndex(pagerState.settledPage, items.size)
    val currentLogicalIndex = heroLogicalIndex(pagerState.currentPage, items.size)

    // Keep light status-bar icons while the hero's artwork sits behind the status bar.
    val currentItem = items[currentLogicalIndex]
    val currentArtwork = rememberArtworkState(currentItem, ArtworkPlacement.Carousel)
    LightStatusBarWhile(isAtTop && underStatusBar && currentArtwork.hasArtwork)

    // Preload the next slide's backdrop and logo so transitions are instant.
    val hideStill = LocalSpoilers.current.hides(items.getOrNull(heroNextLogicalIndex(settledLogicalIndex, items.size)))
    LaunchedEffect(settledLogicalIndex, items, hideStill) {
        if (items.size <= 1) return@LaunchedEffect
        val nextItem = items[heroNextLogicalIndex(settledLogicalIndex, items.size)]
        val loader = SingletonImageLoader.get(context)
        artworkSources(nextItem, ArtworkPlacement.Carousel, hideStill = hideStill)
            .firstOrNull()
            ?.uri
            ?.resolveIn(context)
            ?.toString()
            ?.let { nextUri ->
                loader.enqueue(ImageRequest.Builder(context).data(nextUri).build())
            }
        heroLogoUri(nextItem)?.resolveIn(context)?.let { nextLogoUri ->
            loader.enqueue(
                ImageRequest.Builder(context)
                    .data(nextLogoUri)
                    .allowHardware(false)
                    .build(),
            )
        }
    }

    // Progress animates via Animatable and is read only inside HeroPageIndicators' drawBehind.
    val progress = remember { Animatable(0f) }
    var progressPage by remember { mutableIntStateOf(pagerState.settledPage) }
    val isRunning =
        items.size > 1 &&
            !isTouched &&
            !isDragged &&
            visible &&
            isAppInForeground &&
            !parentScrolling

    LaunchedEffect(pagerState.settledPage, isRunning, items.size) {
        val page = pagerState.settledPage
        if (progressPage != page) {
            progressPage = page
            progress.snapTo(0f)
        }
        if (!isRunning) return@LaunchedEffect
        if (pagerState.isScrollInProgress) {
            snapshotFlow { pagerState.isScrollInProgress }.first { !it }
        }
        val remainingFraction = (1f - progress.value).coerceIn(0f, 1f)
        val remainingMillis = (remainingFraction * HERO_AUTO_ADVANCE_MS).toInt()
        if (remainingMillis > 0) {
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = remainingMillis, easing = LinearEasing),
            )
        }
        if (progress.value >= 0.999f) {
            pagerState.animateScrollToPage(
                page = page + 1,
                animationSpec =
                    tween(durationMillis = HERO_SLIDE_TRANSITION_MS, easing = FastOutSlowInEasing),
            )
        }
    }

    val startPadding = itemsPadding.calculateStartPadding(layoutDirection)
    val endPadding = itemsPadding.calculateEndPadding(layoutDirection)

    Box(
        modifier =
            modifier
                .fillMaxWidth()
                .height(heroHeight)
                .clipToBounds()
                .pointerInput(Unit) {
                    awaitEachGesture {
                        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                        isTouched = true
                        try {
                            do {
                                val event = awaitPointerEvent(pass = PointerEventPass.Initial)
                            } while (event.changes.any { it.pressed })
                        } finally {
                            isTouched = false
                        }
                    }
                },
    ) {
        HorizontalPager(
            state = pagerState,
            beyondViewportPageCount = 1,
            modifier = Modifier.fillMaxSize(),
        ) { virtualPage ->
            val item = items[heroLogicalIndex(virtualPage, items.size)]
            HomeHeroSlide(
                item = item,
                onAction = onAction,
                startPadding = startPadding,
                endPadding = endPadding,
                hasIndicators = items.size > 1,
                canFocus = virtualPage == pagerState.settledPage,
                pageOffsetProvider = {
                    (pagerState.currentPage - virtualPage) + pagerState.currentPageOffsetFraction
                },
            )
        }

        // Gentle dark top gradient behind the status bar so light status-bar icons stay legible
        // even over bright images.
        if (isAtTop && currentArtwork.hasArtwork) {
            val topScrimHeight = safePadding.top + 48.dp
            Spacer(
                modifier =
                    Modifier.align(Alignment.TopCenter)
                        .fillMaxWidth()
                        .height(topScrimHeight)
                        .drawWithCache {
                            val brush =
                                Brush.verticalGradient(
                                    0.0f to Color.Black.copy(alpha = 0.44f),
                                    0.55f to Color.Black.copy(alpha = 0.18f),
                                    1.0f to Color.Transparent,
                                )
                            onDrawBehind { drawRect(brush = brush) }
                        },
            )
        }

        if (items.size > 1) {
            HeroPageIndicators(
                count = items.size,
                activeIndex = currentLogicalIndex,
                progressProvider = { progress.value },
                modifier =
                    Modifier.align(Alignment.BottomEnd)
                        .padding(end = endPadding, bottom = 12.dp)
                        .testTag(HERO_INDICATORS_TAG),
            )
        }
    }
}

@Composable
private fun HomeHeroSlide(
    item: Item,
    onAction: (HomeAction) -> Unit,
    startPadding: Dp,
    endPadding: Dp,
    hasIndicators: Boolean,
    canFocus: Boolean,
    pageOffsetProvider: () -> Float,
) {
    val context = LocalContext.current
    val background = MaterialTheme.colorScheme.background
    val darkTheme = background.luminance() < 0.5f
    val starColor = if (darkTheme) Color(0xFFF5C518) else Color(0xFFE09F00)
    val artwork = rememberArtworkState(item, ArtworkPlacement.Carousel)
    val metadata = remember(item) { extractHeroMetadata(item) }
    val logoUri = remember(item) { heroLogoUri(item) }
    var logoFailed by remember(item.id, logoUri) { mutableStateOf(false) }
    var logoMetrics by
        remember(item.id, logoUri) { mutableStateOf(logoUri?.let { heroLogoMetricsCache[it] }) }
    val logoRequest =
        remember(context, logoUri) {
            logoUri?.let {
                ImageRequest.Builder(context)
                    .data(it.resolveIn(context))
                    .allowHardware(false)
                    .build()
            }
        }
    val logoTreatment = chooseHeroLogoTreatment(logoMetrics, darkTheme)

    Box(
        modifier =
            Modifier.fillMaxSize()
                .focusProperties { this.canFocus = canFocus }
                .copyOnLongClick(
                    text = item.name,
                    onClick = { onAction(HomeAction.OnItemClick(item)) },
                ),
    ) {
        if (artwork.hasArtwork) {
            ArtworkBackdrop(
                state = artwork,
                contentDescription =
                    stringResource(CoreR.string.image_description_backdrop, item.name),
                alignment = Alignment.TopCenter,
                modifier =
                    Modifier.fillMaxSize().graphicsLayer {
                        val offset = pageOffsetProvider().absoluteValue.coerceIn(0f, 1f)
                        alpha = 1f - (offset * 0.65f)
                        val scale = 1f + (offset * 0.04f)
                        scaleX = scale
                        scaleY = scale
                    },
            )
        } else {
            Spacer(
                modifier =
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer),
            )
        }

        // Smooth fade into the page background: keeps the upper artwork clear while guaranteeing
        // high text contrast in both light and dark themes, even over bright images.
        Spacer(
            modifier =
                Modifier.fillMaxSize().drawWithCache {
                    val brush =
                        Brush.verticalGradient(
                            0.00f to Color.Transparent,
                            0.30f to Color.Transparent,
                            0.45f to background.copy(alpha = 0.30f),
                            0.58f to background.copy(alpha = 0.72f),
                            0.70f to background.copy(alpha = 0.92f),
                            0.82f to background.copy(alpha = 0.98f),
                            0.94f to background,
                            1.00f to background,
                        )
                    onDrawBehind { drawRect(brush = brush) }
                },
        )

        Column(
            modifier =
                Modifier.align(Alignment.BottomStart)
                    .widthIn(max = Layout.textMaxWidth)
                    .fillMaxWidth()
                    .padding(
                        start = startPadding,
                        end = endPadding,
                        bottom = if (hasIndicators) 34.dp else 16.dp,
                    )
                    .graphicsLayer {
                        val signedOffset = pageOffsetProvider()
                        val absOffset = signedOffset.absoluteValue.coerceIn(0f, 1f)
                        alpha = (1f - absOffset * 1.35f).coerceIn(0f, 1f)
                        translationX = signedOffset * size.width * 0.08f
                    },
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            if (logoRequest != null && !logoFailed) {
                val logoModifier =
                    Modifier.widthIn(max = HERO_LOGO_MAX_WIDTH)
                        .fillMaxWidth()
                        .heightIn(min = HERO_LOGO_MIN_HEIGHT, max = HERO_LOGO_MAX_HEIGHT)
                val tintFilter =
                    if (logoTreatment == HeroLogoTreatment.TINT_ON_BACKGROUND) {
                        ColorFilter.tint(MaterialTheme.colorScheme.onBackground)
                    } else {
                        null
                    }
                Box {
                    if (logoTreatment == HeroLogoTreatment.DROP_SHADOW) {
                        val shadowColor =
                            if (darkTheme) Color.White.copy(alpha = 0.45f)
                            else Color.Black.copy(alpha = 0.45f)
                        AsyncImage(
                            model = logoRequest,
                            contentDescription = null,
                            contentScale = ContentScale.Fit,
                            alignment = Alignment.BottomStart,
                            colorFilter = ColorFilter.tint(shadowColor),
                            modifier =
                                logoModifier
                                    .offset(y = 1.5.dp)
                                    .blur(4.dp, edgeTreatment = BlurredEdgeTreatment.Unbounded),
                        )
                    }
                    AsyncImage(
                        model = logoRequest,
                        contentDescription = item.name,
                        contentScale = ContentScale.Fit,
                        alignment = Alignment.BottomStart,
                        colorFilter = tintFilter,
                        onSuccess = { state ->
                            val uri = logoUri ?: return@AsyncImage
                            if (logoMetrics == null) {
                                val measured =
                                    runCatching {
                                            measureHeroLogoMetrics(state.result.image.toBitmap())
                                        }
                                        .getOrNull()
                                if (measured != null) {
                                    cacheHeroLogoMetrics(uri, measured)
                                    logoMetrics = measured
                                }
                            }
                        },
                        onError = { logoFailed = true },
                        modifier = logoModifier.testTag(HERO_LOGO_TAG),
                    )
                }
            } else {
                Text(
                    text = item.name,
                    color = MaterialTheme.colorScheme.onBackground,
                    style =
                        MaterialTheme.typography.displayMedium.copy(fontWeight = FontWeight.Bold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            if (!metadata.isEmpty) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    metadata.rating?.let { rating ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                painter = painterResource(CoreR.drawable.ic_star),
                                contentDescription = null,
                                tint = starColor,
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = rating,
                                color = MaterialTheme.colorScheme.onBackground,
                                style =
                                    MaterialTheme.typography.bodyMedium.copy(
                                        fontWeight = FontWeight.SemiBold,
                                    ),
                                maxLines = 1,
                            )
                        }
                    }

                    if (metadata.detailParts.isNotEmpty()) {
                        Text(
                            text = metadata.detailParts.joinToString(" • "),
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }

            if (item.overview.isNotBlank()) {
                Text(
                    text = item.overview,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style =
                        MaterialTheme.typography.bodyMedium.copy(
                            textDirection = TextDirection.Content,
                        ),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun HeroPageIndicators(
    count: Int,
    activeIndex: Int,
    progressProvider: () -> Float,
    modifier: Modifier = Modifier,
) {
    val activeFillColor = MaterialTheme.colorScheme.onBackground
    val trackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.28f)
    val dotSize = 6.dp
    val activeWidth = 28.dp

    Row(
        modifier = modifier.clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (index in 0 until count) {
            val isActive = index == activeIndex
            val pillWidth by
                animateDpAsState(
                    targetValue = if (isActive) activeWidth else dotSize,
                    animationSpec = tween(durationMillis = 250, easing = FastOutSlowInEasing),
                    label = "hero_indicator_width",
                )

            Box(
                modifier =
                    Modifier.width(pillWidth)
                        .height(dotSize)
                        .clip(CircleShape)
                        .drawBehind {
                            val cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                            drawRoundRect(color = trackColor, cornerRadius = cornerRadius)
                            if (isActive) {
                                val fraction = progressProvider().coerceIn(0f, 1f)
                                val fillWidth = size.width * fraction
                                if (fillWidth > 0f) {
                                    val left =
                                        if (layoutDirection == LayoutDirection.Rtl) {
                                            size.width - fillWidth
                                        } else {
                                            0f
                                        }
                                    drawRoundRect(
                                        color = activeFillColor,
                                        topLeft = Offset(left, 0f),
                                        size = Size(fillWidth, size.height),
                                        cornerRadius = cornerRadius,
                                    )
                                }
                            }
                        },
            )
        }
    }
}

@Composable
@Preview(showBackground = true)
private fun HomeHeroSliderPreview() {
    FindroidTheme {
        HomeHeroSlider(
            items = dummyMovies,
            itemsPadding = PaddingValues(horizontal = 24.dp),
            onAction = {},
            isAtTop = true,
        )
    }
}
