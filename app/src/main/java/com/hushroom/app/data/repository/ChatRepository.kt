package com.hushroom.app.data.repository

import android.content.Context
import android.util.Log
import com.hushroom.app.data.local.AppDatabase
import com.hushroom.app.data.local.SessionManager
import com.hushroom.app.data.local.entity.ConversationCursorEntity
import com.hushroom.app.data.local.entity.MessageEntity
import com.hushroom.app.data.local.entity.MessageReceiptEntity
import com.hushroom.app.data.local.entity.MessageStatus
import com.hushroom.app.data.remote.SocketService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.util.UUID

class ChatRepository(
    context: Context,
    private val socketService: SocketService,
    private val sessionManager: SessionManager
) {
    private val TAG = "ChatRepository"
    private val db = AppDatabase.getInstance(context)
    private val messageDao = db.messageDao()
    private val repositoryScope = CoroutineScope(Dispatchers.IO + SupervisorJob())

    init {
        observeIncomingMessages()
        observeReceiptUpdates()
    }

    fun observeMessagesForGroup(groupId: String): Flow<List<MessageEntity>> {
        return messageDao.observeMessagesForGroup(groupId)
    }

    fun observeReceiptsForMessage(messageId: String): Flow<List<MessageReceiptEntity>> {
        return messageDao.observeReceiptsForMessage(messageId)
    }

    suspend fun sendMessage(
        groupId: String,
        content: String,
        isAnonymous: Boolean = false,
        type: String = "TEXT",
        expireAt: String? = null,
        mediaId: String? = null
    ): MessageEntity {
        val clientMessageId = "msg_${UUID.randomUUID()}"
        val currentUser = sessionManager.currentUser
        val senderName = if (isAnonymous) "Someone" else (currentUser?.name ?: "Me")

        val entity = MessageEntity(
            clientMessageId = clientMessageId,
            serverMessageId = null,
            groupId = groupId,
            senderId = currentUser?.id,
            senderName = senderName,
            senderAvatar = null,
            content = content,
            type = type,
            isAnonymous = isAnonymous,
            isOwn = true,
            status = MessageStatus.PENDING,
            seqNo = 0L,
            createdAt = System.currentTimeMillis(),
            mediaId = mediaId
        )

        // 1. Optimistic local persistence in Room
        messageDao.insertOrReplaceMessage(entity)
        sessionManager.saveLastMessagePreview(groupId, content)

        // 2. Transmit over Socket.IO with native ACK callback
        socketService.sendMessageWithAck(
            clientMessageId = clientMessageId,
            groupId = groupId,
            content = content,
            type = type,
            isAnonymous = isAnonymous,
            expireAt = expireAt,
            mediaId = mediaId
        ) { ackData, error ->
            repositoryScope.launch {
                if (ackData != null) {
                    messageDao.updateMessageStatus(
                        clientMessageId = clientMessageId,
                        status = MessageStatus.SENT,
                        serverMessageId = ackData.serverMessageId,
                        seqNo = ackData.seqNo
                    )
                    Log.d(TAG, "Message $clientMessageId confirmed SENT by server seq ${ackData.seqNo}")
                } else {
                    Log.w(TAG, "Message $clientMessageId send failed: $error")
                    messageDao.updateMessageStatus(
                        clientMessageId = clientMessageId,
                        status = MessageStatus.RETRY_SCHEDULED
                    )
                }
            }
        }

        return entity
    }

    suspend fun retryMessage(clientMessageId: String) {
        val message = messageDao.getMessageByClientId(clientMessageId) ?: return
        if (message.content == null) return

        messageDao.updateMessageStatus(
            clientMessageId = clientMessageId,
            status = MessageStatus.SENDING
        )

        socketService.sendMessageWithAck(
            clientMessageId = clientMessageId,
            groupId = message.groupId,
            content = message.content,
            type = message.type,
            isAnonymous = message.isAnonymous
        ) { ackData, error ->
            repositoryScope.launch {
                if (ackData != null) {
                    messageDao.updateMessageStatus(
                        clientMessageId = clientMessageId,
                        status = MessageStatus.SENT,
                        serverMessageId = ackData.serverMessageId,
                        seqNo = ackData.seqNo
                    )
                } else {
                    messageDao.updateMessageStatus(
                        clientMessageId = clientMessageId,
                        status = MessageStatus.FAILED
                    )
                }
            }
        }
    }

    suspend fun markMessagesAsRead(groupId: String, messageIds: List<String>) {
        if (messageIds.isEmpty()) return
        val currentUserId = sessionManager.currentUser?.id ?: return

        messageIds.forEach { msgId ->
            val receipt = MessageReceiptEntity(
                messageId = msgId,
                userId = currentUserId,
                readAt = System.currentTimeMillis()
            )
            messageDao.insertOrReplaceReceipt(receipt)
        }

        socketService.emitMessageRead(messageIds)
    }

    suspend fun syncConversation(groupId: String) {
        val lastSeq = messageDao.getLastSyncedSequence(groupId) ?: 0L
        socketService.emitSyncConversation(groupId, lastSeq)
    }

    private fun observeIncomingMessages() {
        repositoryScope.launch {
            socketService.rawIncomingMessageFlow.collect { rawJson ->
                handleIncomingRawMessage(rawJson)
            }
        }
    }

    private fun observeReceiptUpdates() {
        repositoryScope.launch {
            socketService.receiptUpdateFlow.collect { updateData ->
                messageDao.updateMessageAggregateReceipts(
                    clientMessageId = updateData.messageId,
                    serverMessageId = updateData.messageId,
                    deliveredCount = updateData.deliveredCount,
                    readCount = updateData.readCount,
                    recipientCount = updateData.recipientCount
                )

                if (updateData.userId.isNotEmpty()) {
                    messageDao.insertOrReplaceReceipt(
                        MessageReceiptEntity(
                            messageId = updateData.messageId,
                            userId = updateData.userId,
                            deliveredAt = updateData.deliveredAt,
                            readAt = updateData.readAt
                        )
                    )
                }
            }
        }
    }

    private suspend fun handleIncomingRawMessage(json: JSONObject) {
        val currentUserId = sessionManager.currentUser?.id
        val serverMsgId = json.optString("id", json.optString("serverMessageId"))
        val clientMsgId = json.optString("clientMessageId", "msg_${UUID.randomUUID()}")
        val groupId = json.optString("groupId")
        val content = json.optString("content")
        val type = json.optString("type", "TEXT")
        val isAnonymous = json.optBoolean("isAnonymous", false)
        val seqNo = json.optLong("seqNo", 0L)

        var senderId: String? = null
        var senderName = if (isAnonymous) "Someone" else "User"
        var senderAvatar: String? = null

        val senderObj = json.optJSONObject("sender")
        if (senderObj != null) {
            senderId = if (senderObj.has("id")) senderObj.optString("id") else null
            senderName = if (isAnonymous) "Someone" else senderObj.optString("name", "User")
            senderAvatar = if (senderObj.has("avatar")) senderObj.optString("avatar") else null
        }

        val isOwn = (senderId != null && senderId == currentUserId) || json.optBoolean("isOwn", false)

        val entity = MessageEntity(
            clientMessageId = clientMsgId,
            serverMessageId = serverMsgId,
            groupId = groupId,
            senderId = senderId,
            senderName = senderName,
            senderAvatar = senderAvatar,
            content = content,
            type = type,
            isAnonymous = isAnonymous,
            isOwn = isOwn,
            status = if (isOwn) MessageStatus.SENT else MessageStatus.DELIVERED,
            seqNo = seqNo,
            createdAt = System.currentTimeMillis()
        )

        // 1. Commit to local Room DB
        messageDao.insertOrReplaceMessage(entity)

        // 2. Update sequence cursor
        if (groupId.isNotEmpty() && seqNo > 0) {
            val currentSeq = messageDao.getLastSyncedSequence(groupId) ?: 0L
            if (seqNo > currentSeq) {
                messageDao.updateLastSyncedSequence(ConversationCursorEntity(groupId, seqNo))
            }
        }

        // 3. Emit recipient delivery ACK to backend if incoming message from someone else
        if (!isOwn && serverMsgId.isNotEmpty()) {
            socketService.emitMessageDelivered(serverMsgId)
        }
    }
}
