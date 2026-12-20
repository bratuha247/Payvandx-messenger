package com.example.service

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.example.data.UserRepository
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class PayvandMessagingService : FirebaseMessagingService() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        scope.launch {
            try {
                UserRepository(applicationContext).saveFcmToken(token)
            } catch (_: Exception) {
            }
        }
    }

    override fun onMessageReceived(message: RemoteMessage) {
        super.onMessageReceived(message)
        val data = message.data
        val type = data["type"] ?: "message"
        val title = message.notification?.title ?: data["title"] ?: "PayvandX Messenger"
        val body = message.notification?.body ?: data["body"] ?: "New notification"
        val targetId = data["targetId"] ?: ""

        showNotification(type, title, body, targetId)
    }

    private fun showNotification(type: String, title: String, body: String, targetId: String) {
        ensureChannels(applicationContext)
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val isCall = type == "call_video" || type == "call_audio"
        val channelId = if (isCall) CHANNEL_CALLS else CHANNEL_MESSAGES

        val launchIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra("notif_type", type)
            putExtra("target_id", targetId)
        }
        val pendingIntent = PendingIntent.getActivity(
            this,
            targetId.hashCode(),
            launchIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, channelId)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setContentIntent(pendingIntent)

        if (isCall) {
            builder.setCategory(NotificationCompat.CATEGORY_CALL)
                .setPriority(NotificationCompat.PRIORITY_MAX)
                .setFullScreenIntent(pendingIntent, true)
        } else {
            builder.setCategory(NotificationCompat.CATEGORY_MESSAGE)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
        }

        nm.notify((System.currentTimeMillis() % 100000).toInt(), builder.build())
    }

    companion object {
        const val CHANNEL_MESSAGES = "payvandx_messages"
        const val CHANNEL_CALLS = "payvandx_calls"

        fun ensureChannels(context: Context) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (nm.getNotificationChannel(CHANNEL_MESSAGES) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(
                            CHANNEL_MESSAGES,
                            context.getString(R.string.channel_messages_name),
                            NotificationManager.IMPORTANCE_HIGH
                        )
                    )
                }
                if (nm.getNotificationChannel(CHANNEL_CALLS) == null) {
                    nm.createNotificationChannel(
                        NotificationChannel(
                            CHANNEL_CALLS,
                            context.getString(R.string.channel_calls_name),
                            NotificationManager.IMPORTANCE_HIGH
                        ).apply {
                            enableVibration(true)
                        }
                    )
                }
            }
        }
    }
}
