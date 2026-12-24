package com.hushroom.app.service

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.hushroom.app.HushroomApp
import com.hushroom.app.MainActivity

class CallForegroundService : Service() {

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        val title = intent?.getStringExtra(EXTRA_CALL_TITLE) ?: "Hushroom Call"
        val isMuted = intent?.getBooleanExtra(EXTRA_IS_MUTED, false) ?: false

        var startedForegroundSuccessfully = false
        try {
            val notification = createNotification(title, isMuted)
            val hasMicPermission = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            val hasCameraPermission = ContextCompat.checkSelfPermission(
                this,
                Manifest.permission.CAMERA
            ) == PackageManager.PERMISSION_GRANTED

            if (hasMicPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                try {
                    var serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                        ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                    } else {
                        0
                    }
                    if (hasCameraPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                        serviceType = serviceType or ServiceInfo.FOREGROUND_SERVICE_TYPE_CAMERA
                    }
                    startForeground(NOTIFICATION_ID, notification, serviceType)
                    startedForegroundSuccessfully = true
                } catch (e: Exception) {
                    android.util.Log.w("CallForegroundService", "startForeground with microphone/camera type failed, trying fallback", e)
                }
            }

            if (!startedForegroundSuccessfully) {
                startForeground(NOTIFICATION_ID, notification)
                startedForegroundSuccessfully = true
            }
        } catch (e: Exception) {
            android.util.Log.e("CallForegroundService", "startForeground failed completely", e)
        }

        when (action) {
            ACTION_STOP_SERVICE -> {
                stopForegroundService()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE_MUTE -> {
                HushroomApp.instance.audioCallManager.toggleMute()
            }
            ACTION_END_CALL -> {
                HushroomApp.instance.audioCallManager.endCall()
                stopForegroundService()
                return START_NOT_STICKY
            }
        }

        if (!startedForegroundSuccessfully) {
            stopForegroundService()
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun stopForegroundService() {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                stopForeground(STOP_FOREGROUND_REMOVE)
            } else {
                @Suppress("DEPRECATION")
                stopForeground(true)
            }
        } catch (e: Exception) {
            android.util.Log.e("CallForegroundService", "Error in stopForegroundService", e)
        }
        stopSelf()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Active Call",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Notifications for active audio calls"
                setSound(null, null)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    private fun createNotification(title: String, isMuted: Boolean): Notification {
        val contentIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val endCallIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, CallForegroundService::class.java).apply {
                action = ACTION_END_CALL
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val muteIntent = PendingIntent.getService(
            this,
            2,
            Intent(this, CallForegroundService::class.java).apply {
                action = ACTION_TOGGLE_MUTE
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val muteLabel = if (isMuted) "Unmute" else "Mute"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText("Call in progress...")
            .setSmallIcon(android.R.drawable.ic_menu_call)
            .setContentIntent(contentIntent)
            .setOngoing(true)
            .addAction(android.R.drawable.ic_media_pause, muteLabel, muteIntent)
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "End Call", endCallIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .build()
    }

    companion object {
        const val NOTIFICATION_ID = 2001
        const val CHANNEL_ID = "hushroom_call_service_channel"

        const val ACTION_START_SERVICE = "com.hushroom.app.action.START_CALL_SERVICE"
        const val ACTION_STOP_SERVICE = "com.hushroom.app.action.STOP_CALL_SERVICE"
        const val ACTION_TOGGLE_MUTE = "com.hushroom.app.action.TOGGLE_MUTE"
        const val ACTION_END_CALL = "com.hushroom.app.action.END_CALL"

        const val EXTRA_CALL_TITLE = "extra_call_title"
        const val EXTRA_IS_MUTED = "extra_is_muted"

        fun start(context: Context, title: String, isMuted: Boolean = false) {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                action = ACTION_START_SERVICE
                putExtra(EXTRA_CALL_TITLE, title)
                putExtra(EXTRA_IS_MUTED, isMuted)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, CallForegroundService::class.java).apply {
                action = ACTION_STOP_SERVICE
            }
            context.startService(intent)
        }
    }
}
