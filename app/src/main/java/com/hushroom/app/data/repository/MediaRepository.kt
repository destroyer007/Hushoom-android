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
            val uploadUrl = ImageUtils.sanitizeImageUrl(rawUploadUrl, HushroomApp.instance.sessionManager.baseUrl) ?: rawUploadUrl

            onProgress(0.4f)

            // Step 2: PUT directly to MinIO
            val requestBody = bytes.toRequestBody(mediaItem.mimeType.toMediaTypeOrNull())
            val putRes = apiService.uploadToPresignedUrl(uploadUrl, requestBody)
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
