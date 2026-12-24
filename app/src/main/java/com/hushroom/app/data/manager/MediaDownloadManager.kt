package com.hushroom.app.data.manager

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.util.Log
import com.hushroom.app.data.local.SessionManager
import com.hushroom.app.data.repository.MediaRepository
import com.hushroom.app.utils.ImageUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.PriorityBlockingQueue
import java.util.concurrent.TimeUnit

enum class DownloadPriority(val valRank: Int) {
    P0_ACTIVE_CHAT(0),
    P1_RECENT_CHAT(1),
    P2_HISTORY(2)
}

data class DownloadTask(
    val mediaId: String,
    val groupId: String,
    var priority: DownloadPriority = DownloadPriority.P2_HISTORY,
    val isThumb: Boolean = false,
    val enqueuedAt: Long = System.currentTimeMillis()
) : Comparable<DownloadTask> {
    override fun compareTo(other: DownloadTask): Int {
        val prioComp = this.priority.valRank.compareTo(other.priority.valRank)
        if (prioComp != 0) return prioComp
        return this.enqueuedAt.compareTo(other.enqueuedAt)
    }
}

class MediaDownloadManager(
    private val context: Context,
    private val mediaRepository: MediaRepository,
    private val sessionManager: SessionManager
) {
    private val TAG = "MediaDownloadManager"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(120, TimeUnit.SECONDS)
        .writeTimeout(120, TimeUnit.SECONDS)
        .build()

    private val mediaCacheDir: File by lazy {
        File(context.cacheDir, "media_cache").apply { if (!exists()) mkdirs() }
    }

    private val queue = PriorityBlockingQueue<DownloadTask>()
    private val activeTasks = ConcurrentHashMap.newKeySet<String>()

    // Map of mediaId -> Download progress (0.0f .. 1.0f, or -1.0f on error)
    private val _downloadProgress = MutableStateFlow<Map<String, Float>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, Float>> = _downloadProgress.asStateFlow()

    // Map of mediaId -> Local cached File path
    private val _cachedFiles = MutableStateFlow<Map<String, File>>(emptyMap())
    val cachedFiles: StateFlow<Map<String, File>> = _cachedFiles.asStateFlow()

    // Map of mediaId -> Local cached Thumbnail Frame File
    private val _cachedThumbnails = MutableStateFlow<Map<String, File>>(emptyMap())
    val cachedThumbnails: StateFlow<Map<String, File>> = _cachedThumbnails.asStateFlow()

    @Volatile
    var activeGroupId: String? = null
        private set

    init {
        // Start 3 concurrent worker loops
        repeat(3) {
            scope.launch {
                workerLoop()
            }
        }
        // Scan existing cache dir
        scanCacheDir()
    }

    fun setActiveGroup(groupId: String?) {
        activeGroupId = groupId
        if (groupId != null) {
            val tasks = mutableListOf<DownloadTask>()
            queue.drainTo(tasks)
            tasks.forEach { task ->
                if (task.groupId == groupId) {
                    task.priority = DownloadPriority.P0_ACTIVE_CHAT
                }
            }
            queue.addAll(tasks)
        }
    }

    fun enqueueDownload(mediaId: String, groupId: String, priority: DownloadPriority = DownloadPriority.P2_HISTORY, isThumb: Boolean = false) {
        if (mediaId.isBlank()) return

        val cached = getCachedFile(mediaId)
        if (cached != null && cached.exists() && cached.length() > 0L) {
            updateCachedMap(mediaId, cached)
            updateProgressMap(mediaId, 1.0f)
            ensureVideoThumbnail(mediaId, cached)
            return
        }

        if (activeTasks.contains(mediaId)) return

        val effectivePriority = if (groupId == activeGroupId) DownloadPriority.P0_ACTIVE_CHAT else priority
        val task = DownloadTask(mediaId, groupId, effectivePriority, isThumb)
        queue.offer(task)
        updateProgressMap(mediaId, 0.05f)
    }

    fun getCachedFile(mediaId: String): File? {
        val mp4File = File(mediaCacheDir, "media_$mediaId.mp4")
        if (mp4File.exists() && mp4File.length() > 0L) return mp4File

        val datFile = File(mediaCacheDir, "media_$mediaId.dat")
        if (datFile.exists() && datFile.length() > 0L) {
            if (datFile.renameTo(mp4File)) {
                return mp4File
            }
            return datFile
        }
        return null
    }

    fun getThumbnailFile(mediaId: String): File? {
        val thumbFile = File(mediaCacheDir, "thumb_$mediaId.jpg")
        if (thumbFile.exists() && thumbFile.length() > 0L) return thumbFile

        val videoFile = getCachedFile(mediaId)
        if (videoFile != null && videoFile.exists()) {
            return extractAndSaveVideoFrame(mediaId, videoFile)
        }
        return null
    }

    private fun extractAndSaveVideoFrame(mediaId: String, videoFile: File): File? {
        val thumbFile = File(mediaCacheDir, "thumb_$mediaId.jpg")
        if (thumbFile.exists() && thumbFile.length() > 0L) {
            updateThumbnailMap(mediaId, thumbFile)
            return thumbFile
        }

        return try {
            val retriever = MediaMetadataRetriever()
            java.io.FileInputStream(videoFile).use { fis ->
                retriever.setDataSource(fis.fd)
            }
            val bitmap = retriever.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.getFrameAtTime()
            retriever.release()

            if (bitmap != null) {
                FileOutputStream(thumbFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 85, out)
                }
                bitmap.recycle()
                if (thumbFile.exists() && thumbFile.length() > 0L) {
                    updateThumbnailMap(mediaId, thumbFile)
                    thumbFile
                } else null
            } else null
        } catch (e: Exception) {
            Log.d(TAG, "Not a video or could not extract video frame for $mediaId: ${e.message}")
            null
        }
    }

    private fun ensureVideoThumbnail(mediaId: String, file: File) {
        scope.launch(Dispatchers.IO) {
            val thumbFile = File(mediaCacheDir, "thumb_$mediaId.jpg")
            if (!thumbFile.exists() || thumbFile.length() == 0L) {
                extractAndSaveVideoFrame(mediaId, file)
            } else {
                updateThumbnailMap(mediaId, thumbFile)
            }
        }
    }

    private suspend fun workerLoop() {
        while (true) {
            try {
                val task = queue.take()
                if (activeTasks.contains(task.mediaId)) continue

                val cached = getCachedFile(task.mediaId)
                if (cached != null && cached.exists() && cached.length() > 0L) {
                    updateCachedMap(task.mediaId, cached)
                    updateProgressMap(task.mediaId, 1.0f)
                    ensureVideoThumbnail(task.mediaId, cached)
                    continue
                }

                activeTasks.add(task.mediaId)
                processTask(task)
                activeTasks.remove(task.mediaId)
            } catch (e: Exception) {
                Log.e(TAG, "Worker loop error: ${e.message}")
            }
        }
    }

    private suspend fun processTask(task: DownloadTask) {
        try {
            updateProgressMap(task.mediaId, 0.1f)
            val downloadRes = mediaRepository.getDownloadUrl(task.mediaId, task.isThumb)
            val rawUrl = downloadRes?.url ?: downloadRes?.thumbUrl
            if (rawUrl.isNullOrBlank()) {
                Log.e(TAG, "Failed to resolve download URL for ${task.mediaId}")
                updateProgressMap(task.mediaId, -1.0f)
                return
            }

            val sanitizedUrl = ImageUtils.sanitizeImageUrl(rawUrl, sessionManager.baseUrl) ?: rawUrl
            updateProgressMap(task.mediaId, 0.3f)

            val request = Request.Builder().url(sanitizedUrl).build()
            val response = withContext(Dispatchers.IO) { okHttpClient.newCall(request).execute() }

            if (!response.isSuccessful || response.body == null) {
                Log.e(TAG, "HTTP download failed for ${task.mediaId}: ${response.code}")
                updateProgressMap(task.mediaId, -1.0f)
                return
            }

            val targetFile = File(mediaCacheDir, "media_${task.mediaId}.mp4")
            val tempFile = File(mediaCacheDir, "temp_${task.mediaId}.tmp")

            val responseBody = response.body!!
            val totalBytes = responseBody.contentLength()
            var downloadedBytes = 0L

            responseBody.byteStream().use { input ->
                FileOutputStream(tempFile).use { output ->
                    val buffer = ByteArray(8192)
                    var bytesRead: Int
                    while (input.read(buffer).also { bytesRead = it } != -1) {
                        output.write(buffer, 0, bytesRead)
                        downloadedBytes += bytesRead
                        if (totalBytes > 0) {
                            val progress = 0.3f + 0.65f * (downloadedBytes.toFloat() / totalBytes.toFloat())
                            updateProgressMap(task.mediaId, progress)
                        }
                    }
                }
            }

            if (targetFile.exists()) {
                targetFile.delete()
            }
            val fileSaved = if (tempFile.renameTo(targetFile)) {
                true
            } else {
                try {
                    tempFile.copyTo(targetFile, overwrite = true)
                    tempFile.delete()
                    true
                } catch (e: Exception) {
                    false
                }
            }

            if (fileSaved && targetFile.exists() && targetFile.length() > 0L) {
                updateCachedMap(task.mediaId, targetFile)
                updateProgressMap(task.mediaId, 1.0f)
                ensureVideoThumbnail(task.mediaId, targetFile)
                Log.d(TAG, "Successfully downloaded & cached media ${task.mediaId}")
            } else {
                updateProgressMap(task.mediaId, -1.0f)
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed downloading media ${task.mediaId}: ${e.message}", e)
            updateProgressMap(task.mediaId, -1.0f)
        }
    }

    private fun scanCacheDir() {
        val files = mediaCacheDir.listFiles() ?: return
        val map = mutableMapOf<String, File>()
        val thumbs = mutableMapOf<String, File>()
        val progress = mutableMapOf<String, Float>()

        files.forEach { file ->
            if (file.name.startsWith("media_") && file.length() > 0L) {
                if (file.name.endsWith(".dat")) {
                    val mediaId = file.name.removePrefix("media_").removeSuffix(".dat")
                    val mp4File = File(mediaCacheDir, "media_$mediaId.mp4")
                    if (file.renameTo(mp4File)) {
                        map[mediaId] = mp4File
                    } else {
                        map[mediaId] = file
                    }
                    progress[mediaId] = 1.0f
                } else if (file.name.endsWith(".mp4")) {
                    val mediaId = file.name.removePrefix("media_").removeSuffix(".mp4")
                    map[mediaId] = file
                    progress[mediaId] = 1.0f
                }
            }
        }

        map.forEach { (mediaId, file) ->
            val thumbFile = File(mediaCacheDir, "thumb_$mediaId.jpg")
            if (thumbFile.exists() && thumbFile.length() > 0L) {
                thumbs[mediaId] = thumbFile
            } else {
                ensureVideoThumbnail(mediaId, file)
            }
        }

        _cachedFiles.value = map
        _cachedThumbnails.value = thumbs
        _downloadProgress.value = progress
    }

    private fun updateProgressMap(mediaId: String, progress: Float) {
        val current = _downloadProgress.value.toMutableMap()
        current[mediaId] = progress
        _downloadProgress.value = current
    }

    private fun updateCachedMap(mediaId: String, file: File) {
        val current = _cachedFiles.value.toMutableMap()
        current[mediaId] = file
        _cachedFiles.value = current
    }

    private fun updateThumbnailMap(mediaId: String, file: File) {
        val current = _cachedThumbnails.value.toMutableMap()
        current[mediaId] = file
        _cachedThumbnails.value = current
    }
}
