package com.hushroom.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "messages",
    indices = [
        Index(value = ["group_id", "seq_no"]),
        Index(value = ["group_id", "status"]),
        Index(value = ["server_message_id"])
    ]
)
data class MessageEntity(
    @PrimaryKey
    @ColumnInfo(name = "client_message_id")
    val clientMessageId: String,

    @ColumnInfo(name = "server_message_id")
    val serverMessageId: String? = null,

    @ColumnInfo(name = "group_id")
    val groupId: String,

    @ColumnInfo(name = "sender_id")
    val senderId: String? = null,

    @ColumnInfo(name = "sender_name")
    val senderName: String,

    @ColumnInfo(name = "sender_avatar")
    val senderAvatar: String? = null,

    @ColumnInfo(name = "content")
    val content: String? = null,

    @ColumnInfo(name = "type")
    val type: String = "TEXT",

    @ColumnInfo(name = "is_anonymous")
    val isAnonymous: Boolean = false,

    @ColumnInfo(name = "is_own")
    val isOwn: Boolean = false,

    @ColumnInfo(name = "status")
    val status: MessageStatus = MessageStatus.PENDING,

    @ColumnInfo(name = "seq_no")
    val seqNo: Long = 0,

    @ColumnInfo(name = "delivered_count")
    val deliveredCount: Int = 0,

    @ColumnInfo(name = "read_count")
    val readCount: Int = 0,

    @ColumnInfo(name = "recipient_count")
    val recipientCount: Int = 0,

    @ColumnInfo(name = "is_expired")
    val isExpired: Boolean = false,

    @ColumnInfo(name = "retry_count")
    val retryCount: Int = 0,

    @ColumnInfo(name = "created_at")
    val createdAt: Long = System.currentTimeMillis(),

    @ColumnInfo(name = "expires_at")
    val expiresAt: Long? = null,

    @ColumnInfo(name = "media_id")
    val mediaId: String? = null,

    @ColumnInfo(name = "media_url")
    val mediaUrl: String? = null,

    @ColumnInfo(name = "thumb_url")
    val thumbUrl: String? = null,

    @ColumnInfo(name = "media_width_px")
    val mediaWidthPx: Int = 0,

    @ColumnInfo(name = "media_height_px")
    val mediaHeightPx: Int = 0,

    @ColumnInfo(name = "media_duration_seconds")
    val mediaDurationSeconds: Double = 0.0
)
