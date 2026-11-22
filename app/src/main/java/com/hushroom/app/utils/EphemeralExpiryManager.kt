package com.hushroom.app.utils

import android.content.Context
import android.util.Log
import com.hushroom.app.data.local.AppDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class EphemeralExpiryManager private constructor(context: Context) {
    private val TAG = "EphemeralExpiryManager"
    private val db = AppDatabase.getInstance(context)
    private val messageDao = db.messageDao()
    private val scope = CoroutineScope(Dispatchers.IO + Job())
    private var tickerJob: Job? = null

    fun start() {
        if (tickerJob?.isActive == true) return
        tickerJob = scope.launch {
            while (isActive) {
                try {
                    checkAndExpireMessages()
                } catch (e: Exception) {
                    Log.e(TAG, "Error checking expired messages", e)
                }
                delay(5000) // Check every 5 seconds
            }
        }
    }

    fun stop() {
        tickerJob?.cancel()
        tickerJob = null
    }

    private suspend fun checkAndExpireMessages() {
        val now = System.currentTimeMillis()
        // Query database via Dao or filter pending list
        val pendingMessages = messageDao.getPendingMessages()
        pendingMessages.forEach { msg ->
            val expireAt = msg.expiresAt
            if (expireAt != null && expireAt <= now && !msg.isExpired) {
                messageDao.expireMessageContent(msg.clientMessageId, msg.serverMessageId ?: "")
                Log.d(TAG, "Expired content for message ${msg.clientMessageId}")
            }
        }
    }

    companion object {
        @Volatile
        private var INSTANCE: EphemeralExpiryManager? = null

        fun getInstance(context: Context): EphemeralExpiryManager {
            return INSTANCE ?: synchronized(this) {
                val instance = EphemeralExpiryManager(context.applicationContext)
                INSTANCE = instance
                instance
            }
        }
    }
}
