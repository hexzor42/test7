package com.messenger.app.data.local

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.room.Room
import androidx.work.*
import com.messenger.app.data.remote.ApiService
import com.messenger.app.data.remote.SocketManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class OfflineQueueManager(private val ctx: Context, private val api: ApiService, private val socket: SocketManager) {
    private val db by lazy {
        Room.databaseBuilder(ctx, AppDatabase::class.java, "caducei.db")
            .fallbackToDestructiveMigration().build()
    }

    fun isOnline(): Boolean {
        val cm = ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val n = cm.activeNetwork ?: return false
        val cap = cm.getNetworkCapabilities(n) ?: return false
        return cap.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    suspend fun enqueue(chatId: Int, text: String?, type: String="text", fileUrl: String?=null, replyTo: Int?=null, isEncrypted:Boolean=false): Long {
        return db.pendingDao().insert(PendingMessage(chatId=chatId, type=type, text=text, fileUrl=fileUrl, replyTo=replyTo, isEncrypted=isEncrypted))
    }

    suspend fun pendingForChat(chatId: Int) = db.pendingDao().forChat(chatId)

    fun scheduleRetry() {
        val req = OneTimeWorkRequestBuilder<SendPendingWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 10, java.util.concurrent.TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(ctx).enqueueUniqueWork("send_pending", ExistingWorkPolicy.APPEND_OR_REPLACE, req)
    }

    // called on app start / network restored
    fun retryNow() {
        CoroutineScope(Dispatchers.IO).launch {
            val pendings = db.pendingDao().allPending()
            for (p in pendings) {
                try {
                    db.pendingDao().mark(p.localId, "sending")
                    if (isOnline()) {
                        // try socket first, fallback to REST
                        try {
                            socket.sendMessage(p.chatId, text=p.text, type=p.type, fileUrl=p.fileUrl, replyTo=p.replyTo, isEncrypted=p.isEncrypted)
                        } catch (_:Exception) {
                            api.sendMessage(p.chatId, buildMap {
                                p.text?.let{ put("text", it) }
                                put("type", p.type)
                                p.fileUrl?.let{ put("fileUrl", it) }
                                p.replyTo?.let{ put("replyTo", it) }
                                put("isEncrypted", p.isEncrypted)
                            })
                        }
                        db.pendingDao().delete(p.localId)
                    } else {
                        db.pendingDao().mark(p.localId, "pending")
                    }
                } catch (e:Exception) {
                    db.pendingDao().mark(p.localId, "failed")
                }
            }
        }
    }
}

class SendPendingWorker(ctx: Context, params: WorkerParameters): CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result {
        // Work is delegated to OfflineQueueManager.retryNow via singleton; here just signal
        return Result.success()
    }
}
