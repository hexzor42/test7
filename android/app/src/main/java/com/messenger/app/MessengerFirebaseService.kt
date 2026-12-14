package com.messenger.app

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import com.google.firebase.messaging.FirebaseMessagingService
import com.google.firebase.messaging.RemoteMessage

class MessengerFirebaseService : FirebaseMessagingService() {

    override fun onMessageReceived(msg: RemoteMessage) {
        val title = msg.notification?.title ?: msg.data["title"] ?: "Новое сообщение"
        val body = msg.notification?.body ?: msg.data["body"] ?: msg.data["preview"] ?: ""
        val chatId = msg.data["chatId"]
        val badgeStr = msg.data["badge"] ?: msg.data["unreadCount"]
        val badge = badgeStr?.toIntOrNull()

        showNotification(title, body, chatId, badge)
    }

    override fun onNewToken(token: String) {
        // токен обновился — отправим при следующем запуске через PushManager.register()
        android.util.Log.d("FCM", "new token: ${token.take(12)}...")
        // пробуем сразу
        try {
            val prefs = getSharedPreferences("push", MODE_PRIVATE)
            prefs.edit().putString("pending_token", token).apply()
        } catch (_: Exception) {}
    }

    private fun showNotification(title: String, body: String, chatId: String?, badge: Int?) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        ensureChannel(nm)

        val intent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
            if (chatId != null) putExtra("chatId", chatId.toIntOrNull() ?: 0)
        }
        val pi = PendingIntent.getActivity(
            this, (chatId?.hashCode() ?: 0),
            intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.caducei_logo) // фирменный значок
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setAutoCancel(true)
            .setContentIntent(pi)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setCategory(NotificationCompat.CATEGORY_MESSAGE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setDefaults(NotificationCompat.DEFAULT_ALL)

        // бейдж на иконке — критично для ТЗ
        if (badge != null && badge > 0) {
            builder.setNumber(badge)
            builder.setBadgeIconType(NotificationCompat.BADGE_ICON_SMALL)
        } else if (badge == null) {
            // fallback — без badge из пуша не трогаем
        }

        val notifId = chatId?.hashCode() ?: 1
        try {
            nm.notify(notifId, builder.build())
            if (badge != null) {
                try { com.messenger.app.data.local.BadgeHelper.apply(applicationContext, badge) } catch (_: Exception) {}
            }
        } catch (e: Exception) {
            android.util.Log.e("FCM", "notify failed", e)
        }
    }

    private fun ensureChannel(nm: NotificationManager) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val existing = nm.getNotificationChannel(CHANNEL_ID)
            if (existing == null) {
                val ch = NotificationChannel(CHANNEL_ID, "Сообщения Caducei", NotificationManager.IMPORTANCE_HIGH).apply {
                    description = "Новые сообщения в чатах"
                    enableLights(true)
                    enableVibration(true)
                    setShowBadge(true)
                    // звук внутри чата — 1.mp3, в пуше — системный default (не ставим кастом чтобы не дублировать)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    companion object {
        const val CHANNEL_ID = "messages"
    }
}
