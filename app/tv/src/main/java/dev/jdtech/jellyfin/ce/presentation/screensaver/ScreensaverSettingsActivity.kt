package dev.jdtech.jellyfin.ce.presentation.screensaver

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import dagger.hilt.android.AndroidEntryPoint
import dev.jdtech.jellyfin.core.presentation.theme.withUiScale
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import dev.jdtech.jellyfin.settings.domain.AppPreferences
import javax.inject.Inject

/** CE (#140): System screensaver settings activity for Ephyra. */
@AndroidEntryPoint
class ScreensaverSettingsActivity : ComponentActivity() {

    @Inject lateinit var appPreferences: AppPreferences

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(newBase.withUiScale())
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            FindroidTheme {
                ScreensaverSettingsScreen(
                    appPreferences = appPreferences,
                    onBack = { finish() },
                )
            }
        }
    }
}
