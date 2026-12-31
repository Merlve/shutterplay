package dev.jdtech.jellyfin.presentation.film.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.presentation.theme.spacings
import dev.jdtech.jellyfin.settings.R as SettingsR
import java.io.ByteArrayOutputStream
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private const val MAX_DECODE_DIMENSION = 1600
private const val AVATAR_OUTPUT_SIZE = 512
private const val AVATAR_JPEG_QUALITY = 90
private const val MAX_CROP_ZOOM = 5f

internal data class AvatarCropRect(val left: Int, val top: Int, val size: Int)

internal fun clampCropOffset(
    srcWidth: Int,
    srcHeight: Int,
    viewportSize: Float,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
): Pair<Float, Float> {
    if (srcWidth <= 0 || srcHeight <= 0 || viewportSize <= 0f) return 0f to 0f
    val clampedZoom = zoom.coerceIn(1f, MAX_CROP_ZOOM)
    val baseScale = viewportSize / min(srcWidth, srcHeight).toFloat()
    val scale = baseScale * clampedZoom
    val maxX = ((srcWidth * scale - viewportSize) / 2f).coerceAtLeast(0f)
    val maxY = ((srcHeight * scale - viewportSize) / 2f).coerceAtLeast(0f)
    return offsetX.coerceIn(-maxX, maxX) to offsetY.coerceIn(-maxY, maxY)
}

internal fun computeSquareCropRect(
    srcWidth: Int,
    srcHeight: Int,
    viewportSize: Float,
    zoom: Float,
    offsetX: Float,
    offsetY: Float,
): AvatarCropRect {
    require(srcWidth > 0 && srcHeight > 0) { "Source dimensions must be positive" }
    val minDim = min(srcWidth, srcHeight)
    if (viewportSize <= 0f) {
        return AvatarCropRect(
            left = (srcWidth - minDim) / 2,
            top = (srcHeight - minDim) / 2,
            size = minDim,
        )
    }
    val clampedZoom = zoom.coerceIn(1f, MAX_CROP_ZOOM)
    val baseScale = viewportSize / minDim.toFloat()
    val scale = baseScale * clampedZoom
    val dispW = srcWidth * scale
    val dispH = srcHeight * scale
    val (cx, cy) = clampCropOffset(srcWidth, srcHeight, viewportSize, clampedZoom, offsetX, offsetY)

    val side = (viewportSize / scale).roundToInt().coerceIn(1, minDim)
    val left = (((dispW - viewportSize) / 2f - cx) / scale).roundToInt().coerceIn(0, srcWidth - side)
    val top = (((dispH - viewportSize) / 2f - cy) / scale).roundToInt().coerceIn(0, srcHeight - side)
    return AvatarCropRect(left = left, top = top, size = side)
}

internal suspend fun decodeBitmapForCrop(context: Context, uri: Uri): Bitmap? =
    withContext(Dispatchers.IO) {
        runCatching {
                val source = ImageDecoder.createSource(context.contentResolver, uri)
                ImageDecoder.decodeBitmap(source) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val width = info.size.width
                    val height = info.size.height
                    val longest = maxOf(width, height)
                    if (longest > MAX_DECODE_DIMENSION) {
                        val ratio = MAX_DECODE_DIMENSION.toFloat() / longest.toFloat()
                        decoder.setTargetSize(
                            (width * ratio).roundToInt().coerceAtLeast(1),
                            (height * ratio).roundToInt().coerceAtLeast(1),
                        )
                    }
                }
            }
            .getOrNull()
    }

internal suspend fun cropAndEncodeAvatar(
    source: Bitmap,
    cropRect: AvatarCropRect,
    outputSize: Int = AVATAR_OUTPUT_SIZE,
): ByteArray =
    withContext(Dispatchers.Default) {
        val cropped =
            Bitmap.createBitmap(
                source,
                cropRect.left,
                cropRect.top,
                cropRect.size,
                cropRect.size,
            )
        val scaled =
            if (cropped.width != outputSize || cropped.height != outputSize) {
                Bitmap.createScaledBitmap(cropped, outputSize, outputSize, true)
            } else {
                cropped
            }
        try {
            ByteArrayOutputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.JPEG, AVATAR_JPEG_QUALITY, out)
                out.toByteArray()
            }
        } finally {
            if (scaled !== cropped) scaled.recycle()
            if (cropped !== source) cropped.recycle()
        }
    }

@Composable
internal fun AvatarCropDialog(
    bitmap: Bitmap,
    onConfirm: (AvatarCropRect) -> Unit,
    onDismiss: () -> Unit,
) {
    val imageBitmap = remember(bitmap) { bitmap.asImageBitmap() }
    var viewportPx by remember { mutableFloatStateOf(0f) }
    var zoom by remember(bitmap) { mutableFloatStateOf(1f) }
    var offsetX by remember(bitmap) { mutableFloatStateOf(0f) }
    var offsetY by remember(bitmap) { mutableFloatStateOf(0f) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surfaceContainerHigh,
        ) {
            Column(modifier = Modifier.padding(MaterialTheme.spacings.medium)) {
                Text(
                    text = "Crop profile photo",
                    style = MaterialTheme.typography.titleMedium,
                )
                Spacer(modifier = Modifier.height(MaterialTheme.spacings.small))
                Box(
                    modifier =
                        Modifier.fillMaxWidth()
                            .aspectRatio(1f)
                            .clip(MaterialTheme.shapes.medium)
                            .clipToBounds()
                            .background(Color.Black)
                            .onSizeChanged { viewportPx = it.width.toFloat() }
                            .pointerInput(bitmap) {
                                detectTransformGestures { _, pan, gestureZoom, _ ->
                                    val nextZoom = (zoom * gestureZoom).coerceIn(1f, MAX_CROP_ZOOM)
                                    val (nx, ny) =
                                        clampCropOffset(
                                            srcWidth = bitmap.width,
                                            srcHeight = bitmap.height,
                                            viewportSize = viewportPx,
                                            zoom = nextZoom,
                                            offsetX = offsetX + pan.x,
                                            offsetY = offsetY + pan.y,
                                        )
                                    zoom = nextZoom
                                    offsetX = nx
                                    offsetY = ny
                                }
                            },
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val side = size.minDimension
                        if (side <= 0f || bitmap.width <= 0 || bitmap.height <= 0) return@Canvas
                        val baseScale = side / min(bitmap.width, bitmap.height).toFloat()
                        val scale = baseScale * zoom
                        val drawW = (bitmap.width * scale).roundToInt()
                        val drawH = (bitmap.height * scale).roundToInt()
                        val (cx, cy) =
                            clampCropOffset(
                                srcWidth = bitmap.width,
                                srcHeight = bitmap.height,
                                viewportSize = side,
                                zoom = zoom,
                                offsetX = offsetX,
                                offsetY = offsetY,
                            )
                        val drawLeft = ((size.width - drawW) / 2f + cx).roundToInt()
                        val drawTop = ((size.height - drawH) / 2f + cy).roundToInt()

                        drawImage(
                            image = imageBitmap,
                            dstOffset = IntOffset(drawLeft, drawTop),
                            dstSize = IntSize(drawW, drawH),
                        )

                        val scrimPath =
                            Path().apply {
                                fillType = PathFillType.EvenOdd
                                addRect(Rect(Offset.Zero, size))
                                addOval(Rect(Offset.Zero, size))
                            }
                        drawPath(scrimPath, color = Color.Black.copy(alpha = 0.55f))
                        drawCircle(
                            color = Color.White.copy(alpha = 0.85f),
                            radius = side / 2f - 1.dp.toPx(),
                            center = Offset(size.width / 2f, size.height / 2f),
                            style = Stroke(width = 2.dp.toPx()),
                        )
                    }
                }
                Spacer(modifier = Modifier.height(MaterialTheme.spacings.medium))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(MaterialTheme.spacings.small),
                ) {
                    TextButton(onClick = onDismiss, modifier = Modifier.weight(1f)) {
                        Text(text = stringResource(CoreR.string.cancel))
                    }
                    Button(
                        onClick = {
                            onConfirm(
                                computeSquareCropRect(
                                    srcWidth = bitmap.width,
                                    srcHeight = bitmap.height,
                                    viewportSize = viewportPx,
                                    zoom = zoom,
                                    offsetX = offsetX,
                                    offsetY = offsetY,
                                ),
                            )
                        },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text(text = stringResource(SettingsR.string.save))
                    }
                }
            }
        }
    }
}
