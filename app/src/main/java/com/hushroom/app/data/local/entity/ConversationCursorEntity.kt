package com.hushroom.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "conversation_cursors")
data class ConversationCursorEntity(
    @PrimaryKey
    @ColumnInfo(name = "group_id")
    val groupId: String,

    @ColumnInfo(name = "last_synced_sequence")
    val lastSyncedSequence: Long = 0L
)
