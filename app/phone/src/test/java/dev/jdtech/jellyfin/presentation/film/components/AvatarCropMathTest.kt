package dev.jdtech.jellyfin.presentation.film.components

import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class AvatarCropMathTest {
    @Test
    fun `square image at default zoom crops full image`() {
        val rect =
            computeSquareCropRect(
                srcWidth = 800,
                srcHeight = 800,
                viewportSize = 400f,
                zoom = 1f,
                offsetX = 0f,
                offsetY = 0f,
            )
        assertEquals(AvatarCropRect(left = 0, top = 0, size = 800), rect)
    }

    @Test
    fun `landscape image at default zoom crops centered square`() {
        val rect =
            computeSquareCropRect(
                srcWidth = 1000,
                srcHeight = 500,
                viewportSize = 250f,
                zoom = 1f,
                offsetX = 0f,
                offsetY = 0f,
            )
        assertEquals(AvatarCropRect(left = 250, top = 0, size = 500), rect)
    }

    @Test
    fun `portrait image at default zoom crops centered square`() {
        val rect =
            computeSquareCropRect(
                srcWidth = 600,
                srcHeight = 1200,
                viewportSize = 300f,
                zoom = 1f,
                offsetX = 0f,
                offsetY = 0f,
            )
        assertEquals(AvatarCropRect(left = 0, top = 300, size = 600), rect)
    }

    @Test
    fun `panning is clamped to image bounds`() {
        val leftEdge =
            computeSquareCropRect(
                srcWidth = 1000,
                srcHeight = 500,
                viewportSize = 250f,
                zoom = 1f,
                offsetX = 9999f,
                offsetY = 0f,
            )
        assertEquals(AvatarCropRect(left = 0, top = 0, size = 500), leftEdge)

        val rightEdge =
            computeSquareCropRect(
                srcWidth = 1000,
                srcHeight = 500,
                viewportSize = 250f,
                zoom = 1f,
                offsetX = -9999f,
                offsetY = 0f,
            )
        assertEquals(AvatarCropRect(left = 500, top = 0, size = 500), rightEdge)
    }

    @Test
    fun `zoom halves cropped side length`() {
        val rect =
            computeSquareCropRect(
                srcWidth = 1000,
                srcHeight = 500,
                viewportSize = 250f,
                zoom = 2f,
                offsetX = 0f,
                offsetY = 0f,
            )
        assertEquals(AvatarCropRect(left = 375, top = 125, size = 250), rect)
    }
}
