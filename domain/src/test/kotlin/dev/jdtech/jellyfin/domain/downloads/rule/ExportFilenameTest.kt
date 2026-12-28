package dev.jdtech.jellyfin.domain.downloads.rule

import dev.jdtech.jellyfin.domain.catalog.model.MediaStream
import dev.jdtech.jellyfin.domain.catalog.model.MediaStreamType
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.jupiter.api.Test

class ExportFilenameTest {
    private fun subtitleStream(
        language: String = "eng",
        codec: String = "subrip",
        path: String? = "/storage/downloads/Movie.src.id.srt",
    ) =
        MediaStream(
            title = "English",
            displayTitle = "English - SRT",
            language = language,
            type = MediaStreamType.SUBTITLE,
            codec = codec,
            profile = null,
            isExternal = true,
            path = path,
            channelLayout = null,
            videoRangeType = null,
            height = null,
            width = null,
            videoDoViTitle = null,
        )

    @Test
    fun `extracts exact filename and extension from unix server path`() {
        assertEquals(
            "Inception (2010) [2160p Remux].mkv",
            extractOriginalFilename("/media/movies/Inception (2010)/Inception (2010) [2160p Remux].mkv"),
        )
    }

    @Test
    fun `extracts exact filename and extension from windows server path`() {
        assertEquals(
            "Breaking.Bad.S01E01.1080p.BluRay.mkv",
            extractOriginalFilename("""D:\TV Shows\Breaking Bad\Season 01\Breaking.Bad.S01E01.1080p.BluRay.mkv"""),
        )
    }

    @Test
    fun `returns bare filename unchanged`() {
        assertEquals("movie.mp4", extractOriginalFilename("movie.mp4"))
    }

    @Test
    fun `returns null for null blank url or directory paths`() {
        assertNull(extractOriginalFilename(null))
        assertNull(extractOriginalFilename(""))
        assertNull(extractOriginalFilename("   "))
        assertNull(extractOriginalFilename("/media/movies/"))
        assertNull(extractOriginalFilename("""C:\Movies\"""))
        assertNull(extractOriginalFilename("https://server.test/Videos/123/stream"))
        assertNull(extractOriginalFilename("/media/."))
        assertNull(extractOriginalFilename("/media/.."))
    }

    @Test
    fun `sanitizes illegal characters in filename while keeping extension`() {
        assertEquals(
            "Movie_ Part 1.mkv",
            extractOriginalFilename("/media/movies/Movie: Part 1.mkv"),
        )
    }

    @Test
    fun `fallback filename uses display name and local file extension`() {
        assertEquals(
            "Inception.mkv",
            fallbackExportFilename("Inception", "/storage/downloads/Inception_abc123.mkv"),
        )
        assertEquals(
            "Episode_ 1.mp4",
            fallbackExportFilename("Episode: 1", "/storage/downloads/ep.mp4.download"),
        )
        assertEquals(
            "video.mkv",
            fallbackExportFilename("   ", "/storage/downloads/item.mkv"),
        )
    }

    @Test
    fun `sidecar export filename matches video stem language and deduplicates`() {
        val en1 = subtitleStream(language = "eng", path = "/downloads/a.srt")
        val en2 = subtitleStream(language = "eng", path = "/downloads/b.ass")
        val en3 = subtitleStream(language = "eng", path = "/downloads/c.srt")
        val und = subtitleStream(language = "und", codec = "webvtt", path = "/downloads/d")

        val used = mutableSetOf<String>()
        val name1 = sidecarExportFilename("Inception (2010).mkv", en1, used).also(used::add)
        val name2 = sidecarExportFilename("Inception (2010).mkv", en2, used).also(used::add)
        val name3 = sidecarExportFilename("Inception (2010).mkv", en3, used).also(used::add)
        val name4 = sidecarExportFilename("Inception (2010).mkv", und, used).also(used::add)

        assertEquals("Inception (2010).eng.srt", name1)
        assertEquals("Inception (2010).eng.ass", name2)
        assertEquals("Inception (2010).eng.2.srt", name3)
        assertEquals("Inception (2010).vtt", name4)
    }
}
