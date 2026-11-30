package com.hushroom.app.data.model

import com.hushroom.app.data.local.entity.MessageStatus

data class MessageSender(
    val type: String = "user", // "user" or "anonymous"
    val id: String? = null,
    val name: String = "Someone",
    val avatar: String? = null
)

data class ServerMessage(
    val id: String,
    val groupId: String,
    val content: String,
    val type: String = "TEXT",
    val createdAt: String? = null,
    val seqNo: Long = 0,
    val isAnonymous: Boolean = false,
    val isOwn: Boolean = false,
    val expireAt: String? = null,
    val sender: MessageSender? = null
)

data class ChatMessage(
    val id: String,
    val groupId: String,
    val content: String,
    val senderName: String,
    val senderId: String? = null,
    val isOwn: Boolean = false,
    val isAnonymous: Boolean = false,
    val createdAt: String? = null,
    val expireAt: String? = null,
    val isBlurred: Boolean = false,
    val isDeleted: Boolean = false,
    val type: String = "TEXT",
    val seqNo: Long = 0,
    val remainingSeconds: Int = 50,
    val totalLifetimeSeconds: Int = 50,
    val status: MessageStatus = MessageStatus.SENT,
    val deliveredCount: Int = 0,
    val readCount: Int = 0,
    val recipientCount: Int = 0,
    val mediaMeta: MediaMetaDto? = null,
    val mediaId: String? = null,
    val mediaUrl: String? = null,
    val thumbUrl: String? = null,
    val mediaWidthPx: Int = 0,
    val mediaHeightPx: Int = 0,
    val mediaDurationSeconds: Double = 0.0
)
