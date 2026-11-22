package com.hushroom.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.hushroom.app.data.local.entity.ConversationCursorEntity
import com.hushroom.app.data.local.entity.MessageEntity
import com.hushroom.app.data.local.entity.MessageReceiptEntity
import com.hushroom.app.data.local.entity.MessageStatus
import kotlinx.coroutines.flow.Flow

@Dao
interface MessageDao {

    @Query("SELECT * FROM messages WHERE group_id = :groupId ORDER BY seq_no ASC, created_at ASC")
    fun observeMessagesForGroup(groupId: String): Flow<List<MessageEntity>>

    @Query("SELECT * FROM messages WHERE client_message_id = :clientMessageId LIMIT 1")
    suspend fun getMessageByClientId(clientMessageId: String): MessageEntity?

    @Query("SELECT * FROM messages WHERE server_message_id = :serverMessageId LIMIT 1")
    suspend fun getMessageByServerId(serverMessageId: String): MessageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplaceMessage(message: MessageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplaceMessages(messages: List<MessageEntity>)

    @Query("""
        UPDATE messages 
        SET status = :status, 
            server_message_id = COALESCE(:serverMessageId, server_message_id),
            seq_no = CASE WHEN :seqNo > 0 THEN :seqNo ELSE seq_no END
        WHERE client_message_id = :clientMessageId
    """)
    suspend fun updateMessageStatus(
        clientMessageId: String,
        status: MessageStatus,
        serverMessageId: String? = null,
        seqNo: Long = 0L
    )

    @Query("""
        UPDATE messages 
        SET delivered_count = MAX(delivered_count, :deliveredCount),
            read_count = MAX(read_count, :readCount),
            recipient_count = MAX(recipient_count, :recipientCount),
            status = CASE 
                WHEN (MAX(recipient_count, :recipientCount) > 0 AND MAX(read_count, :readCount) >= MAX(recipient_count, :recipientCount)) OR (MAX(recipient_count, :recipientCount) == 0 AND MAX(read_count, :readCount) > 0) THEN 'READ'
                WHEN ((MAX(recipient_count, :recipientCount) > 0 AND MAX(delivered_count, :deliveredCount) >= MAX(recipient_count, :recipientCount)) OR (MAX(recipient_count, :recipientCount) == 0 AND MAX(delivered_count, :deliveredCount) > 0)) AND status != 'READ' THEN 'DELIVERED'
                ELSE status 
            END
        WHERE client_message_id = :clientMessageId OR server_message_id = :serverMessageId
    """)
    suspend fun updateMessageAggregateReceipts(
        clientMessageId: String,
        serverMessageId: String,
        deliveredCount: Int,
        readCount: Int,
        recipientCount: Int
    )

    @Query("SELECT * FROM message_receipts WHERE message_id = :messageId")
    fun observeReceiptsForMessage(messageId: String): Flow<List<MessageReceiptEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplaceReceipt(receipt: MessageReceiptEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrReplaceReceipts(receipts: List<MessageReceiptEntity>)

    @Query("SELECT * FROM messages WHERE status IN ('PENDING', 'SENDING', 'WAITING_FOR_NETWORK', 'RETRY_SCHEDULED') ORDER BY created_at ASC")
    suspend fun getPendingMessages(): List<MessageEntity>

    @Query("UPDATE messages SET content = NULL, is_expired = 1 WHERE client_message_id = :clientMessageId OR server_message_id = :serverMessageId")
    suspend fun expireMessageContent(clientMessageId: String, serverMessageId: String)

    @Query("SELECT last_synced_sequence FROM conversation_cursors WHERE group_id = :groupId LIMIT 1")
    suspend fun getLastSyncedSequence(groupId: String): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun updateLastSyncedSequence(cursor: ConversationCursorEntity)
}
