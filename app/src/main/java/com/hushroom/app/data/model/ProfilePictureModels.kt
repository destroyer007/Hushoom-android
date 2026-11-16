package com.hushroom.app.data.model

import com.google.gson.annotations.SerializedName

data class ProfilePictureUploadData(
    @SerializedName("pictureId") val pictureId: String? = null,
    @SerializedName("version") val version: Int? = null,
    @SerializedName("processingStatus") val processingStatus: String? = null
)

data class ProfilePictureUploadResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("message") val message: String? = null,
    @SerializedName("data") val data: ProfilePictureUploadData? = null
)

data class ProfilePictureUrlData(
    @SerializedName("hasProfilePicture") val hasProfilePicture: Boolean = false,
    @SerializedName("pictureId") val pictureId: String? = null,
    @SerializedName("version") val version: Int? = null,
    @SerializedName("processingStatus") val processingStatus: String? = null,
    @SerializedName("thumbnailUrl") val thumbnailUrl: String? = null,
    @SerializedName("thumbnailExpiresAt") val thumbnailExpiresAt: String? = null,
    @SerializedName("originalUrl") val originalUrl: String? = null,
    @SerializedName("originalExpiresAt") val originalExpiresAt: String? = null
)

data class ProfilePictureUrlResponse(
    @SerializedName("success") val success: Boolean,
    @SerializedName("data") val data: ProfilePictureUrlData? = null,
    @SerializedName("message") val message: String? = null
)
