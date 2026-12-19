package com.hushroom.app.data.remote

import android.util.Log
import com.google.gson.Gson
import com.hushroom.app.data.local.SessionManager
import com.hushroom.app.data.model.ChatMessage
import com.hushroom.app.data.model.GroupChat
import com.hushroom.app.data.model.MessageSender
import com.hushroom.app.data.model.ServerMessage
import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

class SocketService(
    private val sessionManager: SessionManager
) {
    private val TAG = "SocketService"
    private val gson = Gson()
    private var socket: Socket? = null

    private val _isConnected = MutableStateFlow(false)
    val isConnected: StateFlow<Boolean> = _isConnected.asStateFlow()

    private val _messages = MutableStateFlow<List<ChatMessage>>(emptyList())
    val messages: StateFlow<List<ChatMessage>> = _messages.asStateFlow()

    private val _liveCounts = MutableStateFlow<Map<String, Int>>(emptyMap())
    val liveCounts: StateFlow<Map<String, Int>> = _liveCounts.asStateFlow()

    private val _onlineUserIds = MutableStateFlow<Set<String>>(emptySet())
    val onlineUserIds: StateFlow<Set<String>> = _onlineUserIds.asStateFlow()

    // Call Signaling Flows
    private val _incomingCallFlow = MutableSharedFlow<IncomingCallData>(extraBufferCapacity = 10)
    val incomingCallFlow: SharedFlow<IncomingCallData> = _incomingCallFlow.asSharedFlow()

    private val _callAcceptedFlow = MutableSharedFlow<CallAcceptedData>(extraBufferCapacity = 10)
    val callAcceptedFlow: SharedFlow<CallAcceptedData> = _callAcceptedFlow.asSharedFlow()

    private val _callEndedFlow = MutableSharedFlow<CallEndedData>(extraBufferCapacity = 10)
    val callEndedFlow: SharedFlow<CallEndedData> = _callEndedFlow.asSharedFlow()

    private val _participantStatusFlow = MutableSharedFlow<ParticipantStatusData>(extraBufferCapacity = 32)
    val participantStatusFlow: SharedFlow<ParticipantStatusData> = _participantStatusFlow.asSharedFlow()

    private val _callRingingFlow = MutableSharedFlow<CallRingingData>(extraBufferCapacity = 10)
    val callRingingFlow: SharedFlow<CallRingingData> = _callRingingFlow.asSharedFlow()

    private val _callDeliveredFlow = MutableSharedFlow<CallDeliveredData>(extraBufferCapacity = 10)
    val callDeliveredFlow: SharedFlow<CallDeliveredData> = _callDeliveredFlow.asSharedFlow()

    private val _audioChunkFlow = MutableSharedFlow<Pair<String, ByteArray>>(
        extraBufferCapacity = 256,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val audioChunkFlow: SharedFlow<Pair<String, ByteArray>> = _audioChunkFlow.asSharedFlow()

    // Message Receipt & Sync Flows
    private val _receiptUpdateFlow = MutableSharedFlow<MessageReceiptUpdateData>(extraBufferCapacity = 64)
    val receiptUpdateFlow: SharedFlow<MessageReceiptUpdateData> = _receiptUpdateFlow.asSharedFlow()

    private val _serverAckFlow = MutableSharedFlow<ServerAckData>(extraBufferCapacity = 64)
    val serverAckFlow: SharedFlow<ServerAckData> = _serverAckFlow.asSharedFlow()

    private val _rawIncomingMessageFlow = MutableSharedFlow<JSONObject>(extraBufferCapacity = 64)
    val rawIncomingMessageFlow: SharedFlow<JSONObject> = _rawIncomingMessageFlow.asSharedFlow()

    private val _groupActivatedFlow = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val groupActivatedFlow: SharedFlow<String> = _groupActivatedFlow.asSharedFlow()

    private var currentGroupId: String? = null
    private val serviceScope = CoroutineScope(Dispatchers.Main + Job())
    private var tickerJob: Job? = null

    init {
        startEphemeralTicker()
    }

    fun connect() {
        if (socket?.connected() == true) return

        val token = sessionManager.token ?: ""
        val baseUrl = sessionManager.baseUrl.trimEnd('/')

        try {
            val options = IO.Options.builder()
                .setPath("/chat")
                .setAuth(mapOf("token" to token))
                .setQuery("token=$token")
                .setExtraHeaders(mapOf("Authorization" to listOf("Bearer $token")))
                .setReconnection(true)
                .setReconnectionAttempts(10)
                .setReconnectionDelay(1500)
                .setTimeout(10000)
                .build()

            socket = IO.socket(baseUrl, options).apply {
                on(Socket.EVENT_CONNECT) {
                    Log.d(TAG, "[Socket.IO] Connected to $baseUrl/chat")
                    _isConnected.value = true
                    currentGroupId?.let { joinGroup(it) }
                    requestPresence()
                }

                on(Socket.EVENT_DISCONNECT) {
                    Log.d(TAG, "[Socket.IO] Disconnected")
                    _isConnected.value = false
                }

                on(Socket.EVENT_CONNECT_ERROR) { args ->
                    val error = args.firstOrNull()
                    Log.w(TAG, "[Socket.IO] Connection error: $error")
                    _isConnected.value = false
                }

                on("SYNC_MESSAGES") { args ->
                    val raw = args.firstOrNull() ?: return@on
                    handleSyncMessages(raw)
                }

                on("NEW_MESSAGE") { args ->
                    val raw = args.firstOrNull() ?: return@on
                    if (raw is JSONObject) {
                        _rawIncomingMessageFlow.tryEmit(raw)
                    }
                    handleNewMessage(raw)
                }

                on("MESSAGE_RECEIPT_UPDATE") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    handleReceiptUpdate(raw)
                }
                on("MESSAGE_READ") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    handleReceiptUpdate(raw)
                }
                on("MESSAGE_DELIVERED") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    handleReceiptUpdate(raw)
                }
                on("RECEIPT_UPDATE") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    handleReceiptUpdate(raw)
                }

                on("GROUP_ACTIVATED") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    val groupId = raw.optString("groupId")
                    val groupObj = raw.optJSONObject("group")
                    if (groupObj != null) {
                        val pairKey = if (groupObj.has("pairKey") && !groupObj.isNull("pairKey")) groupObj.optString("pairKey") else null
                        if (pairKey.isNullOrEmpty() || pairKey == "null") {
                            val title = if (groupObj.has("title") && !groupObj.isNull("title")) groupObj.optString("title") else "Group"
                            val groupChat = GroupChat(
                                id = groupId,
                                title = if (title.isNullOrEmpty() || title == "null") "Group" else title,
                                lastInteractionTime = System.currentTimeMillis()
                            )
                            sessionManager.saveGroupChat(groupChat)
                            Log.d(TAG, "[Socket.IO] Pushed new group directly via WebSocket: $groupId ($title)")
                        }
                    }
                    if (groupId.isNotEmpty()) {
                        _groupActivatedFlow.tryEmit(groupId)
                    }
                }

                on("MESSAGE_BLUR") { args ->
                    val raw = args.firstOrNull() ?: return@on
                    handleMessageBlur(raw)
                }

                on("MESSAGE_DELETE") { args ->
                    val raw = args.firstOrNull() ?: return@on
                    handleMessageDelete(raw)
                }

                on("MEDIA_PROCESSED") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    val mediaId = raw.optString("mediaId")
                    val widthPx = raw.optInt("widthPx", 0)
                    val heightPx = raw.optInt("heightPx", 0)
                    if (mediaId.isNotEmpty()) {
                        serviceScope.launch {
                            _messages.value = _messages.value.map { msg ->
                                if (msg.mediaId == mediaId) {
                                    msg.copy(
                                        mediaWidthPx = if (widthPx > 0) widthPx else msg.mediaWidthPx,
                                        mediaHeightPx = if (heightPx > 0) heightPx else msg.mediaHeightPx
                                    )
                                } else msg
                            }
                        }
                    }
                }

                on("GROUP_LIVE_COUNT") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    val groupId = raw.optString("groupId")
                    val count = raw.optInt("count", 0)
                    if (groupId.isNotEmpty()) {
                        _liveCounts.value = _liveCounts.value + (groupId to count)
                    }
                }

                on("SYNC_USER_PRESENCE") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    val userIdsJson = raw.optJSONArray("userIds")
                    if (userIdsJson != null) {
                        val ids = mutableSetOf<String>()
                        for (i in 0 until userIdsJson.length()) {
                            ids.add(userIdsJson.getString(i))
                        }
                        _onlineUserIds.value = ids
                    }
                }

                on("USER_ONLINE") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    val uid = raw.optString("userId")
                    if (uid.isNotEmpty()) {
                        _onlineUserIds.value = _onlineUserIds.value + uid
                    }
                }

                on("USER_OFFLINE") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    val uid = raw.optString("userId")
                    if (uid.isNotEmpty()) {
                        _onlineUserIds.value = _onlineUserIds.value - uid
                    }
                }

                on("INCOMING_CALL") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    val callId = raw.optString("callId")
                    val callerId = raw.optString("callerId")
                    val callerName = raw.optString("callerName")
                    val targetId = raw.optString("targetId")
                    val isGroup = raw.optBoolean("isGroup", false)
                    val title = raw.optString("title", "Audio Call")
                    if (callId.isNotEmpty() && callerId != sessionManager.currentUser?.id) {
                        _incomingCallFlow.tryEmit(IncomingCallData(callId, callerId, callerName, targetId, isGroup, title))
                    }
                }

                on("CALL_INCOMING") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    val callId = raw.optString("sessionId", raw.optString("callId"))
                    val callerId = raw.optString("callerId")
                    val callerName = raw.optString("callerName", "Friend")
                    val targetId = raw.optString("momentId", raw.optString("targetId"))
                    val isGroup = raw.optBoolean("isGroup", false)
                    val title = raw.optString("title", callerName)
                    if (callId.isNotEmpty() && callerId != sessionManager.currentUser?.id) {
                        _incomingCallFlow.tryEmit(IncomingCallData(callId, callerId, callerName, targetId, isGroup, title))
                    }
                }

                on("CALL_INITIATED") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    val callId = raw.optString("callId")
                    val callerId = raw.optString("callerId")
                    val callerName = raw.optString("callerName")
                    val targetId = raw.optString("targetId")
                    val isGroup = raw.optBoolean("isGroup", false)
                    val title = raw.optString("title", "Audio Call")
                    if (callId.isNotEmpty() && callerId != sessionManager.currentUser?.id) {
                        _incomingCallFlow.tryEmit(IncomingCallData(callId, callerId, callerName, targetId, isGroup, title))
                    }
                }

                on("CALL_ACCEPTED") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    val callId = raw.optString("callId")
                    val userId = raw.optString("userId")
                    val userName = raw.optString("userName", "Participant")
                    if (callId.isNotEmpty()) {
                        _callAcceptedFlow.tryEmit(CallAcceptedData(callId, userId, userName))
                    }
                }

                on("CALL_REJECTED") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    val callId = raw.optString("callId")
                    val userId = raw.optString("userId")
                    if (callId.isNotEmpty()) {
                        _callEndedFlow.tryEmit(CallEndedData(callId, userId))
                    }
                }

                on("CALL_ENDED") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    val callId = raw.optString("callId")
                    val userId = raw.optString("userId")
                    if (callId.isNotEmpty()) {
                        _callEndedFlow.tryEmit(CallEndedData(callId, userId))
                    }
                }

                on("CALL_DELIVERED") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    val callId = raw.optString("callId")
                    val userId = raw.optString("userId")
                    if (callId.isNotEmpty()) {
                        _callDeliveredFlow.tryEmit(CallDeliveredData(callId, userId))
                    }
                }

                on("CALL_RINGING") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    val callId = raw.optString("callId")
                    val userId = raw.optString("userId")
                    if (callId.isNotEmpty()) {
                        _callRingingFlow.tryEmit(CallRingingData(callId, userId))
                    }
                }

                on("PARTICIPANT_STATUS_UPDATE") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    val callId = raw.optString("callId")
                    val userId = raw.optString("userId")
                    val status = raw.optString("status")
                    val seq = raw.optLong("seq", 0L)
                    val eventId = raw.optString("eventId", "")
                    if (callId.isNotEmpty() && userId.isNotEmpty()) {
                        _participantStatusFlow.tryEmit(ParticipantStatusData(callId, userId, status, seq, eventId))
                    }
                }

                on("AUDIO_CHUNK") { args ->
                    val raw = args.firstOrNull() as? JSONObject ?: return@on
                    val senderId = raw.optString("senderId")
                    val dataBase64 = raw.optString("data")
                    val myUserId = sessionManager.currentUser?.id ?: ""
                    if (senderId.isNotEmpty() && !senderId.equals(myUserId, ignoreCase = true) && dataBase64.isNotEmpty()) {
                        try {
                            val pcmBytes = android.util.Base64.decode(dataBase64, android.util.Base64.NO_WRAP)
                            _audioChunkFlow.tryEmit(Pair(senderId, pcmBytes))
                        } catch (e: Exception) {
                            Log.e(TAG, "Error decoding audio chunk", e)
                        }
                    }
                }

                connect()
            }
        } catch (e: Exception) {
            Log.e(TAG, "[Socket.IO] Init error: ${e.message}", e)
        }
    }

    fun joinGroup(groupId: String) {
        currentGroupId = groupId
        _messages.value = emptyList()

        if (socket?.connected() == true) {
            val payload = JSONObject().apply {
                put("groupId", groupId)
            }
            socket?.emit("JOIN_GROUP", payload)
            Log.d(TAG, "JOIN_GROUP emitted for $groupId")
        } else {
            // Offline/local preview: load welcome message
            val welcomeMsg = ChatMessage(
                id = "welcome_${UUID.randomUUID()}",
                groupId = groupId,
                content = "Connected to ephemeral room. Messages will blur in 30s and delete in 50s.",
                senderName = "Hushroom System",
                senderId = null,
                isOwn = false,
                isAnonymous = false,
                createdAt = formatCurrentTime(),
                remainingSeconds = 50
            )
            _messages.value = listOf(welcomeMsg)
        }
    }

    fun leaveCurrentGroup() {
        currentGroupId = null
        _messages.value = emptyList()
    }

    fun sendMessage(
        content: String,
        isAnonymous: Boolean = false,
        type: String = "TEXT",
        mediaId: String? = null
    ) {
        val groupId = currentGroupId ?: return
        val currentUserId = sessionManager.currentUser?.id
        val senderName = if (isAnonymous) "Someone" else (sessionManager.currentUser?.name ?: "Me")

        val tempId = "msg_${UUID.randomUUID()}"
        val localMessage = ChatMessage(
            id = tempId,
            groupId = groupId,
            content = content,
            senderName = senderName,
            senderId = currentUserId,
            isOwn = true,
            isAnonymous = isAnonymous,
            createdAt = formatCurrentTime(),
            expireAt = null,
            remainingSeconds = 50,
            type = type,
            mediaId = mediaId
        )

        // Optimistically show message immediately in UI
        _messages.value = _messages.value + localMessage
        sessionManager.saveLastMessagePreview(groupId, content)

        if (socket?.connected() == true) {
            val payload = JSONObject().apply {
                put("groupId", groupId)
                put("content", content)
                put("type", type)
                put("isAnonymous", isAnonymous)
                if (!mediaId.isNullOrEmpty()) put("mediaId", mediaId)
            }
            socket?.emit("SEND_MESSAGE", payload)
            Log.d(TAG, "SEND_MESSAGE emitted: $payload")
        }
    }

    fun sendMessageWithAck(
        clientMessageId: String,
        groupId: String,
        content: String,
        type: String = "TEXT",
        isAnonymous: Boolean = false,
        expireAt: String? = null,
        mediaId: String? = null,
        onAck: (ServerAckData?, String?) -> Unit
    ) {
        if (socket?.connected() != true) {
            onAck(null, "Socket disconnected")
            return
        }

        val payload = JSONObject().apply {
            put("clientMessageId", clientMessageId)
            put("groupId", groupId)
            put("content", content)
            put("type", type)
            put("isAnonymous", isAnonymous)
            if (!expireAt.isNullOrEmpty()) put("expireAt", expireAt)
            if (!mediaId.isNullOrEmpty()) put("mediaId", mediaId)
        }

        socket?.emit("SEND_MESSAGE", payload, io.socket.client.Ack { args ->
            val response = args.firstOrNull() as? JSONObject
            if (response != null) {
                val serverMsgId = response.optString("serverMessageId", response.optString("id"))
                val seqNo = response.optLong("seqNo", response.optLong("seq_no", 0L))
                val status = response.optString("status", "SENT")
                val ackData = ServerAckData(
                    clientMessageId = clientMessageId,
                    serverMessageId = serverMsgId,
                    seqNo = seqNo,
                    status = status
                )
                _serverAckFlow.tryEmit(ackData)
                onAck(ackData, null)
            } else {
                onAck(null, "Invalid ACK response")
            }
        })
    }

    fun emitMessageDelivered(messageId: String) {
        if (socket?.connected() == true && messageId.isNotEmpty()) {
            val payload = JSONObject().apply {
                put("messageId", messageId)
            }
            socket?.emit("MESSAGE_DELIVERED", payload)
            Log.d(TAG, "MESSAGE_DELIVERED emitted for $messageId")
        }
    }

    fun emitMessageRead(messageIds: List<String>) {
        if (socket?.connected() == true && messageIds.isNotEmpty()) {
            val payload = JSONObject().apply {
                val array = JSONArray()
                messageIds.forEach { array.put(it) }
                put("messageIds", array)
            }
            socket?.emit("MESSAGE_READ", payload)
            Log.d(TAG, "MESSAGE_READ emitted for ${messageIds.size} messages")
        }
    }

    fun emitSyncConversation(groupId: String, afterSeqNo: Long) {
        if (socket?.connected() == true && groupId.isNotEmpty()) {
            val payload = JSONObject().apply {
                put("groupId", groupId)
                put("afterSeqNo", afterSeqNo)
            }
            socket?.emit("SYNC_CONVERSATION", payload)
            Log.d(TAG, "SYNC_CONVERSATION emitted for $groupId after seq $afterSeqNo")
        }
    }

    fun markRead(seqNo: Long) {
        val groupId = currentGroupId ?: return
        if (socket?.connected() == true) {
            val payload = JSONObject().apply {
                put("groupId", groupId)
                put("seqNo", seqNo)
            }
            socket?.emit("MARK_READ", payload)
        }
    }

    fun requestPresence() {
        if (socket?.connected() == true) {
            socket?.emit("REQUEST_LIVE_COUNTS")
            socket?.emit("REQUEST_USER_PRESENCE")
        }
    }

    private fun isForCurrentGroup(msgGroupId: String): Boolean {
        val activeGroup = currentGroupId ?: return false
        if (msgGroupId.isEmpty()) return false
        if (msgGroupId.equals(activeGroup, ignoreCase = true)) return true
        val mapped = sessionManager.getMappedKey(activeGroup)
        if (!mapped.isNullOrEmpty() && msgGroupId.equals(mapped, ignoreCase = true)) return true
        return false
    }

    private fun handleSyncMessages(raw: Any) {
        val currentUserId = sessionManager.currentUser?.id
        val parsedList = mutableListOf<ChatMessage>()

        try {
            val jsonArray = when (raw) {
                is JSONArray -> raw
                is String -> JSONArray(raw)
                else -> return
            }

            for (i in 0 until jsonArray.length()) {
                val item = jsonArray.getJSONObject(i)
                val msg = parseServerMessage(item, currentUserId)
                if (isForCurrentGroup(msg.groupId) || currentGroupId.isNullOrEmpty()) {
                    parsedList.add(msg)
                }

                if (!msg.isOwn && msg.id.isNotEmpty() && !msg.id.startsWith("msg_")) {
                    emitMessageDelivered(msg.id)
                }
            }

            serviceScope.launch {
                _messages.value = parsedList
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse SYNC_MESSAGES", e)
        }
    }

    private fun handleNewMessage(raw: Any) {
        val currentUserId = sessionManager.currentUser?.id
        try {
            val json = when (raw) {
                is JSONObject -> raw
                is String -> JSONObject(raw)
                else -> return
            }

            val msg = parseServerMessage(json, currentUserId)
            if (msg.groupId.isNotEmpty()) {
                sessionManager.saveLastMessagePreview(msg.groupId, msg.content)
            }
            if (!msg.isOwn) {
                msg.senderId?.let { sessionManager.saveLastMessagePreview(it, msg.content) }
                if (msg.id.isNotEmpty() && !msg.id.startsWith("msg_")) {
                    emitMessageDelivered(msg.id)
                }
            }

            if (isForCurrentGroup(msg.groupId)) {
                serviceScope.launch {
                    // If message already exists (from optimistic send), replace it with confirmed one; otherwise append
                    val existing = _messages.value.toMutableList()
                    val idx = existing.indexOfFirst { oldMsg ->
                        oldMsg.id == msg.id ||
                        (!msg.mediaId.isNullOrEmpty() && oldMsg.mediaId == msg.mediaId) ||
                        (msg.mediaId.isNullOrEmpty() && oldMsg.mediaId.isNullOrEmpty() && oldMsg.isOwn && oldMsg.content == msg.content && oldMsg.id.startsWith("msg_"))
                    }
                    if (idx >= 0) {
                        val old = existing[idx]
                        val higherStatus = when {
                            old.status == com.hushroom.app.data.local.entity.MessageStatus.READ || msg.status == com.hushroom.app.data.local.entity.MessageStatus.READ -> com.hushroom.app.data.local.entity.MessageStatus.READ
                            old.status == com.hushroom.app.data.local.entity.MessageStatus.DELIVERED || msg.status == com.hushroom.app.data.local.entity.MessageStatus.DELIVERED -> com.hushroom.app.data.local.entity.MessageStatus.DELIVERED
                            else -> msg.status
                        }
                        existing[idx] = msg.copy(
                            status = higherStatus,
                            deliveredCount = maxOf(old.deliveredCount, msg.deliveredCount),
                            readCount = maxOf(old.readCount, msg.readCount),
                            recipientCount = maxOf(old.recipientCount, msg.recipientCount)
                        )
                    } else {
                        existing.add(msg)
                    }
                    _messages.value = existing
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse NEW_MESSAGE", e)
        }
    }

    private fun handleReceiptUpdate(raw: JSONObject) {
        val msgId = raw.optString("messageId", raw.optString("message_id", raw.optString("id", "")))
        val clientMsgId = raw.optString("clientMessageId", raw.optString("client_message_id", ""))
        val targetId = if (msgId.isNotEmpty()) msgId else clientMsgId

        val userId = raw.optString("userId", raw.optString("user_id", ""))
        val deliveredAt = if (raw.has("deliveredAt") && !raw.isNull("deliveredAt")) raw.optLong("deliveredAt")
        else if (raw.has("delivered_at") && !raw.isNull("delivered_at")) raw.optLong("delivered_at") else null
        val readAt = if (raw.has("readAt") && !raw.isNull("readAt")) raw.optLong("readAt")
        else if (raw.has("read_at") && !raw.isNull("read_at")) raw.optLong("read_at") else null

        val deliveredCount = raw.optInt("deliveredCount", raw.optInt("delivered_count", 0))
        val readCount = raw.optInt("readCount", raw.optInt("read_count", 0))
        val recipientCount = raw.optInt("recipientCount", raw.optInt("recipient_count", 0))
        val statusStr = raw.optString("status", "")

        if (targetId.isNotEmpty()) {
            _receiptUpdateFlow.tryEmit(
                MessageReceiptUpdateData(
                    messageId = targetId,
                    userId = userId,
                    deliveredAt = deliveredAt,
                    readAt = readAt,
                    deliveredCount = deliveredCount,
                    readCount = readCount,
                    recipientCount = recipientCount
                )
            )
            serviceScope.launch {
                _messages.value = _messages.value.map { msg ->
                    val matches = msg.id == targetId ||
                            (clientMsgId.isNotEmpty() && msg.id == clientMsgId) ||
                            (msg.isOwn && msg.id.startsWith("msg_") && (targetId.isNotEmpty() || clientMsgId.isNotEmpty()))

                    if (matches) {
                        val updatedDelivered = maxOf(msg.deliveredCount, deliveredCount)
                        val updatedRead = maxOf(msg.readCount, readCount)
                        val updatedRecipient = maxOf(msg.recipientCount, recipientCount)
                        val calculatedStatus = when {
                            msg.status == com.hushroom.app.data.local.entity.MessageStatus.READ -> com.hushroom.app.data.local.entity.MessageStatus.READ
                            statusStr == "READ" -> com.hushroom.app.data.local.entity.MessageStatus.READ
                            (updatedRecipient > 0 && updatedRead >= updatedRecipient) || (updatedRecipient == 0 && (updatedRead > 0 || readAt != null)) -> com.hushroom.app.data.local.entity.MessageStatus.READ
                            msg.status == com.hushroom.app.data.local.entity.MessageStatus.DELIVERED -> if ((updatedRecipient > 0 && updatedRead >= updatedRecipient) || (updatedRecipient == 0 && updatedRead > 0)) com.hushroom.app.data.local.entity.MessageStatus.READ else com.hushroom.app.data.local.entity.MessageStatus.DELIVERED
                            statusStr == "DELIVERED" -> com.hushroom.app.data.local.entity.MessageStatus.DELIVERED
                            (updatedRecipient > 0 && updatedDelivered >= updatedRecipient) || (updatedRecipient == 0 && (updatedDelivered > 0 || deliveredAt != null)) -> com.hushroom.app.data.local.entity.MessageStatus.DELIVERED
                            else -> msg.status
                        }
                        msg.copy(
                            id = if (msg.id.startsWith("msg_") && targetId.isNotEmpty()) targetId else msg.id,
                            status = calculatedStatus,
                            deliveredCount = updatedDelivered,
                            readCount = updatedRead,
                            recipientCount = updatedRecipient
                        )
                    } else msg
                }
            }
        }
    }

    private fun handleMessageBlur(raw: Any) {
        try {
            val json = when (raw) {
                is JSONObject -> raw
                is String -> JSONObject(raw)
                else -> return
            }
            val id = json.optString("id")
            if (id.isNotEmpty()) {
                serviceScope.launch {
                    _messages.value = _messages.value.map {
                        if (it.id == id) it.copy(isBlurred = true) else it
                    }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "handleMessageBlur error", e)
        }
    }

    private fun handleMessageDelete(raw: Any) {
        try {
            val json = when (raw) {
                is JSONObject -> raw
                is String -> JSONObject(raw)
                else -> return
            }
            val id = json.optString("id")
            if (id.isNotEmpty()) {
                serviceScope.launch {
                    // Mark as deleted for exit animation, then filter out
                    _messages.value = _messages.value.map {
                        if (it.id == id) it.copy(isDeleted = true) else it
                    }
                    delay(700)
                    _messages.value = _messages.value.filter { it.id != id }
                }
            }
        } catch (e: Exception) {
            Log.e(TAG, "handleMessageDelete error", e)
        }
    }

    private fun parseIsoToEpochMilli(isoString: String?): Long? {
        if (isoString.isNullOrEmpty()) return null
        return try {
            java.time.Instant.parse(isoString).toEpochMilli()
        } catch (_: Exception) {
            try {
                val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS'Z'", Locale.US).apply {
                    timeZone = java.util.TimeZone.getTimeZone("UTC")
                }
                format.parse(isoString)?.time
            } catch (_: Exception) {
                try {
                    val format = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US).apply {
                        timeZone = java.util.TimeZone.getTimeZone("UTC")
                    }
                    format.parse(isoString)?.time
                } catch (_: Exception) {
                    null
                }
            }
        }
    }

    private fun parseServerMessage(json: JSONObject, currentUserId: String?): ChatMessage {
        val id = json.optString("id")
        val groupId = json.optString("groupId")
        val content = json.optString("content")
        val createdAt = if (json.has("createdAt") && !json.isNull("createdAt")) json.optString("createdAt") else null
        val expireAt = if (json.has("expireAt") && !json.isNull("expireAt")) json.optString("expireAt") else null
        val isAnonymous = json.optBoolean("isAnonymous", false)
        val seqNo = json.optLong("seqNo", 0)
        val type = json.optString("type", "TEXT")

        var isOwn = json.optBoolean("isOwn", false)
        var senderName = if (isAnonymous) "Someone" else "User"
        var senderId: String? = null

        val senderObj = json.optJSONObject("sender")
        if (senderObj != null) {
            senderId = senderObj.optString("id", null)
            senderName = if (isAnonymous) "Someone" else senderObj.optString("name", "User")
            if (senderId != null && senderId == currentUserId) {
                isOwn = true
            }
        }

        val createdTimeMs = parseIsoToEpochMilli(createdAt) ?: System.currentTimeMillis()
        val expireTimeMs = parseIsoToEpochMilli(expireAt)

        var remaining = 50
        var totalLifetime = 50

        if (expireTimeMs != null) {
            val diffSec = ((expireTimeMs - System.currentTimeMillis()) / 1000).toInt()
            remaining = diffSec.coerceAtLeast(0)

            val totalSec = ((expireTimeMs - createdTimeMs) / 1000).toInt()
            if (totalSec > 0) {
                totalLifetime = totalSec
            } else if (remaining > 50) {
                totalLifetime = remaining
            }
        }

        val isBlurred = remaining <= 20

        val statusStr = json.optString("status", "")
        val deliveredCount = json.optInt("deliveredCount", json.optInt("delivered_count", 0))
        val readCount = json.optInt("readCount", json.optInt("read_count", 0))
        val recipientCount = json.optInt("recipientCount", json.optInt("recipient_count", 0))

        val status = when {
            statusStr == "READ" || (recipientCount > 0 && readCount >= recipientCount) || (recipientCount == 0 && readCount > 0) -> com.hushroom.app.data.local.entity.MessageStatus.READ
            statusStr == "DELIVERED" || (recipientCount > 0 && deliveredCount >= recipientCount) || (recipientCount == 0 && deliveredCount > 0) -> com.hushroom.app.data.local.entity.MessageStatus.DELIVERED
            statusStr == "FAILED" -> com.hushroom.app.data.local.entity.MessageStatus.FAILED
            statusStr == "SENDING" || statusStr == "PENDING" -> com.hushroom.app.data.local.entity.MessageStatus.SENDING
            else -> com.hushroom.app.data.local.entity.MessageStatus.SENT
        }

        var mediaId: String? = null
        var mediaWidthPx = 0
        var mediaHeightPx = 0
        var mediaDurationSeconds = 0.0

        val mediaObj = json.optJSONObject("mediaMeta")
        if (mediaObj != null) {
            mediaId = if (mediaObj.has("mediaId")) mediaObj.optString("mediaId") else null
            mediaWidthPx = mediaObj.optInt("widthPx", 0)
            mediaHeightPx = mediaObj.optInt("heightPx", 0)
            mediaDurationSeconds = mediaObj.optDouble("durationSeconds", 0.0)
        }

        return ChatMessage(
            id = id,
            groupId = groupId,
            content = content,
            senderName = senderName,
            senderId = senderId,
            isOwn = isOwn,
            isAnonymous = isAnonymous,
            createdAt = createdAt,
            expireAt = expireAt,
            isBlurred = isBlurred,
            isDeleted = remaining <= 0,
            type = type,
            seqNo = seqNo,
            remainingSeconds = remaining,
            totalLifetimeSeconds = totalLifetime,
            status = status,
            deliveredCount = deliveredCount,
            readCount = readCount,
            recipientCount = recipientCount,
            mediaId = mediaId,
            mediaWidthPx = mediaWidthPx,
            mediaHeightPx = mediaHeightPx,
            mediaDurationSeconds = mediaDurationSeconds
        )
    }

    /**
     * Ticker job that updates the remaining seconds and blur/delete state on every active message.
     */
    private fun startEphemeralTicker() {
        tickerJob?.cancel()
        tickerJob = serviceScope.launch {
            while (isActive) {
                delay(1000)
                if (_messages.value.isNotEmpty()) {
                    val updated = _messages.value.mapNotNull { msg ->
                        val expireTimeMs = parseIsoToEpochMilli(msg.expireAt)
                        val newRemaining = if (expireTimeMs != null) {
                            ((expireTimeMs - System.currentTimeMillis()) / 1000).toInt()
                        } else {
                            msg.remainingSeconds - 1
                        }

                        if (newRemaining <= 0) {
                            null // Expired & deleted!
                        } else {
                            val blurred = msg.isBlurred || (newRemaining <= 20)
                            msg.copy(
                                remainingSeconds = newRemaining,
                                isBlurred = blurred
                            )
                        }
                    }
                    _messages.value = updated
                }
            }
        }
    }

    fun disconnect() {
        tickerJob?.cancel()
        socket?.disconnect()
        socket?.off()
        socket = null
        _isConnected.value = false
    }

    private fun formatCurrentTime(): String {
        return SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date())
    }

    // Call signaling methods
    fun emitCallInitiated(callId: String, targetId: String, isGroup: Boolean, title: String) {
        val currentUser = sessionManager.currentUser
        val payload = JSONObject().apply {
            put("callId", callId)
            put("targetId", targetId)
            put("callerId", currentUser?.id ?: "")
            put("callerName", currentUser?.name ?: currentUser?.username ?: "Friend")
            put("isGroup", isGroup)
            put("title", title)
        }
        socket?.emit("INITIATE_CALL", payload)
        socket?.emit("CALL_INITIATED", payload)
        Log.d(TAG, "INITIATE_CALL emitted: $payload")
    }

    fun emitCallAccepted(callId: String, targetId: String, callerId: String) {
        val currentUser = sessionManager.currentUser
        val payload = JSONObject().apply {
            put("callId", callId)
            put("targetId", targetId)
            put("callerId", callerId)
            put("userId", currentUser?.id ?: "")
            put("userName", currentUser?.name ?: currentUser?.username ?: "Participant")
        }
        socket?.emit("ACCEPT_CALL", payload)
        socket?.emit("CALL_ACCEPTED", payload)
        Log.d(TAG, "ACCEPT_CALL emitted: $payload")
    }

    fun emitCallRejected(callId: String, targetId: String, callerId: String) {
        val currentUser = sessionManager.currentUser
        val payload = JSONObject().apply {
            put("callId", callId)
            put("targetId", targetId)
            put("callerId", callerId)
            put("userId", currentUser?.id ?: "")
        }
        socket?.emit("REJECT_CALL", payload)
        socket?.emit("CALL_REJECTED", payload)
    }

    fun emitCallEnded(callId: String, targetId: String, callerId: String) {
        val currentUser = sessionManager.currentUser
        val payload = JSONObject().apply {
            put("callId", callId)
            put("targetId", targetId)
            put("callerId", callerId)
            put("userId", currentUser?.id ?: "")
        }
        socket?.emit("END_CALL", payload)
        socket?.emit("CALL_ENDED", payload)
    }

    fun emitCallDelivered(callId: String, callerId: String) {
        val currentUser = sessionManager.currentUser
        val payload = JSONObject().apply {
            put("callId", callId)
            put("callerId", callerId)
            put("userId", currentUser?.id ?: "")
            put("eventId", UUID.randomUUID().toString())
            put("timestamp", System.currentTimeMillis())
        }
        socket?.emit("CALL_DELIVERED", payload)
    }

    fun emitCallRinging(callId: String, callerId: String) {
        val currentUser = sessionManager.currentUser
        val payload = JSONObject().apply {
            put("callId", callId)
            put("callerId", callerId)
            put("userId", currentUser?.id ?: "")
            put("eventId", UUID.randomUUID().toString())
            put("timestamp", System.currentTimeMillis())
        }
        socket?.emit("CALL_RINGING", payload)
    }

    fun emitParticipantStatus(callId: String, status: String) {
        val currentUser = sessionManager.currentUser
        val payload = JSONObject().apply {
            put("callId", callId)
            put("userId", currentUser?.id ?: "")
            put("status", status)
            put("eventId", UUID.randomUUID().toString())
            put("timestamp", System.currentTimeMillis())
        }
        socket?.emit("PARTICIPANT_STATUS_UPDATE", payload)
    }

    fun emitCallSyncState(callId: String, lastSeq: Long) {
        val payload = JSONObject().apply {
            put("callId", callId)
            put("lastReceivedSeq", lastSeq)
        }
        socket?.emit("CALL_SYNC_STATE", payload)
    }

    fun emitAudioChunk(callId: String, targetId: String, callerId: String, pcmBytes: ByteArray) {
        val currentUser = sessionManager.currentUser
        val base64 = android.util.Base64.encodeToString(pcmBytes, android.util.Base64.NO_WRAP)
        val payload = JSONObject().apply {
            put("callId", callId)
            put("targetId", targetId)
            put("callerId", callerId)
            put("senderId", currentUser?.id ?: "")
            put("data", base64)
        }
        socket?.emit("AUDIO_CHUNK", payload)
    }

    fun emitAudioChunk(callId: String, targetId: String, pcmBytes: ByteArray) {
        val currentUser = sessionManager.currentUser
        val base64 = android.util.Base64.encodeToString(pcmBytes, android.util.Base64.NO_WRAP)
        val payload = JSONObject().apply {
            put("callId", callId)
            put("targetId", targetId)
            put("senderId", currentUser?.id ?: "")
            put("data", base64)
        }
        socket?.emit("AUDIO_CHUNK", payload)
    }
}

data class IncomingCallData(
    val callId: String,
    val callerId: String,
    val callerName: String,
    val targetId: String,
    val isGroup: Boolean,
    val title: String
)

data class CallAcceptedData(
    val callId: String,
    val userId: String,
    val userName: String
)

data class CallEndedData(
    val callId: String,
    val userId: String
)

data class ParticipantStatusData(
    val callId: String,
    val userId: String,
    val status: String,
    val seq: Long = 0,
    val eventId: String = ""
)

data class CallDeliveredData(
    val callId: String,
    val userId: String
)

data class CallRingingData(
    val callId: String,
    val userId: String
)

data class MessageReceiptUpdateData(
    val messageId: String,
    val userId: String,
    val deliveredAt: Long?,
    val readAt: Long?,
    val deliveredCount: Int,
    val readCount: Int,
    val recipientCount: Int
)

data class ServerAckData(
    val clientMessageId: String,
    val serverMessageId: String,
    val seqNo: Long,
    val status: String
)


