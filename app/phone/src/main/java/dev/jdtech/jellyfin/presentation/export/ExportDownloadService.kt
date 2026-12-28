package dev.jdtech.jellyfin.presentation.export

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.SystemClock
import android.provider.DocumentsContract
import android.system.ErrnoException
import android.system.Os
import android.system.OsConstants
import android.webkit.MimeTypeMap
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.content.getSystemService
import dev.jdtech.jellyfin.core.R as CoreR
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import timber.log.Timber

/**
 * Foreground service that copies a completed download (and any completed external subtitle
 * sidecars) to a user-selected SAF directory, keeping the app's own download files intact.
 *
 * Shows a progress notification with a Cancel action, deletes partial destination files on failure
 * or cancellation, and reports low storage space.
 */
class ExportDownloadService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val activeJobs = ConcurrentHashMap<Int, Job>()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_CANCEL -> {
                val exportId = intent.getIntExtra(EXTRA_EXPORT_ID, -1)
                activeJobs[exportId]?.cancel()
                if (activeJobs.isEmpty()) stopSelf()
                return START_NOT_STICKY
            }
            ACTION_EXPORT -> {
                val videoPath = intent.getStringExtra(EXTRA_VIDEO_PATH)
                val videoFilename = intent.getStringExtra(EXTRA_VIDEO_FILENAME)
                val treeUriString = intent.getStringExtra(EXTRA_TREE_URI)
                val subtitlePaths = intent.getStringArrayListExtra(EXTRA_SUBTITLE_PATHS).orEmpty()
                val subtitleFilenames =
                    intent.getStringArrayListExtra(EXTRA_SUBTITLE_FILENAMES).orEmpty()
                val overwriteExisting = intent.getBooleanExtra(EXTRA_OVERWRITE, false)

                if (videoPath == null || videoFilename == null || treeUriString == null) {
                    if (activeJobs.isEmpty()) stopSelf()
                    return START_NOT_STICKY
                }

                val exportId = nextExportId.incrementAndGet()
                val treeUri = Uri.parse(treeUriString)
                val sidecars = subtitlePaths.zip(subtitleFilenames)

                enterForeground(exportId, videoFilename, progressPercent = 0)

                val job =
                    scope.launch {
                        try {
                            runExport(
                                exportId = exportId,
                                videoFile = File(videoPath),
                                videoFilename = videoFilename,
                                sidecars = sidecars.map { (p, n) -> File(p) to n },
                                treeUri = treeUri,
                                overwriteExisting = overwriteExisting,
                            )
                        } finally {
                            activeJobs.remove(exportId)
                            if (activeJobs.isEmpty()) {
                                stopForegroundCompat()
                                stopSelf()
                            }
                        }
                    }
                activeJobs[exportId] = job
            }
            else -> {
                if (activeJobs.isEmpty()) stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        activeJobs.values.forEach { it.cancel() }
        activeJobs.clear()
        scope.cancel()
        super.onDestroy()
    }

    private suspend fun runExport(
        exportId: Int,
        videoFile: File,
        videoFilename: String,
        sidecars: List<Pair<File, String>>,
        treeUri: Uri,
        overwriteExisting: Boolean,
    ) {
        val createdUris = mutableListOf<Uri>()
        try {
            if (!videoFile.isFile) {
                throw IOException("Downloaded file not found")
            }
            val validSidecars = sidecars.filter { (file, _) -> file.isFile }
            val filesToCopy = listOf(videoFile to videoFilename) + validSidecars
            val totalBytes = filesToCopy.sumOf { (file, _) -> file.length() }.coerceAtLeast(1L)

            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, treeDocId)

            val existingDocs = queryExistingChildDocuments(this, treeUri)
            var copiedBytes = 0L
            var lastNotifyTime = 0L
            var lastPercent = -1

            for ((sourceFile, targetFilename) in filesToCopy) {
                coroutineContext.ensureActive()

                val existingDocId = existingDocs[targetFilename.lowercase()]
                if (existingDocId != null) {
                    if (!overwriteExisting) {
                        throw IOException("File already exists: $targetFilename")
                    }
                    val existingUri =
                        DocumentsContract.buildDocumentUriUsingTree(treeUri, existingDocId)
                    DocumentsContract.deleteDocument(contentResolver, existingUri)
                }

                val mimeType = mimeTypeForFilename(targetFilename)
                val targetUri =
                    DocumentsContract.createDocument(
                        contentResolver,
                        parentDocUri,
                        mimeType,
                        targetFilename,
                    ) ?: throw IOException("Could not create destination file: $targetFilename")
                createdUris.add(targetUri)

                val remainingBytes = totalBytes - copiedBytes
                copyFileToUri(
                    sourceFile = sourceFile,
                    targetUri = targetUri,
                    requiredBytes = remainingBytes,
                    onBytesCopied = { delta ->
                        copiedBytes += delta
                        val percent = ((copiedBytes * 100L) / totalBytes).toInt().coerceIn(0, 100)
                        val now = SystemClock.elapsedRealtime()
                        if (percent != lastPercent && (now - lastNotifyTime >= 250L || percent == 100)) {
                            lastNotifyTime = now
                            lastPercent = percent
                            updateProgressNotification(exportId, videoFilename, percent)
                        }
                    },
                )
            }

            val resultText =
                if (validSidecars.isNotEmpty()) {
                    val subLabel =
                        if (validSidecars.size == 1) "1 subtitle" else "${validSidecars.size} subtitles"
                    "Exported $videoFilename (+ $subLabel)"
                } else {
                    "Exported $videoFilename"
                }
            postResultNotification(
                notificationId = RESULT_NOTIFICATION_BASE + exportId,
                title = "Export complete",
                text = resultText,
            )
        } catch (e: CancellationException) {
            deletePartialFiles(createdUris)
            postResultNotification(
                notificationId = RESULT_NOTIFICATION_BASE + exportId,
                title = "Export cancelled",
                text = videoFilename,
            )
            throw e
        } catch (e: LowSpaceException) {
            Timber.w(e, "Export failed due to low storage space for %s", videoFilename)
            deletePartialFiles(createdUris)
            postResultNotification(
                notificationId = RESULT_NOTIFICATION_BASE + exportId,
                title = "Not enough storage space",
                text = "Could not export $videoFilename due to low space.",
            )
        } catch (e: Throwable) {
            Timber.e(e, "Export failed for %s", videoFilename)
            deletePartialFiles(createdUris)
            if (isOutOfSpaceError(e)) {
                postResultNotification(
                    notificationId = RESULT_NOTIFICATION_BASE + exportId,
                    title = "Not enough storage space",
                    text = "Could not export $videoFilename due to low space.",
                )
            } else {
                postResultNotification(
                    notificationId = RESULT_NOTIFICATION_BASE + exportId,
                    title = "Export failed",
                    text = e.localizedMessage ?: videoFilename,
                )
            }
        } finally {
            getSystemService<NotificationManager>()?.cancel(PROGRESS_NOTIFICATION_BASE + exportId)
        }
    }

    private suspend fun copyFileToUri(
        sourceFile: File,
        targetUri: Uri,
        requiredBytes: Long,
        onBytesCopied: (Long) -> Unit,
    ) {
        val pfd =
            contentResolver.openFileDescriptor(targetUri, "w")
                ?: throw IOException("Could not open destination file for writing")
        pfd.use { descriptor ->
            checkAvailableSpace(descriptor.fileDescriptor, requiredBytes)
            FileInputStream(sourceFile).use { input ->
                FileOutputStream(descriptor.fileDescriptor).use { output ->
                    val buffer = ByteArray(COPY_BUFFER_BYTES)
                    while (true) {
                        coroutineContext.ensureActive()
                        val read = input.read(buffer)
                        if (read <= 0) break
                        try {
                            output.write(buffer, 0, read)
                        } catch (e: IOException) {
                            if (isOutOfSpaceError(e)) throw LowSpaceException(e)
                            throw e
                        }
                        onBytesCopied(read.toLong())
                    }
                    try {
                        output.flush()
                    } catch (e: IOException) {
                        if (isOutOfSpaceError(e)) throw LowSpaceException(e)
                        throw e
                    }
                }
            }
        }
    }

    private fun checkAvailableSpace(fd: java.io.FileDescriptor, requiredBytes: Long) {
        try {
            val stat = Os.fstatvfs(fd)
            val available = stat.f_bavail * stat.f_frsize
            if (available > 0L && available < requiredBytes) {
                throw LowSpaceException(
                    IOException("Need $requiredBytes bytes, only $available available"),
                )
            }
        } catch (e: LowSpaceException) {
            throw e
        } catch (_: Throwable) {
            // Some SAF providers do not support fstatvfs; fall back to ENOSPC detection during write.
        }
    }

    private fun deletePartialFiles(uris: List<Uri>) {
        uris.forEach { uri ->
            try {
                DocumentsContract.deleteDocument(contentResolver, uri)
            } catch (e: Throwable) {
                Timber.w(e, "Failed to delete partial exported file %s", uri)
            }
        }
    }

    private fun enterForeground(exportId: Int, filename: String, progressPercent: Int) {
        val notification = buildProgressNotification(exportId, filename, progressPercent)
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    PROGRESS_NOTIFICATION_BASE + exportId,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
                )
            } else {
                startForeground(PROGRESS_NOTIFICATION_BASE + exportId, notification)
            }
        } catch (e: Exception) {
            Timber.e(e, "ExportDownloadService could not enter foreground")
        }
    }

    private fun updateProgressNotification(exportId: Int, filename: String, progressPercent: Int) {
        getSystemService<NotificationManager>()
            ?.notify(
                PROGRESS_NOTIFICATION_BASE + exportId,
                buildProgressNotification(exportId, filename, progressPercent),
            )
    }

    private fun buildProgressNotification(
        exportId: Int,
        filename: String,
        progressPercent: Int,
    ): android.app.Notification {
        val cancelIntent =
            Intent(this, ExportDownloadService::class.java).apply {
                action = ACTION_CANCEL
                putExtra(EXTRA_EXPORT_ID, exportId)
            }
        val cancelPendingIntent =
            PendingIntent.getService(
                this,
                exportId,
                cancelIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(CoreR.drawable.ic_save)
            .setContentTitle("Exporting $filename")
            .setContentText("$progressPercent%")
            .setProgress(100, progressPercent, false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .addAction(0, getString(CoreR.string.cancel), cancelPendingIntent)
            .build()
    }

    private fun postResultNotification(notificationId: Int, title: String, text: String) {
        val notification =
            NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(CoreR.drawable.ic_save)
                .setContentTitle(title)
                .setContentText(text)
                .setAutoCancel(true)
                .build()
        getSystemService<NotificationManager>()?.notify(notificationId, notification)
    }

    private fun ensureNotificationChannel() {
        val manager = getSystemService<NotificationManager>() ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel =
            NotificationChannel(
                CHANNEL_ID,
                "Exports",
                NotificationManager.IMPORTANCE_LOW,
            )
        manager.createNotificationChannel(channel)
    }

    private fun stopForegroundCompat() {
        stopForeground(STOP_FOREGROUND_REMOVE)
    }

    private class LowSpaceException(cause: Throwable) : IOException(cause)

    companion object {
        private const val CHANNEL_ID = "shutterplay_exports"
        private const val PROGRESS_NOTIFICATION_BASE = 41000
        private const val RESULT_NOTIFICATION_BASE = 42000
        private const val COPY_BUFFER_BYTES = 64 * 1024

        private const val ACTION_EXPORT = "app.shutterplay.action.EXPORT_DOWNLOAD"
        private const val ACTION_CANCEL = "app.shutterplay.action.CANCEL_EXPORT"

        private const val EXTRA_EXPORT_ID = "export_id"
        private const val EXTRA_VIDEO_PATH = "video_path"
        private const val EXTRA_VIDEO_FILENAME = "video_filename"
        private const val EXTRA_SUBTITLE_PATHS = "subtitle_paths"
        private const val EXTRA_SUBTITLE_FILENAMES = "subtitle_filenames"
        private const val EXTRA_TREE_URI = "tree_uri"
        private const val EXTRA_OVERWRITE = "overwrite"

        private val nextExportId = AtomicInteger(1)

        fun start(
            context: Context,
            videoPath: String,
            videoFilename: String,
            subtitlePaths: List<String>,
            subtitleFilenames: List<String>,
            treeUri: Uri,
            overwriteExisting: Boolean,
        ) {
            val intent =
                Intent(context, ExportDownloadService::class.java).apply {
                    action = ACTION_EXPORT
                    putExtra(EXTRA_VIDEO_PATH, videoPath)
                    putExtra(EXTRA_VIDEO_FILENAME, videoFilename)
                    putStringArrayListExtra(EXTRA_SUBTITLE_PATHS, ArrayList(subtitlePaths))
                    putStringArrayListExtra(EXTRA_SUBTITLE_FILENAMES, ArrayList(subtitleFilenames))
                    putExtra(EXTRA_TREE_URI, treeUri.toString())
                    putExtra(EXTRA_OVERWRITE, overwriteExisting)
                }
            ContextCompat.startForegroundService(context, intent)
        }

        /**
         * Queries child documents in a SAF [treeUri], returning a map of lowercase display name to
         * document ID.
         */
        fun queryExistingChildDocuments(context: Context, treeUri: Uri): Map<String, String> {
            val result = mutableMapOf<String, String>()
            val treeDocId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeDocId)
            val projection =
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                )
            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idIdx =
                    cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameIdx =
                    cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                while (cursor.moveToNext()) {
                    if (idIdx < 0 || nameIdx < 0) continue
                    val docId = cursor.getString(idIdx) ?: continue
                    val name = cursor.getString(nameIdx) ?: continue
                    result[name.lowercase()] = docId
                }
            }
            return result
        }

        private fun mimeTypeForFilename(filename: String): String {
            val ext = filename.substringAfterLast('.', "").lowercase()
            return when (ext) {
                "mkv" -> "video/x-matroska"
                "mp4",
                "m4v" -> "video/mp4"
                "webm" -> "video/webm"
                "avi" -> "video/x-msvideo"
                "mov" -> "video/quicktime"
                "srt" -> "application/x-subrip"
                "ass",
                "ssa" -> "text/x-ssa"
                "vtt" -> "text/vtt"
                else ->
                    MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext)
                        ?: "application/octet-stream"
            }
        }

        private fun isOutOfSpaceError(error: Throwable): Boolean {
            var current: Throwable? = error
            while (current != null) {
                if (current is ErrnoException && current.errno == OsConstants.ENOSPC) {
                    return true
                }
                val msg = current.message.orEmpty()
                if (
                    msg.contains("ENOSPC", ignoreCase = true) ||
                        msg.contains("No space left", ignoreCase = true)
                ) {
                    return true
                }
                current = current.cause
            }
            return false
        }
    }
}
