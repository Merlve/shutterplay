package dev.jdtech.jellyfin.presentation.theme

import android.app.Application
import android.content.res.Configuration
import androidx.compose.ui.unit.Density
import dev.jdtech.jellyfin.core.presentation.theme.UI_SCALE
import dev.jdtech.jellyfin.core.presentation.theme.withUiScale
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.junit.jupiter.RobolectricExtension

@ExtendWith(RobolectricExtension::class)
@Config(sdk = [34], application = Application::class)
class ThemeScaleTest {

    @Test
    fun `withUiScale scales densityDpi by UI_SCALE and preserves fontScale`() {
        val baseConfig =
            Configuration(RuntimeEnvironment.getApplication().resources.configuration).apply {
                densityDpi = 320
                fontScale = 1.5f
            }
        val baseContext = RuntimeEnvironment.getApplication().createConfigurationContext(baseConfig)

        val scaledContext = baseContext.withUiScale()
        val scaledDensity = Density(scaledContext)

        assertEquals((320 * UI_SCALE).roundToInt(), scaledContext.resources.configuration.densityDpi)
        assertEquals(1.5f, scaledContext.resources.configuration.fontScale, absoluteTolerance = 0.0001f)
        assertEquals(
            (320 * UI_SCALE).roundToInt() / 160f,
            scaledDensity.density,
            absoluteTolerance = 0.0001f,
        )
        assertEquals(1.5f, scaledDensity.fontScale, absoluteTolerance = 0.0001f)
    }
}
