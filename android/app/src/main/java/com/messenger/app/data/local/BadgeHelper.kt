package com.messenger.app.data.local

import android.content.Context
import android.os.Build

/**
 * Бейдж на иконке Caducei: 18, 99+ и т.д.
 * Android 8+ стандарт — NotificationCompat.setNumber() (Pixel/OnePlus/Samsung OneUI 5+)
 * ShortcutBadger убран — библиотека недоступна на Maven Central (JCenter закрыт).
 * Для Xiaomi/Huawei бейдж работает через канал setShowBadge(true) + notificationCount из FCM.
 */
object BadgeHelper {

    fun apply(context: Context, count: Int) {
        val c = count.coerceAtLeast(0)
        try {
            if (c == 0) {
                val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as? android.app.NotificationManager
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                    nm?.activeNotifications?.forEach { sbn ->
                        if (sbn.notification.channelId == com.messenger.app.MessengerFirebaseService.CHANNEL_ID) {
                            nm.cancel(sbn.id)
                        }
                    }
                }
            }
        } catch (_: Exception) {}
    }
}
