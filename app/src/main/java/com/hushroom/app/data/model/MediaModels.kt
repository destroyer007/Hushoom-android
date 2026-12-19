package com.hushroom.app.data.model

import android.net.Uri

data class PrepareUploadRequest(
    val momentId: String,
    val mimeType: String,
    val fileSize: Long,
    val hasThumb: Boolean = false
)

data class PrepareUploadResponse(
    val mediaId: String,
    val uploadUrl: String,
    val thumbUploadUrl: String? = null
)

data class ConfirmUploadRequest(
    val mediaId: String,
    val sha256: String,
    val fileName: String? = null,
    val widthPx: Int? = null,
    val heightPx: Int? = null,
    val durationSeconds: Double? = null,
    val fileSizeBytes: Long
)

data class PrepareUploadBatchRequest(
    val momentId: String,
    val items: List<PrepareUploadItemRequest>
)

data class PrepareUploadItemRequest(
    val mimeType: String,
    val fileSize: Long,
    val hasThumb: Boolean = false
)

data class PrepareUploadBatchResponse(
    val items: List<PrepareUploadResponse>
)

data class ConfirmUploadBatchRequest(
    val items: List<ConfirmUploadRequest>
)

data class ConfirmUploadBatchResponse(
    val ok: Boolean,
    val confirmedCount: Int
)

data class MediaDownloadUrlResponse(
    val url: String,
    val thumbUrl: String? = null,
    val expiresAt: String,
    val processingStatus: String? = null
)

data class MediaMetaDto(
    val mediaId: String,
    val durationSeconds: Double? = null,
    val widthPx: Int? = null,
    val heightPx: Int? = null,
    val waveformData: List<Float>? = null,
    val encryptionVersion: Int = 1,
    val processingStatus: String? = null
)

data class SelectedMediaItem(
    val uri: Uri,
    val mimeType: String,
    val isVideo: Boolean,
    val sizeBytes: Long,
    val fileName: String,
    val durationMs: Long = 0,
    val widthPx: Int = 0,
    val heightPx: Int = 0
)
