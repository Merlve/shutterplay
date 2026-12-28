package dev.jdtech.jellyfin.presentation.export

import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import dev.jdtech.jellyfin.core.R as CoreR
import dev.jdtech.jellyfin.domain.catalog.model.Item
import dev.jdtech.jellyfin.domain.catalog.model.ItemSource
import dev.jdtech.jellyfin.domain.catalog.model.MediaStreamType
import dev.jdtech.jellyfin.domain.downloads.model.DownloadFiles
import dev.jdtech.jellyfin.domain.downloads.model.DownloadState
import dev.jdtech.jellyfin.domain.downloads.model.downloadState
import dev.jdtech.jellyfin.domain.downloads.rule.sidecarExportFilename
import dev.jdtech.jellyfin.film.presentation.downloads.DownloadExportViewModel
import dev.jdtech.jellyfin.film.presentation.downloads.ExportFilenameResolution
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Stable
class DownloadExportController internal constructor(
    private val onExportRequest: (Item) -> Unit,
) {
    fun export(item: Item) = onExportRequest(item)
}

private data class PreparedExport(
    val videoPath: String,
    val videoFilename: String,
    val subtitlePaths: List<String>,
    val subtitleFilenames: List<String>,
)

private data class PendingOverwrite(
    val export: PreparedExport,
    val treeUri: Uri,
    val conflictingNames: List<String>,
)

/**
 * Coordinates exporting a completed movie or episode download (plus any completed external subtitle
 * sidecars) via Storage Access Framework:
 * 1. Resolves the original Jellyfin filename (offline if stored, online backfill otherwise, or
 *    prompts the user before using a fallback name).
 * 2. Opens Android's folder picker (`OpenDocumentTree`).
 * 3. Checks for filename collisions and asks before overwriting.
 * 4. Launches [ExportDownloadService] to copy in the background with a progress notification.
 */
@Composable
fun rememberDownloadExportController(
    viewModel: DownloadExportViewModel = hiltViewModel(),
): DownloadExportController {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var pendingFallbackConfirm by remember { mutableStateOf<PreparedExport?>(null) }
    var pendingPickerExport by remember { mutableStateOf<PreparedExport?>(null) }
    var pendingOverwrite by remember { mutableStateOf<PendingOverwrite?>(null) }

    fun launchService(export: PreparedExport, treeUri: Uri, overwrite: Boolean) {
        ExportDownloadService.start(
            context = context,
            videoPath = export.videoPath,
            videoFilename = export.videoFilename,
            subtitlePaths = export.subtitlePaths,
            subtitleFilenames = export.subtitleFilenames,
            treeUri = treeUri,
            overwriteExisting = overwrite,
        )
        Toast.makeText(context, "Exporting ${export.videoFilename}…", Toast.LENGTH_SHORT).show()
    }

    fun resolveSavedExportTreeUri(): Uri? {
        val raw = viewModel.defaultExportUri ?: return null
        val uri = runCatching { Uri.parse(raw) }.getOrNull() ?: return null
        val hasPermission =
            context.contentResolver.persistedUriPermissions.any {
                it.uri == uri && it.isReadPermission && it.isWritePermission
            }
        if (!hasPermission) {
            viewModel.clearDefaultExportUri()
            return null
        }
        return uri
    }

    suspend fun handleDestinationSelected(export: PreparedExport, treeUri: Uri) {
        val existingNames =
            withContext(Dispatchers.IO) {
                ExportDownloadService.queryExistingChildDocuments(context, treeUri)
            }
        val targetNames = listOf(export.videoFilename) + export.subtitleFilenames
        val conflicts = targetNames.filter { it.lowercase() in existingNames }
        if (conflicts.isNotEmpty()) {
            pendingOverwrite =
                PendingOverwrite(
                    export = export,
                    treeUri = treeUri,
                    conflictingNames = conflicts,
                )
        } else {
            launchService(export, treeUri, overwrite = false)
        }
    }

    val folderPickerLauncher =
        rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { treeUri ->
            val export = pendingPickerExport
            pendingPickerExport = null
            if (treeUri == null || export == null) return@rememberLauncherForActivityResult

            if (viewModel.defaultExportUri.isNullOrBlank()) {
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        treeUri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION or
                            Intent.FLAG_GRANT_WRITE_URI_PERMISSION,
                    )
                }
                viewModel.setDefaultExportUri(treeUri.toString())
            }

            scope.launch { handleDestinationSelected(export, treeUri) }
        }

    suspend fun startWithDestination(export: PreparedExport) {
        val savedTreeUri = resolveSavedExportTreeUri()
        if (savedTreeUri != null) {
            handleDestinationSelected(export, savedTreeUri)
        } else {
            pendingPickerExport = export
            folderPickerLauncher.launch(null)
        }
    }

    fun buildPreparedExport(localSource: ItemSource, videoFilename: String): PreparedExport {
        val usedNames = mutableSetOf(videoFilename)
        val subtitlePaths = mutableListOf<String>()
        val subtitleFilenames = mutableListOf<String>()
        localSource.mediaStreams
            .filter { stream ->
                val path = stream.path
                stream.type == MediaStreamType.SUBTITLE &&
                    stream.isExternal &&
                    !path.isNullOrBlank() &&
                    !DownloadFiles.isPartial(path)
            }
            .forEach { stream ->
                val path = stream.path ?: return@forEach
                if (File(path).isFile) {
                    val exportName = sidecarExportFilename(videoFilename, stream, usedNames)
                    usedNames.add(exportName)
                    subtitlePaths.add(path)
                    subtitleFilenames.add(exportName)
                }
            }
        return PreparedExport(
            videoPath = localSource.path,
            videoFilename = videoFilename,
            subtitlePaths = subtitlePaths,
            subtitleFilenames = subtitleFilenames,
        )
    }

    val controller =
        remember(viewModel) {
            DownloadExportController { item ->
                val localSource =
                    item.sources.firstOrNull { it.downloadState == DownloadState.FINISHED }
                if (localSource == null || !File(localSource.path).isFile) {
                    Toast.makeText(context, "Download is not complete", Toast.LENGTH_SHORT).show()
                    return@DownloadExportController
                }
                scope.launch {
                    when (val resolution = viewModel.resolveExportFilename(item, localSource)) {
                        is ExportFilenameResolution.Original -> {
                            val prepared = buildPreparedExport(localSource, resolution.filename)
                            startWithDestination(prepared)
                        }
                        is ExportFilenameResolution.Fallback -> {
                            pendingFallbackConfirm =
                                buildPreparedExport(localSource, resolution.filename)
                        }
                    }
                }
            }
        }

    pendingFallbackConfirm?.let { prepared ->
        AlertDialog(
            onDismissRequest = { pendingFallbackConfirm = null },
            title = { Text("Original filename unavailable") },
            text = {
                Text(
                    "The original filename from the server is not available right now. " +
                        "Export as \"${prepared.videoFilename}\" instead?",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingFallbackConfirm = null
                        scope.launch { startWithDestination(prepared) }
                    },
                ) {
                    Text("Continue")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingFallbackConfirm = null }) {
                    Text(stringResource(CoreR.string.cancel))
                }
            },
        )
    }

    pendingOverwrite?.let { overwrite ->
        val conflictList = overwrite.conflictingNames.joinToString("\n")
        AlertDialog(
            onDismissRequest = { pendingOverwrite = null },
            title = { Text("File already exists") },
            text = {
                Text(
                    "The selected folder already contains:\n$conflictList\n\nOverwrite existing file(s)?",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        pendingOverwrite = null
                        launchService(overwrite.export, overwrite.treeUri, overwrite = true)
                    },
                ) {
                    Text("Overwrite")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingOverwrite = null }) {
                    Text(stringResource(CoreR.string.cancel))
                }
            },
        )
    }

    return controller
}
