package dev.jdtech.jellyfin.presentation.theme

import androidx.compose.ui.text.font.FontFamily
import dev.jdtech.jellyfin.core.presentation.theme.OutfitFamily
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test

class TypeTest {
    @Test
    fun `default typography uses OutfitFamily for display, headline, and title roles`() {
        val typography = appTypography(useSystemFont = false)
        assertEquals(OutfitFamily, typography.displayLarge.fontFamily)
        assertEquals(OutfitFamily, typography.headlineMedium.fontFamily)
        assertEquals(OutfitFamily, typography.titleSmall.fontFamily)
    }

    @Test
    fun `system font typography uses FontFamily Default for display, headline, and title roles`() {
        val typography = appTypography(useSystemFont = true)
        assertEquals(FontFamily.Default, typography.displayLarge.fontFamily)
        assertEquals(FontFamily.Default, typography.displayMedium.fontFamily)
        assertEquals(FontFamily.Default, typography.headlineLarge.fontFamily)
        assertEquals(FontFamily.Default, typography.headlineMedium.fontFamily)
        assertEquals(FontFamily.Default, typography.headlineSmall.fontFamily)
        assertEquals(FontFamily.Default, typography.titleLarge.fontFamily)
        assertEquals(FontFamily.Default, typography.titleMedium.fontFamily)
        assertEquals(FontFamily.Default, typography.titleSmall.fontFamily)
    }
}
