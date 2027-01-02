package dev.jdtech.jellyfin.presentation.film

import android.app.Application
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.AndroidComposeUiTest
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.v2.runAndroidComposeUiTest
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.core.presentation.downloader.DownloaderState
import dev.jdtech.jellyfin.core.presentation.dummy.dummyEpisode
import dev.jdtech.jellyfin.core.presentation.dummy.dummyMovie
import dev.jdtech.jellyfin.core.presentation.dummy.dummySeason
import dev.jdtech.jellyfin.core.presentation.dummy.dummyShow
import dev.jdtech.jellyfin.domain.common.model.toItemId
import dev.jdtech.jellyfin.film.presentation.episode.EpisodeState
import dev.jdtech.jellyfin.film.presentation.movie.MovieState
import dev.jdtech.jellyfin.film.presentation.search.SearchState
import dev.jdtech.jellyfin.film.presentation.season.SeasonState
import dev.jdtech.jellyfin.film.presentation.show.ShowState
import dev.jdtech.jellyfin.presentation.film.components.DetailActionsMaxWidth
import dev.jdtech.jellyfin.presentation.film.components.FilmSearchBar
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import java.util.UUID
import kotlin.math.abs
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.robolectric.annotation.Config
import org.robolectric.junit.jupiter.RobolectricExtension

@ExtendWith(RobolectricExtension::class)
@Config(sdk = [34], application = Application::class)
class WideLayoutDesignTest {
    private val searchMovies =
        List(10) { index ->
            dummyMovie.copy(
                id = UUID.randomUUID().toString().toItemId(),
                name = "Search Movie ${index + 1}",
                productionYear = 2020 + (index % 5),
            )
        }

    private fun AndroidComposeUiTest<ComponentActivity>.string(id: Int) = activity!!.getString(id)

    private fun AndroidComposeUiTest<ComponentActivity>.assertDetailHasNoHomeAndCenteredPlay() {
        onNodeWithContentDescription(string(CoreR.string.navigate_back)).assertIsDisplayed()
        onNodeWithContentDescription(string(CoreR.string.title_home)).assertDoesNotExist()

        val root = onRoot().getUnclippedBoundsInRoot()
        val playButton =
            onNode(hasClickAction() and hasText(string(CoreR.string.play)))
                .getUnclippedBoundsInRoot()
        assertTrue(
            playButton.width <= DetailActionsMaxWidth + 1.dp,
            message = "Play button is ${playButton.width} wide, expected <= $DetailActionsMaxWidth",
        )
        val rootCenterX = (root.left + root.right) / 2f
        val buttonCenterX = (playButton.left + playButton.right) / 2f
        assertTrue(
            abs((rootCenterX - buttonCenterX).value) <= 2f,
            message = "Play button center $buttonCenterX is not centred in window center $rootCenterX",
        )
    }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land")
    fun `movie detail on tablet uses unified layout with no home button and capped play button`() =
        runAndroidComposeUiTest<ComponentActivity> {
            setContent {
                FindroidTheme {
                    MovieScreenLayout(
                        state = MovieState(movie = dummyMovie.copy(playbackPositionTicks = 0L)),
                        downloaderState = { DownloaderState() },
                        onAction = {},
                        onDownloaderAction = {},
                    )
                }
            }
            waitForIdle()
            assertDetailHasNoHomeAndCenteredPlay()
        }

    @Test
    @Config(qualifiers = "w914dp-h411dp-land")
    fun `movie detail in phone landscape caps play button width instead of stretching`() =
        runAndroidComposeUiTest<ComponentActivity> {
            setContent {
                FindroidTheme {
                    MovieScreenLayout(
                        state = MovieState(movie = dummyMovie.copy(playbackPositionTicks = 0L)),
                        downloaderState = { DownloaderState() },
                        onAction = {},
                        onDownloaderAction = {},
                    )
                }
            }
            waitForIdle()
            assertDetailHasNoHomeAndCenteredPlay()
        }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land")
    fun `show detail on tablet uses unified layout with no home button and capped play button`() =
        runAndroidComposeUiTest<ComponentActivity> {
            setContent {
                FindroidTheme {
                    ShowScreenLayout(
                        state =
                            ShowState(
                                show = dummyShow.copy(playbackPositionTicks = 0L),
                                seasons = listOf(dummySeason),
                            ),
                        onAction = {},
                        onDownloadSeasons = {},
                        onDeleteShowDownloads = {},
                    )
                }
            }
            waitForIdle()
            assertDetailHasNoHomeAndCenteredPlay()
        }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land")
    fun `season detail on tablet uses unified layout with no home button and capped play button`() =
        runAndroidComposeUiTest<ComponentActivity> {
            setContent {
                FindroidTheme {
                    SeasonScreenLayout(
                        state =
                            SeasonState(
                                season = dummySeason.copy(playbackPositionTicks = 0L),
                                episodes = listOf(dummyEpisode),
                            ),
                        onAction = {},
                        onDownloadSeason = {},
                        onDeleteSeasonDownloads = {},
                    )
                }
            }
            waitForIdle()
            assertDetailHasNoHomeAndCenteredPlay()
        }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land")
    fun `episode detail on tablet uses unified layout with no home button and capped play button`() =
        runAndroidComposeUiTest<ComponentActivity> {
            setContent {
                FindroidTheme {
                    EpisodeScreenLayout(
                        state = EpisodeState(episode = dummyEpisode.copy(playbackPositionTicks = 0L)),
                        downloaderState = { DownloaderState() },
                        onAction = {},
                        onDownloaderAction = {},
                    )
                }
            }
            waitForIdle()
            assertDetailHasNoHomeAndCenteredPlay()
        }

    @Test
    @Config(qualifiers = "w411dp-h914dp-port")
    fun `search results stay at 3 columns in phone portrait`() =
        runAndroidComposeUiTest<ComponentActivity> {
            val firstRowCount = countFirstRowSearchColumns(docked = false)
            assertEquals(3, firstRowCount)
            onAllNodesWithText("2020")[0].assertIsDisplayed()
        }

    @Test
    @Config(qualifiers = "w914dp-h411dp-land")
    fun `search results add columns in phone landscape while using SearchResultCard`() =
        runAndroidComposeUiTest<ComponentActivity> {
            val firstRowCount = countFirstRowSearchColumns(docked = false)
            assertTrue(firstRowCount >= 4, message = "Expected >= 4 columns, got $firstRowCount")
            onAllNodesWithText("2020")[0].assertIsDisplayed()
        }

    @Test
    @Config(qualifiers = "w1280dp-h800dp-land")
    fun `search results add more columns on tablet while using SearchResultCard`() =
        runAndroidComposeUiTest<ComponentActivity> {
            val firstRowCount = countFirstRowSearchColumns(docked = true)
            assertTrue(firstRowCount >= 6, message = "Expected >= 6 columns, got $firstRowCount")
            onAllNodesWithText("2020")[0].assertIsDisplayed()
        }

    private fun AndroidComposeUiTest<ComponentActivity>.countFirstRowSearchColumns(
        docked: Boolean,
    ): Int {
        setContent {
            FindroidTheme {
                Box(modifier = Modifier.fillMaxSize()) {
                    FilmSearchBar(
                        state = SearchState(items = searchMovies),
                        expanded = true,
                        onExpand = {},
                        query = "movie",
                        onQueryChange = {},
                        onAction = {},
                        paddingStart = 24.dp,
                        paddingEnd = 24.dp,
                        docked = docked,
                    )
                }
            }
        }
        waitForIdle()
        val firstTopPx = onNodeWithText("Search Movie 1").fetchSemanticsNode().boundsInRoot.top
        return (1..searchMovies.size).count { index ->
            val node =
                onAllNodesWithText("Search Movie $index").fetchSemanticsNodes().firstOrNull()
                    ?: return@count false
            abs(node.boundsInRoot.top - firstTopPx) <= 4f
        }
    }
}
