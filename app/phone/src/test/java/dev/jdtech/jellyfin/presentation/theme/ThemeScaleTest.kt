package dev.jdtech.jellyfin.presentation.theme

import android.app.Application
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.v2.runComposeUiTest
import androidx.compose.ui.unit.Density
import androidx.compose.ui.window.Dialog
import dev.jdtech.jellyfin.core.presentation.theme.UI_SCALE
import kotlin.test.assertEquals
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.robolectric.annotation.Config
import org.robolectric.junit.jupiter.RobolectricExtension

@ExtendWith(RobolectricExtension::class)
@Config(sdk = [34], application = Application::class)
class ThemeScaleTest {

    @Test
    fun `FindroidTheme scales density by UI_SCALE, preserves fontScale, and propagates to dialogs`() =
        runComposeUiTest {
            var contentDensity: Density? = null
            var dialogDensity: Density? = null

            setContent {
                CompositionLocalProvider(LocalDensity provides Density(density = 2f, fontScale = 1.5f)) {
                    FindroidTheme {
                        contentDensity = LocalDensity.current
                        Dialog(onDismissRequest = {}) { dialogDensity = LocalDensity.current }
                    }
                }
            }

            waitForIdle()
            assertEquals(2f * UI_SCALE, contentDensity!!.density, 0.0001f)
            assertEquals(1.5f, contentDensity!!.fontScale, 0.0001f)
            assertEquals(2f * UI_SCALE, dialogDensity!!.density, 0.0001f)
            assertEquals(1.5f, dialogDensity!!.fontScale, 0.0001f)
        }
}
