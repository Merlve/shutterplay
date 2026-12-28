package dev.jdtech.jellyfin.presentation.film.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test

class ArtworkPageColorTest {

    private fun contrastRatio(a: Color, b: Color): Double {
        val l1 = max(a.luminance().toDouble(), b.luminance().toDouble())
        val l2 = min(a.luminance().toDouble(), b.luminance().toDouble())
        return (l1 + 0.05) / (l2 + 0.05)
    }

    @Test
    fun `dark theme keeps readable contrast for page text and play button across bright and dark artwork`() {
        val samples =
            listOf(
                0xFFFFFFFF.toInt(),
                0xFF000000.toInt(),
                0xFFFFD166.toInt(),
                0xFF3A86FF.toInt(),
                0xFFEF476F.toInt(),
                0xFF06D6A0.toInt(),
            )
        for (sample in samples) {
            val colors = deriveArtworkColors(sample, darkTheme = true)
            assertTrue(
                contrastRatio(colors.pageColor, Color(0xFFF3F4F8)) >= 7.0,
                "Expected >= 7:1 page text contrast in dark theme for ${sample.toUInt().toString(16)}",
            )
            assertTrue(
                contrastRatio(colors.primary, colors.onPrimary) >= 4.5,
                "Expected >= 4.5:1 play button contrast in dark theme for ${sample.toUInt().toString(16)}",
            )
        }
    }

    @Test
    fun `light theme keeps readable contrast for page text and play button across bright and dark artwork`() {
        val samples =
            listOf(
                0xFFFFFFFF.toInt(),
                0xFF000000.toInt(),
                0xFFFFD166.toInt(),
                0xFF3A86FF.toInt(),
                0xFFEF476F.toInt(),
                0xFF06D6A0.toInt(),
            )
        for (sample in samples) {
            val colors = deriveArtworkColors(sample, darkTheme = false)
            assertTrue(
                contrastRatio(colors.pageColor, Color(0xFF14151A)) >= 7.0,
                "Expected >= 7:1 page text contrast in light theme for ${sample.toUInt().toString(16)}",
            )
            assertTrue(
                contrastRatio(colors.primary, colors.onPrimary) >= 4.5,
                "Expected >= 4.5:1 play button contrast in light theme for ${sample.toUInt().toString(16)}",
            )
        }
    }
}
