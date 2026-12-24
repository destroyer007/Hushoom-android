package com.hushroom.app.data.repository

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Log
import com.hushroom.app.HushroomApp
import com.hushroom.app.data.model.ConfirmUploadRequest
import com.hushroom.app.data.model.MediaDownloadUrlResponse
import com.hushroom.app.data.model.PrepareUploadRequest
import com.hushroom.app.data.model.SelectedMediaItem
import com.hushroom.app.data.remote.HushroomApiService
import com.hushroom.app.utils.ImageUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.InputStream
import java.security.MessageDigest

class MediaRepository(
    private val context: Context,
    private val apiService: HushroomApiService
) {
    private val TAG = "MediaRepository"

    suspend fun inspectMediaItem(uri: Uri): SelectedMediaItem? = withContext(Dispatchers.IO) {
        try {
            val contentResolver = context.contentResolver
            val mimeType = contentResolver.getType(uri) ?: "image/jpeg"
            val isVideo = mimeType.startsWith("video/")

            var fileName = "media_${System.currentTimeMillis()}"
            var sizeBytes = 0L

            contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                if (cursor.moveToFirst()) {
                    if (nameIdx >= 0) fileName = cursor.getString(nameIdx) ?: fileName
                    if (sizeIdx >= 0) sizeBytes = cursor.getLong(sizeIdx)
                }
            }

            if (sizeBytes <= 0) {
                contentResolver.openInputStream(uri)?.use { sizeBytes = it.available().toLong() }
            }

            var width = 0
            var height = 0
            var durationMs = 0L

            if (isVideo) {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(context, uri)
                    val w = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                    val h = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    val dur = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)

                    width = w?.toIntOrNull() ?: 0
                    height = h?.toIntOrNull() ?: 0
                    durationMs = dur?.toLongOrNull() ?: 0L
                } catch (e: Exception) {
                    Log.w(TAG, "Failed to extract video metadata: ${e.message}")
                } finally {
                    retriever.release()
                }
            }

            SelectedMediaItem(
                uri = uri,
                mimeType = mimeType,
                isVideo = isVideo,
                sizeBytes = sizeBytes,
                fileName = fileName,
                durationMs = durationMs,
                widthPx = width,
                heightPx = height
            )
        } catch (e: Exception) {
            Log.e(TAG, "Error inspecting media item: ${e.message}", e)
            null
        }
    }

    suspend fun uploadMedia(
        momentId: String,
        mediaItem: SelectedMediaItem,
        onProgress: (Float) -> Unit = {}
    ): String? = withContext(Dispatchers.IO) {
        try {
            onProgress(0.1f)
            val inputStream: InputStream = context.contentResolver.openInputStream(mediaItem.uri)
                ?: return@withContext null

            val bytes = inputStream.use { it.readBytes() }
            if (bytes.isEmpty()) return@withContext null

            onProgress(0.2f)
            val sha256Hex = calculateSha256(bytes)

            // Step 1: Prepare upload
            val prepareReq = PrepareUploadRequest(
                momentId = momentId,
                mimeType = mediaItem.mimeType,
                fileSize = bytes.size.toLong(),
                hasThumb = false
            )
            val prepareRes = apiService.prepareUpload(prepareReq)
            if (!prepareRes.isSuccessful || prepareRes.body() == null) {
                Log.e(TAG, "Prepare upload failed: ${prepareRes.code()}")
                return@withContext null
            }

            val mediaId = prepareRes.body()!!.mediaId
            val rawUploadUrl = prepareRes.body()!!.uploadUrl
            val originalHostHeader = rawUploadUrl.toHttpUrlOrNull()?.let {
                if (it.port != 80 && it.port != 443) "${it.host}:${it.port}" else it.host
            }
            val uploadUrl = ImageUtils.sanitizeImageUrl(rawUploadUrl, HushroomApp.instance.sessionManager.baseUrl) ?: rawUploadUrl

            onProgress(0.4f)

            // Step 2: PUT directly to MinIO
            // TODO(production): Passes originalHostHeader to keep presigned S3/MinIO signatures aligned.
            // In production, ensure backend MINIO_PUBLIC_HOST matches the public domain (e.g. media.hushroom.com).
            val requestBody = bytes.toRequestBody(mediaItem.mimeType.toMediaTypeOrNull())
            val putRes = apiService.uploadToPresignedUrl(uploadUrl, originalHostHeader, requestBody)
            if (!putRes.isSuccessful) {
                Log.e(TAG, "Presigned PUT upload failed: ${putRes.code()}")
                return@withContext null
            }

            onProgress(0.8f)

            // Step 3: Confirm upload
            val durationSec = if (mediaItem.durationMs > 0) mediaItem.durationMs.toDouble() / 1000.0 else null
            val confirmReq = ConfirmUploadRequest(
                mediaId = mediaId,
                sha256 = sha256Hex,
                fileName = mediaItem.fileName,
                widthPx = if (mediaItem.widthPx > 0) mediaItem.widthPx else null,
                heightPx = if (mediaItem.heightPx > 0) mediaItem.heightPx else null,
                durationSeconds = durationSec,
                fileSizeBytes = bytes.size.toLong()
            )

            val confirmRes = apiService.confirmUpload(confirmReq)
            if (!confirmRes.isSuccessful) {
                Log.e(TAG, "Confirm upload failed: ${confirmRes.code()}")
                return@withContext null
            }

            onProgress(1.0f)
            Log.d(TAG, "Media upload complete: $mediaId")
            mediaId
        } catch (e: Exception) {
            Log.e(TAG, "Media upload exception: ${e.message}", e)
            null
        }
    }

    suspend fun uploadMediaBatch(
        momentId: String,
        mediaItems: List<SelectedMediaItem>,
        onProgress: (Float) -> Unit = {}
    ): List<String?> = withContext(Dispatchers.IO) {
        if (mediaItems.isEmpty()) return@withContext emptyList()
        if (mediaItems.size == 1) {
            val single = uploadMedia(momentId, mediaItems.first(), onProgress)
            return@withContext listOf(single)
        }

        try {
            onProgress(0.1f)
            val preparedBytesList = mediaItems.map { item ->
                val inputStream = context.contentResolver.openInputStream(item.uri) ?: return@withContext List(mediaItems.size) { null }
                val bytes = inputStream.use { it.readBytes() }
                if (bytes.isEmpty()) return@withContext List(mediaItems.size) { null }
                val sha = calculateSha256(bytes)
                Triple(item, bytes, sha)
            }

            // Step 1: Batch Prepare
            val prepareItems = preparedBytesList.map { (item, bytes, _) ->
                com.hushroom.app.data.model.PrepareUploadItemRequest(
                    mimeType = item.mimeType,
                    fileSize = bytes.size.toLong(),
                    hasThumb = false
                )
            }
            val prepareReq = com.hushroom.app.data.model.PrepareUploadBatchRequest(
                momentId = momentId,
                items = prepareItems
            )
            val prepareRes = apiService.prepareUploadBatch(prepareReq)
            if (!prepareRes.isSuccessful || prepareRes.body() == null || prepareRes.body()!!.items.size != mediaItems.size) {
                Log.w(TAG, "Batch prepare failed or returned count mismatch, falling back to sequential upload")
                return@withContext mediaItems.mapIndexed { idx, item ->
                    uploadMedia(momentId, item) { p ->
                        onProgress((idx + p) / mediaItems.size)
                    }
                }
            }

            val preparedResponses = prepareRes.body()!!.items
            onProgress(0.3f)

            // Step 2: PUT directly to MinIO for each file
            val uploadedMediaIds = mutableListOf<String?>()
            val confirmRequests = mutableListOf<com.hushroom.app.data.model.ConfirmUploadRequest>()

            for (i in preparedBytesList.indices) {
                val (item, bytes, sha256Hex) = preparedBytesList[i]
                val prep = preparedResponses[i]
                val mediaId = prep.mediaId
                val rawUploadUrl = prep.uploadUrl
                val originalHostHeader = rawUploadUrl.toHttpUrlOrNull()?.let {
                    if (it.port != 80 && it.port != 443) "${it.host}:${it.port}" else it.host
                }
                val uploadUrl = ImageUtils.sanitizeImageUrl(rawUploadUrl, HushroomApp.instance.sessionManager.baseUrl) ?: rawUploadUrl

                val requestBody = bytes.toRequestBody(item.mimeType.toMediaTypeOrNull())
                val putRes = apiService.uploadToPresignedUrl(uploadUrl, originalHostHeader, requestBody)
                if (!putRes.isSuccessful) {
                    Log.e(TAG, "Presigned PUT upload failed for batch item $i: ${putRes.code()}")
                    uploadedMediaIds.add(null)
                    continue
                }

                uploadedMediaIds.add(mediaId)
                val durationSec = if (item.durationMs > 0) item.durationMs.toDouble() / 1000.0 else null
                confirmRequests.add(
                    com.hushroom.app.data.model.ConfirmUploadRequest(
                        mediaId = mediaId,
                        sha256 = sha256Hex,
                        fileName = item.fileName,
                        widthPx = if (item.widthPx > 0) item.widthPx else null,
                        heightPx = if (item.heightPx > 0) item.heightPx else null,
                        durationSeconds = durationSec,
                        fileSizeBytes = bytes.size.toLong()
                    )
                )

                onProgress(0.3f + 0.5f * ((i + 1).toFloat() / mediaItems.size))
            }

            // Step 3: Batch Confirm
            if (confirmRequests.isNotEmpty()) {
                val confirmReq = com.hushroom.app.data.model.ConfirmUploadBatchRequest(items = confirmRequests)
                val confirmRes = apiService.confirmUploadBatch(confirmReq)
                if (!confirmRes.isSuccessful) {
                    Log.e(TAG, "Confirm batch upload failed: ${confirmRes.code()}")
                }
            }

            onProgress(1.0f)
            uploadedMediaIds
        } catch (e: Exception) {
            Log.e(TAG, "Batch media upload exception: ${e.message}", e)
            mediaItems.mapIndexed { idx, item ->
                uploadMedia(momentId, item) { p ->
                    onProgress((idx + p) / mediaItems.size)
                }
            }
        }
    }

    suspend fun getDownloadUrl(mediaId: String, isThumb: Boolean = false): MediaDownloadUrlResponse? =
        withContext(Dispatchers.IO) {
            try {
                val res = apiService.getMediaDownloadUrl(mediaId, isThumb)
                if (res.isSuccessful && res.body() != null) {
                    val body = res.body()!!
                    val baseUrl = HushroomApp.instance.sessionManager.baseUrl
                    val sanitizedUrl = ImageUtils.sanitizeImageUrl(body.url, baseUrl) ?: body.url
                    val sanitizedThumb = body.thumbUrl?.let { ImageUtils.sanitizeImageUrl(it, baseUrl) }
                    body.copy(url = sanitizedUrl, thumbUrl = sanitizedThumb)
                } else null
            } catch (e: Exception) {
                Log.e(TAG, "getDownloadUrl failed for $mediaId: ${e.message}")
                null
            }
        }

    private fun calculateSha256(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256")
        val hashBytes = digest.digest(bytes)
        return hashBytes.joinToString("") { "%02x".format(it) }
    }
}
