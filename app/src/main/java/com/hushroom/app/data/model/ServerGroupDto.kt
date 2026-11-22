package com.hushroom.app.data.model

import com.google.gson.annotations.SerializedName

data class ServerGroupDto(
    val id: String,
    val title: String? = null,
    @SerializedName("admin_id") val adminId: String? = null,
    @SerializedName("creation_date") val creationDate: String? = null,
    @SerializedName("last_updated") val lastUpdated: String? = null,
    @SerializedName("expiry_at") val expiryAt: String? = null,
    @SerializedName("pair_key") val pairKey: String? = null,
    @SerializedName("member_count") val memberCount: Int? = null
)
