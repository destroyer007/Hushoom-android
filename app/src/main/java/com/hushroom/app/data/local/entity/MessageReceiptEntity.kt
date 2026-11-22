package com.hushroom.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index

@Entity(
    tableName = "message_receipts",
    primaryKeys = ["message_id", "user_id"],
    indices = [
        Index(value = ["user_id"])
    ]
)
data class MessageReceiptEntity(
    @ColumnInfo(name = "message_id")
    val messageId: String,

    @ColumnInfo(name = "user_id")
    val userId: String,

    @ColumnInfo(name = "delivered_at")
    val deliveredAt: Long? = null,

    @ColumnInfo(name = "read_at")
    val readAt: Long? = null
)
