package dev.jdtech.jellyfin.film.presentation.downloads

import androidx.lifecycle.ViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import dev.jdtech.jellyfin.application.catalog.port.ItemCatalog
import dev.jdtech.jellyfin.application.downloads.port.DownloadSettings
import dev.jdtech.jellyfin.application.downloads.port.DownloadSources
import dev.jdtech.jellyfin.domain.catalog.model.Episode
import dev.jdtech.jellyfin.domain.catalog.model.Item
import dev.jdtech.jellyfin.domain.catalog.model.ItemSource
import dev.jdtech.jellyfin.domain.catalog.model.Movie
import dev.jdtech.jellyfin.domain.downloads.rule.fallbackExportFilename
import javax.inject.Inject
import kotlinx.coroutines.CancellationException

sealed interface ExportFilenameResolution {
    data class Original(val filename: String) : ExportFilenameResolution

    data class Fallback(val filename: String) : ExportFilenameResolution
}

@HiltViewModel
class DownloadExportViewModel
@Inject
constructor(
    private val catalog: ItemCatalog,
    private val downloadSources: DownloadSources,
    private val downloadSettings: DownloadSettings,
) : ViewModel() {

    val defaultExportUri: String?
        get() = downloadSettings.downloadExportUri

    fun setDefaultExportUri(uri: String?) {
        downloadSettings.downloadExportUri = uri
    }

    fun clearDefaultExportUri() {
        downloadSettings.downloadExportUri = null
    }

    /**
     * Resolves the original Jellyfin filename for a completed local download:
     * 1. Uses the stored [ItemSource.originalFilename] if present (works offline).
     * 2. Otherwise fetches the item from the server when online, backfills Room, and uses it.
     * 3. If still unavailable, returns [ExportFilenameResolution.Fallback] so the UI can warn the
     *    user before using a fallback name.
     */
    suspend fun resolveExportFilename(
        item: Item,
        localSource: ItemSource,
    ): ExportFilenameResolution {
        localSource.originalFilename?.takeIf { it.isNotBlank() }?.let {
            return ExportFilenameResolution.Original(it)
        }

        val fetchedName =
            try {
                val remoteSources =
                    when (item) {
                        is Movie -> catalog.getMovie(item.id).sources
                        is Episode -> catalog.getEpisode(item.id).sources
                        else -> emptyList()
                    }
                remoteSources
                    .firstOrNull { it.id == localSource.id }
                    ?.originalFilename
                    ?: remoteSources.firstNotNullOfOrNull { it.originalFilename }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                null
            }

        if (!fetchedName.isNullOrBlank()) {
            try {
                downloadSources.setOriginalFilename(localSource.id, fetchedName)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Throwable) {
                // Best-effort backfill; still export with the fetched original filename.
            }
            return ExportFilenameResolution.Original(fetchedName)
        }

        return ExportFilenameResolution.Fallback(
            fallbackExportFilename(item.name, localSource.path),
        )
    }
}
