package com.hushroom.app.data.worker

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.hushroom.app.data.local.AppDatabase
import com.hushroom.app.data.local.SessionManager
import com.hushroom.app.data.remote.SocketService
import com.hushroom.app.data.repository.ChatRepository

class MessageReceiptRetryWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    private val TAG = "MessageRetryWorker"

    override suspend fun doWork(): Result {
        return try {
            val db = AppDatabase.getInstance(applicationContext)
            val sessionManager = SessionManager(applicationContext)
            val socketService = SocketService(sessionManager)
            val repository = ChatRepository(applicationContext, socketService, sessionManager)

            val pendingMessages = db.messageDao().getPendingMessages()
            Log.d(TAG, "Found ${pendingMessages.size} pending messages to retry")

            pendingMessages.forEach { msg ->
                if (msg.content != null && !msg.isExpired) {
                    repository.retryMessage(msg.clientMessageId)
                }
            }
            Result.success()
        } catch (e: Exception) {
            Log.e(TAG, "Worker failed", e)
            Result.retry()
        }
    }

    companion object {
        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = OneTimeWorkRequestBuilder<MessageReceiptRetryWorker>()
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueue(request)
        }
    }
}
