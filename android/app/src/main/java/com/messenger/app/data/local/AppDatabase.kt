package com.messenger.app.data.local

import androidx.room.*

@Entity(tableName = "cached_messages")
data class CachedMessage(
    @PrimaryKey val id: Int,
    val chatId: Int,
    val senderId: Int,
    val type: String,
    val text: String?,
    val fileUrl: String?,
    val duration: Int?,
    val createdAt: Long
)

@Dao
interface MessageDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun insertAll(msgs: List<CachedMessage>)
    @Query("SELECT * FROM cached_messages WHERE chatId = :chatId ORDER BY id ASC") suspend fun forChat(chatId: Int): List<CachedMessage>
    @Query("DELETE FROM cached_messages WHERE chatId = :chatId") suspend fun clearChat(chatId: Int)
}

@Database(entities = [CachedMessage::class, PendingMessage::class, DraftEntity::class], version = 2, exportSchema = false)
abstract class AppDatabase : RoomDatabase() {
    abstract fun messageDao(): MessageDao
    abstract fun pendingDao(): PendingMessageDao
    abstract fun draftDao(): DraftDao
}
