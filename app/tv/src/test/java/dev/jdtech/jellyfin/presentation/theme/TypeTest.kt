package dev.jdtech.jellyfin.presentation.theme

import androidx.compose.ui.text.font.FontFamily
import dev.jdtech.jellyfin.core.presentation.theme.OutfitFamily
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class TypeTest {
    @Test
    fun `default TV typography uses OutfitFamily for display, headline, and title roles`() {
        val typography = appTypography(useSystemFont = false)
        val tvTypography = appTypographyTv(typography)
        assertEquals(OutfitFamily, tvTypography.displayLarge.fontFamily)
        assertEquals(OutfitFamily, tvTypography.displaySmall.fontFamily)
        assertEquals(OutfitFamily, tvTypography.headlineMedium.fontFamily)
        assertEquals(OutfitFamily, tvTypography.titleSmall.fontFamily)
    }

    @Test
    fun `system font TV typography uses FontFamily Default for display, headline, and title roles`() {
        val typography = appTypography(useSystemFont = true)
        val tvTypography = appTypographyTv(typography)
        assertEquals(FontFamily.Default, tvTypography.displayLarge.fontFamily)
        assertEquals(FontFamily.Default, tvTypography.displayMedium.fontFamily)
        assertEquals(FontFamily.Default, tvTypography.displaySmall.fontFamily)
        assertEquals(FontFamily.Default, tvTypography.headlineLarge.fontFamily)
        assertEquals(FontFamily.Default, tvTypography.headlineMedium.fontFamily)
        assertEquals(FontFamily.Default, tvTypography.headlineSmall.fontFamily)
        assertEquals(FontFamily.Default, tvTypography.titleLarge.fontFamily)
        assertEquals(FontFamily.Default, tvTypography.titleMedium.fontFamily)
        assertEquals(FontFamily.Default, tvTypography.titleSmall.fontFamily)
    }
}
