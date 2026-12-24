package com.hushroom.app.utils

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.File

object ImageUtils {

    fun createTempImageUri(context: Context): Uri? {
        return try {
            val tempFile = File.createTempFile(
                "avatar_${System.currentTimeMillis()}_",
                ".jpg",
                context.cacheDir
            )
            FileProvider.getUriForFile(
                context,
                "${context.packageName}.fileprovider",
                tempFile
            )
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    fun uriToMultipartBodyPart(context: Context, uri: Uri, paramName: String = "file"): MultipartBody.Part? {
        return try {
            val contentResolver = context.contentResolver
            val mimeType = contentResolver.getType(uri) ?: "image/jpeg"
            val inputStream = contentResolver.openInputStream(uri) ?: return null
            val bytes = inputStream.use { it.readBytes() }
            if (bytes.isEmpty()) return null

            val requestFile = bytes.toRequestBody(mimeType.toMediaTypeOrNull())
            val extension = when {
                mimeType.contains("png", ignoreCase = true) -> "png"
                mimeType.contains("webp", ignoreCase = true) -> "webp"
                mimeType.contains("heic", ignoreCase = true) -> "heic"
                else -> "jpg"
            }
            MultipartBody.Part.createFormData(paramName, "profile_pic.$extension", requestFile)
        } catch (e: Exception) {
            e.printStackTrace()
            null
        }
    }

    // TODO(production): In local dev, localhost/IP mismatch requires rewriting host for emulator/device connectivity.
    // In production, ensure backend MINIO_PUBLIC_HOST matches the public domain (e.g. https://media.hushroom.com)
    // so rawUrl host matches baseHttpUrl without needing client-side IP transformation.
    fun sanitizeImageUrl(rawUrl: String?, baseUrl: String): String? {
        if (rawUrl.isNullOrBlank()) return null
        return try {
            val baseHttpUrl = baseUrl.toHttpUrlOrNull() ?: return rawUrl
            val rawHttpUrl = rawUrl.toHttpUrlOrNull() ?: return rawUrl
            val host = rawHttpUrl.host
            if (host == "localhost" || host == "127.0.0.1" || host == "minio" || host != baseHttpUrl.host) {
                rawHttpUrl.newBuilder()
                    .host(baseHttpUrl.host)
                    .build()
                    .toString()
            } else {
                rawUrl
            }
        } catch (e: Exception) {
            rawUrl
        }
    }
}
