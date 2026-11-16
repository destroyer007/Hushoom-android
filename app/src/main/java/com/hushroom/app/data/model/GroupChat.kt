package com.hushroom.app.data.model

data class GroupChat(
    val id: String, // momentId (e.g. group_xxx or server moment ID)
    val title: String,
    val memberNames: List<String> = emptyList(),
    val memberIds: List<String> = emptyList(),
    val lastInteractionTime: Long = System.currentTimeMillis(),
    val lastMessagePreview: String? = null
)
