package com.messenger.app.data.local

import android.content.Context
import com.google.firebase.messaging.FirebaseMessaging
import com.messenger.app.data.remote.ApiService
import kotlinx.coroutines.tasks.await

object PushManager {
    suspend fun register(api: ApiService, ctx: Context? = null) {
        try {
            // если был pending токен от onNewToken до логина — отправим его
            ctx?.let {
                val pending = it.getSharedPreferences("push", Context.MODE_PRIVATE).getString("pending_token", null)
                if (pending != null) {
                    try { api.registerPush(mapOf("token" to pending)); } catch (_: Exception) {}
                }
            }
            val token = FirebaseMessaging.getInstance().token.await()
            api.registerPush(mapOf("token" to token))
            ctx?.getSharedPreferences("push", Context.MODE_PRIVATE)?.edit()?.remove("pending_token")?.apply()
        } catch (_: Exception) { /* Firebase не настроен — ок для эмулятора без google-services.json */ }
    }

    suspend fun unregister(api: ApiService, token: String? = null) {
        try {
            val t = token ?: FirebaseMessaging.getInstance().token.await()
            api.unregisterPush(mapOf("token" to t))
        } catch (_: Exception) {}
    }
}
