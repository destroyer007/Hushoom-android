package com.hushroom.app.data.model

enum class MomentType {
    VOICE_SPARK,
    PHOTO_MOMENT,
    WHISPER_TEXT
}

data class Moment(
    val id: String,
    val authorName: String,
    val authorHandle: String,
    val authorAvatarUrl: String,
    val title: String,
    val type: MomentType,
    val isLive: Boolean,
    val activeListeners: Int,
    val expiresRemaining: String,
    val auraColorHex: Long = 0xFFDDB7FF
)
