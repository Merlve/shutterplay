package dev.jdtech.jellyfin.film.domain

import dev.jdtech.jellyfin.domain.catalog.model.AudioChannel
import dev.jdtech.jellyfin.domain.catalog.model.AudioCodec
import dev.jdtech.jellyfin.domain.catalog.model.DisplayProfile
import dev.jdtech.jellyfin.domain.catalog.model.ItemSource
import dev.jdtech.jellyfin.domain.catalog.model.MediaStreamType
import dev.jdtech.jellyfin.domain.catalog.model.Resolution
import dev.jdtech.jellyfin.domain.catalog.model.SpatialAudio
import dev.jdtech.jellyfin.domain.catalog.model.VideoCodec
import dev.jdtech.jellyfin.domain.catalog.model.VideoMetadata
import dev.jdtech.jellyfin.domain.catalog.model.VideoRangeType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

object VideoMetadataParser {
    suspend fun parse(source: ItemSource): VideoMetadata {
        val videoTracks = mutableListOf<String>()
        val audioTracks = mutableListOf<String>()
        val subtitleTracks = mutableListOf<String>()
        val resolution = mutableListOf<Resolution>()
        val resolutionLabels = mutableListOf<String>()
        val videoCodecs = mutableListOf<VideoCodec?>()
        val audioChannels = mutableListOf<AudioChannel>()
        val displayProfiles = mutableListOf<DisplayProfile>()
        val audioCodecs = mutableListOf<AudioCodec?>()
        val isAtmosAudio = mutableListOf<Boolean>()
        val spatialAudio = mutableListOf<SpatialAudio>()

        withContext(Dispatchers.Default) {
            source.mediaStreams.forEach { stream ->
                when (stream.type) {
                    MediaStreamType.AUDIO -> {
                        stream.displayTitle?.let { audioTracks.add(it) }

                        /**
                         * Match audio profile from
                         * [dev.jdtech.jellyfin.domain.catalog.model.MediaStream.channelLayout]
                         */
                        audioChannels.add(
                            when (stream.channelLayout) {
                                AudioChannel.CH_2_1.raw -> AudioChannel.CH_2_1
                                AudioChannel.CH_5_1.raw -> AudioChannel.CH_5_1
                                AudioChannel.CH_7_1.raw -> AudioChannel.CH_7_1
                                else -> AudioChannel.CH_2_0
                            },
                        )

                        /**
                         * Match [dev.jdtech.jellyfin.domain.catalog.model.MediaStream.displayTitle]
                         * for Dolby Atmos
                         */
                        stream.displayTitle?.apply { isAtmosAudio.add(contains("ATMOS", true)) }

                        /**
                         * CE: spatial audio from
                         * [dev.jdtech.jellyfin.domain.catalog.model.MediaStream.profile], falling
                         * back to the display title (older offline downloads have no stored
                         * profile)
                         */
                        val profile = stream.profile.orEmpty()
                        val title = stream.displayTitle.orEmpty()
                        when {
                            profile.contains("atmos", true) -> SpatialAudio.ATMOS
                            profile.contains("dts:x", true) || profile.contains("dts-x", true) ->
                                SpatialAudio.DTS_X
                            title.contains("atmos", true) -> SpatialAudio.ATMOS
                            else -> null
                        }?.let { spatialAudio.add(it) }

                        /**
                         * Match audio codec from
                         * [dev.jdtech.jellyfin.domain.catalog.model.MediaStream.codec]
                         */
                        audioCodecs.add(
                            when (stream.codec.lowercase()) {
                                AudioCodec.FLAC.toString() -> AudioCodec.FLAC
                                AudioCodec.MP3.toString() -> AudioCodec.MP3
                                AudioCodec.AAC.toString() -> AudioCodec.AAC
                                AudioCodec.AC3.toString() -> AudioCodec.AC3
                                AudioCodec.EAC3.toString() -> AudioCodec.EAC3
                                AudioCodec.VORBIS.toString() -> AudioCodec.VORBIS
                                AudioCodec.OPUS.toString() -> AudioCodec.OPUS
                                AudioCodec.TRUEHD.toString() -> AudioCodec.TRUEHD
                                AudioCodec.DTS.toString() -> AudioCodec.DTS
                                else -> null
                            },
                        )
                    }

                    MediaStreamType.VIDEO -> {
                        with(stream) {
                            displayTitle?.let { videoTracks.add(it) }

                            /**
                             * Match dynamic range from
                             * [dev.jdtech.jellyfin.domain.catalog.model.MediaStream.videoRangeType]
                             */
                            when (videoRangeType) {
                                VideoRangeType.SDR -> listOf(DisplayProfile.SDR)
                                VideoRangeType.HDR10 -> listOf(DisplayProfile.HDR10)
                                VideoRangeType.HDR10_PLUS -> listOf(DisplayProfile.HDR10_PLUS)
                                VideoRangeType.HLG -> listOf(DisplayProfile.HLG)
                                // CE: these carry an HDR10+ layer next to the Dolby Vision one
                                VideoRangeType.DOVI_WITH_ELHDR10_PLUS,
                                VideoRangeType.DOVI_WITH_HDR10_PLUS ->
                                    listOf(DisplayProfile.DOLBY_VISION, DisplayProfile.HDR10_PLUS)
                                VideoRangeType.DOVI,
                                VideoRangeType.DOVI_WITH_EL,
                                VideoRangeType.DOVI_WITH_HLG,
                                VideoRangeType.DOVI_WITH_SDR,
                                VideoRangeType.DOVI_WITH_HDR10 ->
                                    listOf(DisplayProfile.DOLBY_VISION)
                                else -> emptyList()
                            }.let { displayProfiles.addAll(it) }

                            resolveResolutionLabel(displayTitle, width, height)?.let {
                                resolutionLabels.add(it)
                            }

                            val streamHeight = height
                            val streamWidth = width
                            if (streamHeight != null && streamWidth != null) {
                                resolution.add(
                                    when {
                                        streamHeight <= 576 && streamWidth <= 1024 -> {
                                            Resolution.SD
                                        }

                                        streamHeight <= 1080 && streamWidth <= 1920 -> {
                                            Resolution.HD
                                        }

                                        streamHeight <= 2160 && streamWidth <= 3840 -> {
                                            Resolution.UHD
                                        }

                                        else -> Resolution.UHD
                                    },
                                )
                            }

                            videoCodecs.add(
                                when (stream.codec.lowercase()) {
                                    VideoCodec.H264.toString() -> VideoCodec.H264
                                    VideoCodec.HEVC.toString() -> VideoCodec.HEVC
                                    VideoCodec.VVC.toString() -> VideoCodec.VVC
                                    VideoCodec.AV1.toString() -> VideoCodec.AV1
                                    else -> null
                                },
                            )
                        }
                    }

                    MediaStreamType.SUBTITLE -> {
                        stream.displayTitle?.let { subtitleTracks.add(it) }
                    }

                    else -> {}
                }
            }
        }

        return VideoMetadata(
            size = source.size,
            videoTracks = videoTracks,
            audioTracks = audioTracks,
            subtitleTracks = subtitleTracks,
            resolution = resolution,
            videoCodecs = videoCodecs.toSet().toList(),
            displayProfiles = displayProfiles.toSet().toList(),
            audioChannels = audioChannels.toSet().toList(),
            audioCodecs = audioCodecs.toSet().toList(),
            isAtmos = isAtmosAudio,
            spatialAudio = spatialAudio.toSet().toList(),
            resolutionLabels = resolutionLabels,
        )
    }

    private val displayTitleResolutionRegex =
        Regex(
            """(?<![A-Za-z0-9])((?:[248]K)|(?:\d{3,4}[pi]))(?![A-Za-z0-9])""",
            RegexOption.IGNORE_CASE,
        )

    /**
     * Resolves a resolution badge label from Jellyfin's video stream [displayTitle] first, falling
     * back to [width] and [height] (allowing for cropped video) only when [displayTitle] carries no
     * resolution label. Returns null when neither provides a resolution.
     */
    internal fun resolveResolutionLabel(
        displayTitle: String?,
        width: Int?,
        height: Int?,
    ): String? = resolutionFromDisplayTitle(displayTitle) ?: resolutionFromDimensions(width, height)

    internal fun resolutionFromDisplayTitle(displayTitle: String?): String? {
        if (displayTitle.isNullOrBlank()) return null
        val match = displayTitleResolutionRegex.find(displayTitle)?.groupValues?.get(1) ?: return null
        return if (match.endsWith("k", ignoreCase = true)) {
            match.uppercase()
        } else {
            match.lowercase()
        }
    }

    internal fun resolutionFromDimensions(width: Int?, height: Int?): String? {
        val w = width?.takeIf { it > 0 } ?: 0
        val h = height?.takeIf { it > 0 } ?: 0
        if (w == 0 && h == 0) return null
        return when {
            w >= 7000 || h >= 4000 -> "8K"
            w >= 3200 || h >= 2000 -> "4K"
            w >= 2400 || h >= 1350 -> "1440p"
            w >= 1800 || h >= 1000 -> "1080p"
            w >= 1200 || h >= 680 -> "720p"
            w >= 960 || h >= 540 -> "576p"
            w >= 700 || h >= 440 -> "480p"
            h > 0 -> "${h}p"
            else -> null
        }
    }
}
