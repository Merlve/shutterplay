package dev.jdtech.jellyfin.utils

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.util.AttributeSet
import android.util.TypedValue
import androidx.annotation.ColorInt
import androidx.compose.ui.graphics.toArgb
import androidx.media3.ui.DefaultTimeBar
import androidx.media3.ui.R as Media3R
import androidx.media3.ui.TimeBar
import dev.jdtech.jellyfin.core.presentation.ephyra.SeekBarSegment
import dev.jdtech.jellyfin.core.presentation.ephyra.seekBarSegmentColor
import dev.jdtech.jellyfin.core.presentation.ephyra.seekBarSegments
import dev.jdtech.jellyfin.domain.catalog.model.Segment
import dev.jdtech.jellyfin.presentation.theme.darkScheme
import kotlin.math.max

/**
 * Pure geometry for the split rounded seek bar: a thick rounded played bar on the left, a slim
 * vertical handle with a small gap on each side, and a thick rounded remaining/buffered bar on the
 * right.
 */
internal data class TimeBarGeometry(
    val trackLeft: Float,
    val trackRight: Float,
    val playedRight: Float,
    val handleLeft: Float,
    val handleRight: Float,
    val unplayedLeft: Float,
    val bufferedRight: Float,
) {
    val hasPlayedBar: Boolean
        get() = playedRight - trackLeft > 0.5f

    val hasUnplayedBar: Boolean
        get() = trackRight - unplayedLeft > 0.5f
}

internal fun computeTimeBarGeometry(
    trackLeft: Float,
    trackRight: Float,
    positionMs: Long,
    bufferedMs: Long,
    durationMs: Long,
    handleWidthPx: Float,
    handleGapPx: Float,
): TimeBarGeometry {
    val trackWidth = (trackRight - trackLeft).coerceAtLeast(0f)
    val fraction =
        if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val bufferedFraction =
        if (durationMs > 0L) (bufferedMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f
    val handleCenterX = trackLeft + trackWidth * fraction
    val halfHandle = handleWidthPx / 2f
    val handleLeft = handleCenterX - halfHandle
    val handleRight = handleCenterX + halfHandle
    val playedRight = (handleLeft - handleGapPx).coerceIn(trackLeft, trackRight)
    val unplayedLeft = (handleRight + handleGapPx).coerceIn(trackLeft, trackRight)
    val bufferedRight = (trackLeft + trackWidth * bufferedFraction).coerceIn(unplayedLeft, trackRight)
    return TimeBarGeometry(
        trackLeft = trackLeft,
        trackRight = trackRight,
        playedRight = playedRight,
        handleLeft = handleLeft,
        handleRight = handleRight,
        unplayedLeft = unplayedLeft,
        bufferedRight = bufferedRight,
    )
}

/**
 * media3's time bar rendered as a thick rounded capsule track split around a slim vertical handle
 * with a small gap on each side, preserving buffering, media segment ranges, chapter markers,
 * trickplay scrubbing and drag gestures.
 */
class SegmentTimeBar
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) :
    DefaultTimeBar(context, attrs, defStyleAttr) {
    private val barHeightPx: Float
    private val scrubberPadding: Int
    private val handleWidthPx: Float
    private val handleHeightPx: Float
    private val handleDraggedHeightPx: Float
    private val handleGapPx: Float
    private val chapterTickWidthPx: Float

    private var playedColor: Int
    private var bufferedColor: Int
    private var unplayedColor: Int
    private var handleColor: Int
    private var chapterMarkerColor: Int = Color.WHITE

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val handleShadowPaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(90, 0, 0, 0)
            style = Paint.Style.STROKE
        }
    private val clipPath = Path()
    private val rect = RectF()

    private var positionMs = 0L
    private var bufferedPositionMs = 0L
    private var durationMs = 0L
    private var isScrubbing = false
    private var scrubPositionMs = 0L
    private var segments: List<Segment> = emptyList()
    private var ranges: List<SeekBarSegment> = emptyList()
    private var chapterPositionsMs: LongArray = LongArray(0)

    init {
        fun dpF(value: Float) =
            TypedValue.applyDimension(
                TypedValue.COMPLEX_UNIT_DIP,
                value,
                context.resources.displayMetrics,
            )

        handleWidthPx = dpF(HANDLE_WIDTH_DP)
        handleHeightPx = dpF(HANDLE_HEIGHT_DP)
        handleDraggedHeightPx = dpF(HANDLE_DRAGGED_HEIGHT_DP)
        handleGapPx = dpF(HANDLE_GAP_DP)
        chapterTickWidthPx = dpF(CHAPTER_TICK_WIDTH_DP)
        handleShadowPaint.strokeWidth = dpF(1f)

        val a = context.obtainStyledAttributes(attrs, Media3R.styleable.DefaultTimeBar)
        try {
            barHeightPx =
                a.getDimensionPixelSize(
                        Media3R.styleable.DefaultTimeBar_bar_height,
                        dpF(DEFAULT_BAR_HEIGHT_DP).toInt(),
                    )
                    .toFloat()
            playedColor =
                a.getColor(Media3R.styleable.DefaultTimeBar_played_color, DEFAULT_PLAYED_COLOR)
            bufferedColor =
                a.getColor(
                    Media3R.styleable.DefaultTimeBar_buffered_color,
                    DEFAULT_BUFFERED_COLOR,
                )
            unplayedColor =
                a.getColor(
                    Media3R.styleable.DefaultTimeBar_unplayed_color,
                    DEFAULT_UNPLAYED_COLOR,
                )
            handleColor =
                a.getColor(Media3R.styleable.DefaultTimeBar_scrubber_color, Color.WHITE)
            val scrubber = a.getDrawable(Media3R.styleable.DefaultTimeBar_scrubber_drawable)
            scrubberPadding =
                if (scrubber != null) {
                    (scrubber.minimumWidth + 1) / 2
                } else {
                    val enabled =
                        a.getDimensionPixelSize(
                            Media3R.styleable.DefaultTimeBar_scrubber_enabled_size,
                            dpF(DEFAULT_SCRUBBER_ENABLED_SIZE_DP).toInt(),
                        )
                    val disabled =
                        a.getDimensionPixelSize(
                            Media3R.styleable.DefaultTimeBar_scrubber_disabled_size,
                            dpF(DEFAULT_SCRUBBER_DISABLED_SIZE_DP).toInt(),
                        )
                    val dragged =
                        a.getDimensionPixelSize(
                            Media3R.styleable.DefaultTimeBar_scrubber_dragged_size,
                            dpF(DEFAULT_SCRUBBER_DRAGGED_SIZE_DP).toInt(),
                        )
                    (max(disabled, max(enabled, dragged)) + 1) / 2
                }
        } finally {
            a.recycle()
        }

        // Mirror media3's internal scrub position in real time while dragging.
        addListener(
            object : TimeBar.OnScrubListener {
                override fun onScrubStart(timeBar: TimeBar, position: Long) {
                    isScrubbing = true
                    scrubPositionMs = position
                    invalidate()
                }

                override fun onScrubMove(timeBar: TimeBar, position: Long) {
                    scrubPositionMs = position
                    invalidate()
                }

                override fun onScrubStop(timeBar: TimeBar, position: Long, canceled: Boolean) {
                    isScrubbing = false
                    if (!canceled) positionMs = position
                    invalidate()
                }
            },
        )
    }

    /** The current item's segments; an empty list clears them. */
    fun setSegments(segments: List<Segment>) {
        if (segments == this.segments) return
        this.segments = segments
        updateRanges()
    }

    override fun setPosition(position: Long) {
        positionMs = position
        super.setPosition(position)
        invalidate()
    }

    override fun setBufferedPosition(bufferedPosition: Long) {
        bufferedPositionMs = bufferedPosition
        super.setBufferedPosition(bufferedPosition)
        invalidate()
    }

    override fun setDuration(duration: Long) {
        super.setDuration(duration)
        if (duration == durationMs) return
        durationMs = duration
        updateRanges()
    }

    override fun setAdGroupTimesMs(
        adGroupTimesMs: LongArray?,
        playedAdGroups: BooleanArray?,
        adGroupCount: Int,
    ) {
        chapterPositionsMs =
            if (adGroupTimesMs != null && adGroupCount > 0) {
                adGroupTimesMs.copyOf(minOf(adGroupCount, adGroupTimesMs.size))
            } else {
                LongArray(0)
            }
        super.setAdGroupTimesMs(adGroupTimesMs, playedAdGroups, adGroupCount)
        invalidate()
    }

    override fun setAdMarkerColor(@ColorInt adMarkerColor: Int) {
        chapterMarkerColor = adMarkerColor
        super.setAdMarkerColor(adMarkerColor)
        invalidate()
    }

    override fun setPlayedColor(@ColorInt playedColor: Int) {
        this.playedColor = playedColor
        super.setPlayedColor(playedColor)
        invalidate()
    }

    override fun setBufferedColor(@ColorInt bufferedColor: Int) {
        this.bufferedColor = bufferedColor
        super.setBufferedColor(bufferedColor)
        invalidate()
    }

    override fun setUnplayedColor(@ColorInt unplayedColor: Int) {
        this.unplayedColor = unplayedColor
        super.setUnplayedColor(unplayedColor)
        invalidate()
    }

    override fun setScrubberColor(@ColorInt scrubberColor: Int) {
        this.handleColor = scrubberColor
        super.setScrubberColor(scrubberColor)
        invalidate()
    }

    private fun updateRanges() {
        ranges = seekBarSegments(segments, durationMs)
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val inset = max(scrubberPadding.toFloat(), handleWidthPx / 2f)
        val trackLeft = paddingLeft + inset
        val trackRight = width - paddingRight - inset
        val trackWidth = trackRight - trackLeft
        if (trackWidth <= 0f) return

        val displayPos = if (isScrubbing) scrubPositionMs else positionMs
        val geom =
            computeTimeBarGeometry(
                trackLeft = trackLeft,
                trackRight = trackRight,
                positionMs = displayPos,
                bufferedMs = bufferedPositionMs,
                durationMs = durationMs,
                handleWidthPx = handleWidthPx,
                handleGapPx = handleGapPx,
            )

        val centerY = height / 2f
        val barTop = centerY - barHeightPx / 2f
        val barBottom = centerY + barHeightPx / 2f
        val barRadius = barHeightPx / 2f

        // 1. Played capsule (left of handle gap).
        if (geom.hasPlayedBar) {
            clipPath.reset()
            rect.set(geom.trackLeft, barTop, geom.playedRight, barBottom)
            clipPath.addRoundRect(rect, barRadius, barRadius, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clipPath)
            fillPaint.color = playedColor
            canvas.drawRect(rect, fillPaint)
            drawChapterMarkers(canvas, trackLeft, trackWidth, geom.trackLeft, geom.playedRight, barTop, barBottom)
            canvas.restore()
        }

        // 2. Remaining capsule (right of handle gap): unplayed, buffered, media segments, chapters.
        if (geom.hasUnplayedBar) {
            clipPath.reset()
            rect.set(geom.unplayedLeft, barTop, geom.trackRight, barBottom)
            clipPath.addRoundRect(rect, barRadius, barRadius, Path.Direction.CW)
            canvas.save()
            canvas.clipPath(clipPath)

            fillPaint.color = unplayedColor
            canvas.drawRect(rect, fillPaint)

            if (geom.bufferedRight > geom.unplayedLeft) {
                fillPaint.color = bufferedColor
                canvas.drawRect(geom.unplayedLeft, barTop, geom.bufferedRight, barBottom, fillPaint)
            }

            if (ranges.isNotEmpty()) {
                ranges.forEach { range ->
                    val segLeft = (trackLeft + trackWidth * range.start).coerceAtLeast(geom.unplayedLeft)
                    val segRight = (trackLeft + trackWidth * range.end).coerceAtMost(geom.trackRight)
                    if (segRight > segLeft) {
                        fillPaint.color = darkScheme.seekBarSegmentColor(range.type).toArgb()
                        canvas.drawRect(segLeft, barTop, segRight, barBottom, fillPaint)
                    }
                }
            }

            drawChapterMarkers(canvas, trackLeft, trackWidth, geom.unplayedLeft, geom.trackRight, barTop, barBottom)
            canvas.restore()
        }

        // 3. Slim vertical handle with rounded ends.
        val activeHandleHeight = if (isScrubbing) handleDraggedHeightPx else handleHeightPx
        val handleTop = centerY - activeHandleHeight / 2f
        val handleBottom = centerY + activeHandleHeight / 2f
        val handleRadius = handleWidthPx / 2f
        rect.set(geom.handleLeft, handleTop, geom.handleRight, handleBottom)
        canvas.drawRoundRect(rect, handleRadius, handleRadius, handleShadowPaint)
        fillPaint.color = handleColor
        canvas.drawRoundRect(rect, handleRadius, handleRadius, fillPaint)
    }

    private fun drawChapterMarkers(
        canvas: Canvas,
        trackLeft: Float,
        trackWidth: Float,
        segmentMinX: Float,
        segmentMaxX: Float,
        barTop: Float,
        barBottom: Float,
    ) {
        if (chapterPositionsMs.isEmpty() || durationMs <= 0L) return
        val halfTick = chapterTickWidthPx / 2f
        fillPaint.color = chapterMarkerColor
        for (posMs in chapterPositionsMs) {
            if (posMs <= 0L || posMs >= durationMs) continue
            val cx = trackLeft + trackWidth * (posMs.toFloat() / durationMs.toFloat())
            val left = cx - halfTick
            val right = cx + halfTick
            if (right <= segmentMinX || left >= segmentMaxX) continue
            canvas.drawRect(
                left.coerceAtLeast(segmentMinX),
                barTop,
                right.coerceAtMost(segmentMaxX),
                barBottom,
                fillPaint,
            )
        }
    }

    private companion object {
        const val DEFAULT_BAR_HEIGHT_DP = 8f
        const val DEFAULT_SCRUBBER_ENABLED_SIZE_DP = 4f
        const val DEFAULT_SCRUBBER_DISABLED_SIZE_DP = 4f
        const val DEFAULT_SCRUBBER_DRAGGED_SIZE_DP = 4f
        const val HANDLE_WIDTH_DP = 4f
        const val HANDLE_HEIGHT_DP = 20f
        const val HANDLE_DRAGGED_HEIGHT_DP = 24f
        const val HANDLE_GAP_DP = 4f
        const val CHAPTER_TICK_WIDTH_DP = 2f
        const val DEFAULT_PLAYED_COLOR = Color.WHITE
        val DEFAULT_BUFFERED_COLOR = Color.argb(115, 255, 255, 255)
        val DEFAULT_UNPLAYED_COLOR = Color.argb(77, 255, 255, 255)
    }
}
