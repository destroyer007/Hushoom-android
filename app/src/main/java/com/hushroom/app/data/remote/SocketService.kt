package com.hushroom.app.data.remote

import android.util.Log
import com.google.gson.Gson
import com.hushroom.app.data.local.SessionManager
import com.hushroom.app.data.model.ChatMessage
import com.hushroom.app.data.model.MessageSender
import com.hushroom.app.data.model.ServerMessage
import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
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
                    handleNewMessage(raw)
                }

                on("MESSAGE_BLUR") { args ->
                    val raw = args.firstOrNull() ?: return@on
                    handleMessageBlur(raw)
                }

                on("MESSAGE_DELETE") { args ->
                    val raw = args.firstOrNull() ?: return@on
                    handleMessageDelete(raw)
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

    fun sendMessage(content: String, isAnonymous: Boolean = false) {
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
            remainingSeconds = 50
        )

        // Optimistically show message immediately in UI
        _messages.value = _messages.value + localMessage
        sessionManager.saveLastMessagePreview(groupId, content)

        if (socket?.connected() == true) {
            val payload = JSONObject().apply {
                put("groupId", groupId)
                put("content", content)
                put("type", "TEXT")
                put("isAnonymous", isAnonymous)
            }
            socket?.emit("SEND_MESSAGE", payload)
            Log.d(TAG, "SEND_MESSAGE emitted: $payload")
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
                parsedList.add(msg)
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

            serviceScope.launch {
                // If message already exists (from optimistic send), replace it with confirmed one; otherwise append
                val existing = _messages.value.toMutableList()
                val idx = existing.indexOfFirst { it.id == msg.id || (it.isOwn && it.content == msg.content && it.id.startsWith("msg_")) }
                if (idx >= 0) {
                    existing[idx] = msg
                } else {
                    existing.add(msg)
                }
                _messages.value = existing
            }
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse NEW_MESSAGE", e)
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
            totalLifetimeSeconds = totalLifetime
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
}
