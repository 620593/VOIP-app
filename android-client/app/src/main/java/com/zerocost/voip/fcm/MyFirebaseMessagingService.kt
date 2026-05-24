package com.zerocost.voip.fcm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage
import com.zerocost.voip.MainActivity
import kotlinx.coroutines.flow.MutableSharedFlow

class MyFirebaseMessagingService : FirebaseMessagingService() {

    private val tag = "FCMService"

    companion object {
        // Shared flow to broadcast incoming SMS messages instantly to the UI
        val incomingSmsFlow = MutableSharedFlow<SmsMessage>(extraBufferCapacity = 10)
    }

    data class SmsMessage(val sender: String, val body: String, val timestamp: Long = System.currentTimeMillis())

    override fun onNewToken(token: String) {
        super.onNewToken(token)
        Log.d(tag, "New FCM Registration Token: $token")
        // Normally, upload this token to Firestore under /users/{userId}
    }

    override fun onMessageReceived(remoteMessage: RemoteMessage) {
        super.onMessageReceived(remoteMessage)
        Log.d(tag, "FCM Push Payload received: ${remoteMessage.data}")

        val type = remoteMessage.data["type"]
        val sender = remoteMessage.data["sender"] ?: "Unknown Sender"
        val body = remoteMessage.data["body"] ?: ""

        if (type == "INBOUND_SMS") {
            // Emits the message to any active UI collector
            incomingSmsFlow.tryEmit(SmsMessage(sender, body))
            
            // Build heads-up system notification
            showSmsNotification(sender, body)
        }
    }

    private fun showSmsNotification(sender: String, body: String) {
        val channelId = "inbound_sms_channel"
        val notificationId = 101
        
        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                channelId,
                "SMS Notifications",
                NotificationManager.IMPORTANCE_HIGH
            )
            notificationManager.createNotificationChannel(channel)
        }

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra("navigate_to", "sms")
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent,
            PendingIntent.FLAG_ONE_SHOT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, channelId)
            .setContentTitle("New SMS from $sender")
            .setContentText(body)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(notificationId, notification)
    }
}
