package dev.jdtech.jellyfin.domain.downloads.rule

import dev.jdtech.jellyfin.domain.catalog.model.MediaStream
import dev.jdtech.jellyfin.domain.downloads.model.DownloadFiles

private val ILLEGAL_FILENAME_CHARS = Regex("""[\u0000-\u001F/\\:*?"<>|]""")
private val URL_SCHEME_PREFIX = Regex("""^[a-zA-Z][a-zA-Z0-9+.-]*://""")

/**
 * Extracts the exact filename and extension from a Jellyfin media source server path (stripping
 * Unix `/` or Windows `\` folder prefixes), without using internal IDs or display titles.
 *
 * Returns null if [serverPath] is null, blank, a URL, a directory path ending in a separator, or
 * has no usable filename component.
 */
fun extractOriginalFilename(serverPath: String?): String? {
    val raw = serverPath?.trim().orEmpty()
    if (raw.isEmpty() || URL_SCHEME_PREFIX.containsMatchIn(raw)) return null
    if (raw.endsWith('/') || raw.endsWith('\\')) return null

    val slashIndex = maxOf(raw.lastIndexOf('/'), raw.lastIndexOf('\\'))
    val basename = if (slashIndex >= 0) raw.substring(slashIndex + 1) else raw
    val sanitized = sanitizeExportFilename(basename)
    if (sanitized.isEmpty() || sanitized == "." || sanitized == "..") return null
    return sanitized
}

/**
 * Builds a fallback export filename when the original Jellyfin filename is unavailable (for
 * example, an older download while offline). Callers must inform the user before using this name.
 */
fun fallbackExportFilename(displayName: String, localFilePath: String): String {
    val cleanLocal = DownloadFiles.finalPath(localFilePath)
    val localName =
        cleanLocal.substringAfterLast('/').substringAfterLast('\\')
    val ext =
        localName.substringAfterLast('.', missingDelimiterValue = "").trim().takeIf {
            it.isNotEmpty() && it.length <= 10 && it.all { c -> c.isLetterOrDigit() }
        }
    val stem =
        sanitizeExportFilename(displayName)
            .trim('.')
            .ifEmpty { "video" }
    return if (ext != null) "$stem.$ext" else stem
}

/**
 * Builds a sidecar subtitle filename matching the exported [videoFilename] stem, language, and
 * subtitle extension, deduplicating against [usedNames] (case-insensitively) so multiple tracks in
 * the same language never overwrite each other.
 */
fun sidecarExportFilename(
    videoFilename: String,
    stream: MediaStream,
    usedNames: Set<String> = emptySet(),
): String {
    val dotIndex = videoFilename.lastIndexOf('.')
    val stem =
        if (dotIndex > 0) videoFilename.substring(0, dotIndex) else videoFilename
    val ext = subtitleExtension(stream)
    val lang =
        stream.language
            .trim()
            .takeIf { it.isNotEmpty() && !it.equals("und", ignoreCase = true) }
            ?.let(::sanitizeExportFilename)
            ?.takeIf { it.isNotEmpty() }

    val base = if (lang != null) "$stem.$lang" else stem
    val lowerUsed = usedNames.mapTo(HashSet()) { it.lowercase() }
    val first = "$base.$ext"
    if (first.lowercase() !in lowerUsed) return first

    var counter = 2
    while (true) {
        val candidate = "$base.$counter.$ext"
        if (candidate.lowercase() !in lowerUsed) return candidate
        counter++
    }
}

private fun subtitleExtension(stream: MediaStream): String {
    val path = stream.path?.let { DownloadFiles.finalPath(it) }.orEmpty()
    val fromPath =
        path.substringAfterLast('/')
            .substringAfterLast('\\')
            .substringBefore('?')
            .substringAfterLast('.', missingDelimiterValue = "")
            .lowercase()
            .takeIf { it.isNotEmpty() && it.length <= 8 && it.all { c -> c.isLetterOrDigit() } }
    if (fromPath != null) return fromPath
    return when (stream.codec.trim().lowercase()) {
        "subrip",
        "srt" -> "srt"
        "ass",
        "ssa" -> "ass"
        "webvtt",
        "vtt" -> "vtt"
        "sub",
        "dvdsub",
        "pgssub" -> "sub"
        else -> "srt"
    }
}

private fun sanitizeExportFilename(name: String): String =
    name.replace(ILLEGAL_FILENAME_CHARS, "_").trim()
