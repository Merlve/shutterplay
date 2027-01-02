package dev.jdtech.jellyfin.presentation.film.components

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.v2.runAndroidComposeUiTest
import androidx.compose.ui.unit.dp
import dev.jdtech.jellyfin.core.presentation.dummy.dummyEpisode
import dev.jdtech.jellyfin.core.presentation.dummy.dummyMovie
import dev.jdtech.jellyfin.core.presentation.dummy.dummyShow
import dev.jdtech.jellyfin.domain.catalog.model.ItemImages
import dev.jdtech.jellyfin.domain.common.model.toItemId
import dev.jdtech.jellyfin.domain.common.rule.Ticks
import dev.jdtech.jellyfin.film.presentation.home.HomeAction
import dev.jdtech.jellyfin.presentation.theme.FindroidTheme
import java.io.File
import java.time.LocalDateTime
import java.util.UUID
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.Test
import org.junit.jupiter.api.extension.ExtendWith
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.junit.jupiter.RobolectricExtension

@ExtendWith(RobolectricExtension::class)
@Config(sdk = [34], application = Application::class, qualifiers = "en-rUS-w411dp-h914dp-port")
class HomeHeroSliderTest {
    private val firstItem =
        dummyShow.copy(
            id = UUID.randomUUID().toString().toItemId(),
            name = "You're Nothing Special",
            overview = "Amaia's life, according to her, just sucks.",
            communityRating = 5.6f,
            productionYear = 2022,
            runtimeTicks = Ticks.fromMilliseconds(33L * 60_000L),
            officialRating = "TV-MA",
        )

    private val secondItem =
        dummyMovie.copy(
            id = UUID.randomUUID().toString().toItemId(),
            name = "Big Buck Bunny",
            overview = "A large and lovable rabbit deals with three tiny bullies.",
            communityRating = 7.4f,
            productionYear = 2008,
            runtimeTicks = Ticks.fromMilliseconds(105L * 60_000L),
            officialRating = "PG",
        )

    private val thirdItem =
        dummyMovie.copy(
            id = UUID.randomUUID().toString().toItemId(),
            name = "Sintel",
            overview = "A lonely young woman searches for a dragon she calls Scales.",
            communityRating = 8.1f,
            productionYear = 2010,
            runtimeTicks = Ticks.fromMilliseconds(15L * 60_000L),
            officialRating = "PG-13",
        )

    @Test
    fun `virtual paging helpers wrap cleanly at both ends`() {
        assertEquals(0, heroVirtualPageCount(0))
        assertEquals(1, heroVirtualPageCount(1))
        assertEquals(Int.MAX_VALUE, heroVirtualPageCount(4))

        val start = heroInitialPage(4)
        assertEquals(0, heroLogicalIndex(start, 4))
        assertEquals(3, heroLogicalIndex(start - 1, 4))
        assertEquals(1, heroLogicalIndex(start + 1, 4))
        assertEquals(0, heroLogicalIndex(start + 4, 4))

        assertEquals(1, heroNextLogicalIndex(0, 4))
        assertEquals(0, heroNextLogicalIndex(3, 4))
        assertEquals(0, heroNextLogicalIndex(0, 1))
    }

    @Test
    fun `runtime formatter formats minutes and hours compactly`() {
        assertNull(formatHeroRuntime(0L))
        assertEquals("33m", formatHeroRuntime(Ticks.fromMilliseconds(33L * 60_000L)))
        assertEquals("1h", formatHeroRuntime(Ticks.fromMilliseconds(60L * 60_000L)))
        assertEquals("1h 45m", formatHeroRuntime(Ticks.fromMilliseconds(105L * 60_000L)))
    }

    @Test
    fun `metadata extraction omits missing fields cleanly`() {
        val sparseMovie =
            dummyMovie.copy(
                communityRating = null,
                productionYear = null,
                premiereDate = LocalDateTime.of(2024, 5, 1, 0, 0),
                runtimeTicks = 0L,
                officialRating = "  ",
            )
        val metadata = extractHeroMetadata(sparseMovie)
        assertNull(metadata.rating)
        assertEquals("2024", metadata.year)
        assertNull(metadata.runtime)
        assertNull(metadata.ageRating)
        assertEquals(listOf("2024"), metadata.detailParts)
    }

    @Test
    fun `renders title, metadata, overview and indicators, and opens item on click`() =
        runAndroidComposeUiTest<ComponentActivity> {
            mainClock.autoAdvance = false
            val clicked = mutableListOf<HomeAction>()
            setContent {
                FindroidTheme {
                    HomeHeroSlider(
                        items = listOf(firstItem, secondItem, thirdItem),
                        itemsPadding = PaddingValues(horizontal = 24.dp),
                        onAction = { clicked += it },
                        isAtTop = true,
                    )
                }
            }
            mainClock.advanceTimeByFrame()

            onNodeWithText("You're Nothing Special").assertIsDisplayed()
            onNodeWithText("5.6").assertIsDisplayed()
            onNodeWithText("2022 • 33m • TV-MA").assertIsDisplayed()
            onNodeWithText("Amaia's life, according to her, just sucks.").assertIsDisplayed()
            onNodeWithTag(HERO_INDICATORS_TAG).assertIsDisplayed()

            onNodeWithText("You're Nothing Special").performClick()
            mainClock.advanceTimeByFrame()
            assertEquals(listOf<HomeAction>(HomeAction.OnItemClick(firstItem)), clicked)
        }

    @Test
    fun `hides indicators when there is only one item`() =
        runAndroidComposeUiTest<ComponentActivity> {
            setContent {
                FindroidTheme {
                    HomeHeroSlider(
                        items = listOf(firstItem),
                        itemsPadding = PaddingValues(horizontal = 24.dp),
                        onAction = {},
                    )
                }
            }

            onNodeWithText("You're Nothing Special").assertIsDisplayed()
            onNodeWithTag(HERO_INDICATORS_TAG).assertDoesNotExist()
        }

    @Test
    fun `auto advances after five seconds and loops back to first item`() =
        runAndroidComposeUiTest<ComponentActivity> {
            mainClock.autoAdvance = false
            setContent {
                FindroidTheme {
                    HomeHeroSlider(
                        items = listOf(firstItem, secondItem, thirdItem),
                        itemsPadding = PaddingValues(horizontal = 24.dp),
                        onAction = {},
                    )
                }
            }
            mainClock.advanceTimeByFrame()
            onNodeWithText("You're Nothing Special").assertIsDisplayed()

            val stepMs = HERO_AUTO_ADVANCE_MS + HERO_SLIDE_TRANSITION_MS + 300L
            mainClock.advanceTimeBy(stepMs)
            mainClock.advanceTimeByFrame()
            onNodeWithText("Big Buck Bunny").assertIsDisplayed()

            mainClock.advanceTimeBy(stepMs)
            mainClock.advanceTimeByFrame()
            onNodeWithText("Sintel").assertIsDisplayed()

            mainClock.advanceTimeBy(stepMs)
            mainClock.advanceTimeByFrame()
            onNodeWithText("You're Nothing Special").assertIsDisplayed()
        }

    @Test
    fun `pauses while scrolled off screen and does not recompose parent during progress animation`() =
        runAndroidComposeUiTest<ComponentActivity> {
            mainClock.autoAdvance = false
            var visible by mutableStateOf(false)
            var parentRecompositions = 0

            setContent {
                parentRecompositions++
                FindroidTheme {
                    HomeHeroSlider(
                        items = listOf(firstItem, secondItem, thirdItem),
                        itemsPadding = PaddingValues(horizontal = 24.dp),
                        onAction = {},
                        isVisible = { visible },
                    )
                }
            }
            mainClock.advanceTimeByFrame()

            val baselineRecompositions = parentRecompositions
            // Off-screen: must not advance even after 7 seconds.
            mainClock.advanceTimeBy(7_000L)
            mainClock.advanceTimeByFrame()
            onNodeWithText("You're Nothing Special").assertIsDisplayed()

            // Back on screen: progress runs for 3 seconds without recomposing the parent.
            visible = true
            mainClock.advanceTimeBy(3_000L)
            mainClock.advanceTimeByFrame()
            assertEquals(baselineRecompositions, parentRecompositions)
        }

    @Test
    fun `heroLogoUri selects item logo or showLogo and ignores blank values`() {
        assertNull(heroLogoUri(firstItem))
        assertNull(heroLogoUri(firstItem.copy(images = ItemImages(logo = "   "))))
        assertEquals(
            "https://example.test/logo.png",
            heroLogoUri(firstItem.copy(images = ItemImages(logo = "https://example.test/logo.png"))),
        )
        assertEquals(
            "https://example.test/show-logo.png",
            heroLogoUri(
                dummyEpisode.copy(images = ItemImages(showLogo = "https://example.test/show-logo.png")),
            ),
        )
    }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `displays logo image instead of title text when item has a logo`() =
        runAndroidComposeUiTest<ComponentActivity> {
            val logoFile = File(RuntimeEnvironment.getApplication().cacheDir, "hero-test-logo.png")
            val bitmap = Bitmap.createBitmap(80, 24, Bitmap.Config.ARGB_8888)
            logoFile.outputStream().use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
            }
            bitmap.recycle()

            val itemWithLogo =
                firstItem.copy(images = ItemImages(logo = "file://${logoFile.absolutePath}"))

            mainClock.autoAdvance = false
            setContent {
                FindroidTheme {
                    HomeHeroSlider(
                        items = listOf(itemWithLogo),
                        itemsPadding = PaddingValues(horizontal = 24.dp),
                        onAction = {},
                    )
                }
            }
            mainClock.advanceTimeByFrame()

            onNodeWithTag(HERO_LOGO_TAG, useUnmergedTree = true).assertIsDisplayed()
            onNodeWithContentDescription("You're Nothing Special", useUnmergedTree = true)
                .assertIsDisplayed()
            onNodeWithText("You're Nothing Special", useUnmergedTree = true).assertDoesNotExist()
            onNodeWithText("5.6").assertIsDisplayed()
        }

    @Test
    @GraphicsMode(GraphicsMode.Mode.NATIVE)
    fun `logo contrast treatment adapts white, bright colorful, dark and transparent logos`() {
        fun solidBitmap(color: Int): Bitmap =
            Bitmap.createBitmap(32, 16, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

        val whiteMetrics = measureHeroLogoMetrics(solidBitmap(AndroidColor.WHITE))
        assertEquals(
            HeroLogoTreatment.TINT_ON_BACKGROUND,
            chooseHeroLogoTreatment(whiteMetrics, darkTheme = false),
        )
        assertEquals(
            HeroLogoTreatment.NONE,
            chooseHeroLogoTreatment(whiteMetrics, darkTheme = true),
        )

        val brightYellowMetrics =
            measureHeroLogoMetrics(solidBitmap(AndroidColor.rgb(255, 244, 128)))
        assertEquals(
            HeroLogoTreatment.DROP_SHADOW,
            chooseHeroLogoTreatment(brightYellowMetrics, darkTheme = false),
        )
        assertEquals(
            HeroLogoTreatment.NONE,
            chooseHeroLogoTreatment(brightYellowMetrics, darkTheme = true),
        )

        val redMetrics = measureHeroLogoMetrics(solidBitmap(AndroidColor.rgb(200, 30, 30)))
        assertEquals(
            HeroLogoTreatment.NONE,
            chooseHeroLogoTreatment(redMetrics, darkTheme = false),
        )
        assertEquals(
            HeroLogoTreatment.NONE,
            chooseHeroLogoTreatment(redMetrics, darkTheme = true),
        )

        val blackMetrics = measureHeroLogoMetrics(solidBitmap(AndroidColor.BLACK))
        assertEquals(
            HeroLogoTreatment.NONE,
            chooseHeroLogoTreatment(blackMetrics, darkTheme = false),
        )
        assertEquals(
            HeroLogoTreatment.TINT_ON_BACKGROUND,
            chooseHeroLogoTreatment(blackMetrics, darkTheme = true),
        )

        val transparentMetrics = measureHeroLogoMetrics(solidBitmap(AndroidColor.TRANSPARENT))
        assertNull(transparentMetrics)
        assertEquals(
            HeroLogoTreatment.NONE,
            chooseHeroLogoTreatment(transparentMetrics, darkTheme = false),
        )
    }
}
