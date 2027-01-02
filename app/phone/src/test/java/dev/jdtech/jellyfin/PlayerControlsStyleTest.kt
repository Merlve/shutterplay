package dev.jdtech.jellyfin

import android.app.Application
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageButton
import androidx.appcompat.view.ContextThemeWrapper
import androidx.test.core.app.ApplicationProvider
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.domain.common.model.toItemId
import dev.jdtech.jellyfin.domain.common.model.toMediaSourceId
import dev.jdtech.jellyfin.player.core.domain.models.PlayerItem
import dev.jdtech.jellyfin.utils.PlayerLogoImageView
import dev.jdtech.jellyfin.utils.SegmentTimeBar
import dev.jdtech.jellyfin.utils.computeTimeBarGeometry
import dev.jdtech.jellyfin.utils.resolvePlayerLogoSource
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.robolectric.annotation.Config
import org.robolectric.junit.jupiter.RobolectricExtension

@ExtendWith(RobolectricExtension::class)
@Config(sdk = [34], application = Application::class)
class PlayerControlsStyleTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()

    @Test
    fun `resolvePlayerLogoSource prefers locally saved logo for movies and shows`() {
        val filesDir = File(context.cacheDir, "player-logo-test-${System.nanoTime()}").apply {
            mkdirs()
        }
        try {
            val movieId = "11111111-1111-1111-1111-111111111111".toItemId()
            val showId = "22222222-2222-2222-2222-222222222222".toItemId()
            val episodeId = "33333333-3333-3333-3333-333333333333".toItemId()

            val movieLogoFile = File(filesDir, "images/11111111-1111-1111-1111-111111111111/logo")
            movieLogoFile.parentFile!!.mkdirs()
            movieLogoFile.writeBytes(byteArrayOf(1, 2, 3, 4))

            val showLogoFile = File(filesDir, "images/22222222-2222-2222-2222-222222222222/logo")
            showLogoFile.parentFile!!.mkdirs()
            showLogoFile.writeBytes(byteArrayOf(5, 6, 7, 8))

            val movieItem =
                PlayerItem(
                    name = "Movie",
                    itemId = movieId,
                    mediaSourceId = "src".toMediaSourceId(),
                    playbackPosition = 0L,
                    logoUri = "https://example.test/movie-logo.png",
                )
            assertEquals(movieLogoFile, resolvePlayerLogoSource(filesDir, movieItem))

            val episodeItem =
                PlayerItem(
                    name = "Pilot",
                    itemId = episodeId,
                    mediaSourceId = "src".toMediaSourceId(),
                    playbackPosition = 0L,
                    seriesId = showId,
                    logoUri = "https://example.test/show-logo.png",
                )
            assertEquals(showLogoFile, resolvePlayerLogoSource(filesDir, episodeItem))

            // Falls back to remote URL when no local file exists.
            val onlineOnly =
                PlayerItem(
                    name = "Streamed",
                    itemId = "44444444-4444-4444-4444-444444444444".toItemId(),
                    mediaSourceId = "src".toMediaSourceId(),
                    playbackPosition = 0L,
                    logoUri = "https://example.test/online-logo.png",
                )
            assertEquals(
                "https://example.test/online-logo.png",
                resolvePlayerLogoSource(filesDir, onlineOnly),
            )

            // Missing relative local file returns null so text title fallback shows immediately.
            val missingLocal =
                PlayerItem(
                    name = "Offline",
                    itemId = "55555555-5555-5555-5555-555555555555".toItemId(),
                    mediaSourceId = "src".toMediaSourceId(),
                    playbackPosition = 0L,
                    logoUri = "/images/55555555-5555-5555-5555-555555555555/logo",
                )
            assertNull(resolvePlayerLogoSource(filesDir, missingLocal))
            assertNull(resolvePlayerLogoSource(filesDir, null))
        } finally {
            filesDir.deleteRecursively()
        }
    }

    @Test
    fun `computeTimeBarGeometry leaves gaps around the slim handle and clamps at ends`() {
        val mid =
            computeTimeBarGeometry(
                trackLeft = 10f,
                trackRight = 210f,
                positionMs = 50_000L,
                bufferedMs = 75_000L,
                durationMs = 100_000L,
                handleWidthPx = 4f,
                handleGapPx = 4f,
            )
        assertTrue(mid.hasPlayedBar)
        assertTrue(mid.hasUnplayedBar)
        assertEquals(108f, mid.handleLeft)
        assertEquals(112f, mid.handleRight)
        assertEquals(104f, mid.playedRight)
        assertEquals(116f, mid.unplayedLeft)
        assertEquals(160f, mid.bufferedRight)

        val start =
            computeTimeBarGeometry(
                trackLeft = 10f,
                trackRight = 210f,
                positionMs = 0L,
                bufferedMs = 20_000L,
                durationMs = 100_000L,
                handleWidthPx = 4f,
                handleGapPx = 4f,
            )
        assertFalse(start.hasPlayedBar)
        assertTrue(start.hasUnplayedBar)
        assertEquals(16f, start.unplayedLeft)

        val end =
            computeTimeBarGeometry(
                trackLeft = 10f,
                trackRight = 210f,
                positionMs = 100_000L,
                bufferedMs = 100_000L,
                durationMs = 100_000L,
                handleWidthPx = 4f,
                handleGapPx = 4f,
            )
        assertTrue(end.hasPlayedBar)
        assertFalse(end.hasUnplayedBar)
        assertEquals(204f, end.playedRight)
    }

    @Test
    fun `phone player controls layout preserves all buttons in order with restyled views`() {
        val themedContext = ContextThemeWrapper(context, CoreR.style.Theme_Findroid_Player)
        val root = LayoutInflater.from(themedContext).inflate(R.layout.exo_player_control_view, null)

        assertNotNull(root.findViewById<View>(R.id.player_controls))
        assertIs<PlayerLogoImageView>(root.findViewById(R.id.video_logo))
        assertIs<SegmentTimeBar>(root.findViewById(R.id.exo_progress))
        assertNotNull(root.findViewById<View>(R.id.exo_position))
        assertNotNull(root.findViewById<View>(R.id.exo_duration))

        val extraButtons =
            (root.findViewById<ViewGroup>(R.id.extra_buttons).getChildAt(0) as ViewGroup)
        val topButtonIds =
            (0 until extraButtons.childCount)
                .map { extraButtons.getChildAt(it) }
                .filterIsInstance<ImageButton>()
                .map { it.id }
        assertEquals(
            listOf(
                R.id.btn_lockview,
                R.id.btn_pip,
                R.id.btn_quality,
                R.id.btn_speed,
                R.id.btn_sleep_timer,
                R.id.btn_audio_track,
                R.id.btn_subtitle,
                R.id.btn_chapters,
                R.id.btn_episodes,
            ),
            topButtonIds,
        )

        val transport = root.findViewById<ViewGroup>(R.id.transport_controls)
        val transportIds =
            (0 until transport.childCount)
                .map { transport.getChildAt(it) }
                .filterIsInstance<ImageButton>()
                .map { it.id }
        assertEquals(
            listOf(
                R.id.exo_prev,
                R.id.exo_rew,
                R.id.exo_play_pause,
                R.id.exo_ffwd,
                R.id.exo_next,
            ),
            transportIds,
        )

        val playPause = root.findViewById<ImageButton>(R.id.exo_play_pause)
        val prev = root.findViewById<ImageButton>(R.id.exo_prev)
        assertTrue(playPause.layoutParams.width > prev.layoutParams.width)
        assertNull(playPause.backgroundTintList)
        assertNotNull(root.findViewById<ImageButton>(R.id.btn_unlock))
    }
}
