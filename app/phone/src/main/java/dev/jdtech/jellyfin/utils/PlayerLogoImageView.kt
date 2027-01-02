package dev.jdtech.jellyfin.utils

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import android.util.AttributeSet
import android.util.TypedValue
import androidx.appcompat.widget.AppCompatImageView
import androidx.core.net.toUri
import dev.jdtech.jellyfin.domain.common.model.asString
import dev.jdtech.jellyfin.player.core.domain.models.PlayerItem
import java.io.File
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Resolves the best image source for the player's title logo:
 * 1. The locally saved logo file under `filesDir/images/<ownerId>/logo` for offline downloads
 *    (episodes use their show's id, movies use their own id).
 * 2. Otherwise [PlayerItem.logoUri] (resolved against [filesDir] if it is a relative local path,
 *    or returned as-is when it is a server URL).
 */
internal fun resolvePlayerLogoSource(filesDir: File, item: PlayerItem?): Any? {
    if (item == null) return null
    val ownerId = item.seriesId ?: item.itemId
    val localFile = File(filesDir, "images/${ownerId.asString()}/logo")
    if (localFile.exists() && localFile.length() > 0L) {
        return localFile
    }
    val raw = item.logoUri?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    val uri = raw.toUri()
    if (uri.scheme == null) {
        val relative = File(filesDir, raw.removePrefix("/"))
        return relative.takeIf { it.exists() && it.length() > 0L }
    }
    return raw
}

/**
 * Displays a movie or show logo in the phone player top bar at its target height (~44 dp) up to
 * [getMaxWidth] without ever stretching or cropping, and draws a subtle soft light contour shadow
 * behind the logo so dark logos remain legible over dark scenes.
 */
class PlayerLogoImageView
@JvmOverloads
constructor(context: Context, attrs: AttributeSet? = null, defStyleAttr: Int = 0) :
    AppCompatImageView(context, attrs, defStyleAttr) {

    private var shadowHalo: HaloBitmap? = null
    private val drawableRect = RectF()
    private val mappedRect = RectF()
    private val haloRect = RectF()
    private val haloDrawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)

    private class HaloBitmap(
        val bitmap: Bitmap,
        val sourceWidth: Int,
        val sourceHeight: Int,
        val padPx: Int,
    )

    override fun setImageDrawable(drawable: Drawable?) {
        super.setImageDrawable(drawable)
        shadowHalo = buildShadowHalo(drawable)
    }

    override fun setImageBitmap(bm: Bitmap?) {
        super.setImageBitmap(bm)
        shadowHalo = buildShadowHalo(drawable)
    }

    override fun onDetachedFromWindow() {
        shadowHalo = null
        super.onDetachedFromWindow()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val d = drawable
        if (d == null || d.intrinsicWidth <= 0 || d.intrinsicHeight <= 0) {
            super.onMeasure(widthMeasureSpec, heightMeasureSpec)
            return
        }
        val aspect = d.intrinsicWidth.toFloat() / d.intrinsicHeight.toFloat()
        val parentMaxW =
            if (MeasureSpec.getMode(widthMeasureSpec) == MeasureSpec.UNSPECIFIED) {
                Int.MAX_VALUE
            } else {
                MeasureSpec.getSize(widthMeasureSpec)
            }
        val parentMaxH =
            if (MeasureSpec.getMode(heightMeasureSpec) == MeasureSpec.UNSPECIFIED) {
                Int.MAX_VALUE
            } else {
                MeasureSpec.getSize(heightMeasureSpec)
            }
        val availW = (min(maxWidth, parentMaxW) - paddingLeft - paddingRight).coerceAtLeast(0)
        val availH = (min(maxHeight, parentMaxH) - paddingTop - paddingBottom).coerceAtLeast(0)
        if (availW == 0 || availH == 0) {
            setMeasuredDimension(0, 0)
            return
        }

        var drawH = availH.toFloat()
        var drawW = drawH * aspect
        if (drawW > availW) {
            drawW = availW.toFloat()
            drawH = drawW / aspect
        }
        val measuredW = (drawW + paddingLeft + paddingRight).roundToInt()
        val measuredH = (drawH + paddingTop + paddingBottom).roundToInt()
        setMeasuredDimension(
            resolveSize(measuredW, widthMeasureSpec),
            resolveSize(measuredH, heightMeasureSpec),
        )
    }

    override fun onDraw(canvas: Canvas) {
        val d = drawable
        val halo = shadowHalo
        if (d != null && halo != null && d.intrinsicWidth > 0 && d.intrinsicHeight > 0) {
            drawableRect.set(0f, 0f, d.intrinsicWidth.toFloat(), d.intrinsicHeight.toFloat())
            imageMatrix.mapRect(mappedRect, drawableRect)
            mappedRect.offset(paddingLeft.toFloat(), paddingTop.toFloat())
            val expandX = mappedRect.width() * halo.padPx / halo.sourceWidth.toFloat()
            val expandY = mappedRect.height() * halo.padPx / halo.sourceHeight.toFloat()
            haloRect.set(
                mappedRect.left - expandX,
                mappedRect.top - expandY,
                mappedRect.right + expandX,
                mappedRect.bottom + expandY,
            )
            canvas.drawBitmap(halo.bitmap, null, haloRect, haloDrawPaint)
        }
        super.onDraw(canvas)
    }

    private fun buildShadowHalo(drawable: Drawable?): HaloBitmap? {
        val source = (drawable as? BitmapDrawable)?.bitmap ?: return null
        if (source.isRecycled || source.width <= 0 || source.height <= 0) return null
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && source.config == Bitmap.Config.HARDWARE) {
            return null
        }

        return runCatching {
                val scale = min(1f, MAX_HALO_SOURCE_PX.toFloat() / max(source.width, source.height))
                val scaledW = max(1, (source.width * scale).roundToInt())
                val scaledH = max(1, (source.height * scale).roundToInt())
                val scaled =
                    if (scaledW == source.width && scaledH == source.height) {
                        source
                    } else {
                        Bitmap.createScaledBitmap(source, scaledW, scaledH, true)
                    }
                val alphaBitmap = scaled.extractAlpha()
                if (scaled !== source) scaled.recycle()

                val blurRadius =
                    TypedValue.applyDimension(
                            TypedValue.COMPLEX_UNIT_DIP,
                            HALO_BLUR_RADIUS_DP,
                            resources.displayMetrics,
                        )
                        .coerceIn(2f, 12f)
                val pad = max(2, (blurRadius * 1.6f).roundToInt())
                val out = Bitmap.createBitmap(scaledW + pad * 2, scaledH + pad * 2, Bitmap.Config.ARGB_8888)
                val haloPaint =
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = HALO_COLOR
                        maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL)
                    }
                Canvas(out).drawBitmap(alphaBitmap, pad.toFloat(), pad.toFloat(), haloPaint)
                alphaBitmap.recycle()
                HaloBitmap(out, scaledW, scaledH, pad)
            }
            .getOrNull()
    }

    private companion object {
        const val MAX_HALO_SOURCE_PX = 256
        const val HALO_BLUR_RADIUS_DP = 3.5f
        val HALO_COLOR = Color.argb(115, 255, 255, 255)
    }
}
