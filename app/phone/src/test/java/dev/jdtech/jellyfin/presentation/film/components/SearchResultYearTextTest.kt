package dev.jdtech.jellyfin.presentation.film.components

import dev.jdtech.jellyfin.core.presentation.dummy.dummyEpisode
import dev.jdtech.jellyfin.core.presentation.dummy.dummyMovie
import dev.jdtech.jellyfin.core.presentation.dummy.dummyShow
import java.time.LocalDateTime
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.Test

class SearchResultYearTextTest {
    @Test
    fun `movie shows production year`() {
        val movie = dummyMovie.copy(productionYear = 2024, premiereDate = null)
        assertEquals("2024", searchResultYearText(movie))
    }

    @Test
    fun `movie falls back to premiere date year`() {
        val movie =
            dummyMovie.copy(
                productionYear = null,
                premiereDate = LocalDateTime.of(2019, 5, 10, 0, 0),
            )
        assertEquals("2019", searchResultYearText(movie))
    }

    @Test
    fun `movie hides year when unknown`() {
        val movie = dummyMovie.copy(productionYear = null, premiereDate = null)
        assertNull(searchResultYearText(movie))
    }

    @Test
    fun `ended show shows start and end year range`() {
        val show =
            dummyShow.copy(
                status = "Ended",
                productionYear = 1995,
                endDate = LocalDateTime.of(2002, 12, 1, 0, 0),
            )
        assertEquals("1995-2002", searchResultYearText(show))
    }

    @Test
    fun `ended show in same year shows single year`() {
        val show =
            dummyShow.copy(
                status = "Ended",
                productionYear = 2021,
                endDate = LocalDateTime.of(2021, 8, 20, 0, 0),
            )
        assertEquals("2021", searchResultYearText(show))
    }

    @Test
    fun `ended show without end date shows start year`() {
        val show = dummyShow.copy(status = "Ended", productionYear = 2010, endDate = null)
        assertEquals("2010", searchResultYearText(show))
    }

    @Test
    fun `ended show without start year shows end year`() {
        val show =
            dummyShow.copy(
                status = "Ended",
                productionYear = null,
                endDate = LocalDateTime.of(2015, 3, 1, 0, 0),
            )
        assertEquals("2015", searchResultYearText(show))
    }

    @Test
    fun `continuing show shows start year to present`() {
        val show = dummyShow.copy(status = "Continuing", productionYear = 2026, endDate = null)
        assertEquals("2026-Present", searchResultYearText(show))
    }

    @Test
    fun `continuing show without start year hides label`() {
        val show = dummyShow.copy(status = "Continuing", productionYear = null, endDate = null)
        assertNull(searchResultYearText(show))
    }

    @Test
    fun `unknown show status shows start year when known`() {
        val show = dummyShow.copy(status = "", productionYear = 2020, endDate = null)
        assertEquals("2020", searchResultYearText(show))
    }

    @Test
    fun `non movie or show hides year`() {
        assertNull(searchResultYearText(dummyEpisode))
    }
}
