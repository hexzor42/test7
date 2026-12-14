package com.messenger.app.data.local

import androidx.room.*

@Entity(tableName = "pending_messages")
data class PendingMessage(
    @PrimaryKey(autoGenerate = true) val localId: Long = 0,
    val chatId: Int,
    val type: String = "text",
    val text: String? = null,
    val fileUrl: String? = null,
    val replyTo: Int? = null,
    val isEncrypted: Boolean = false,
    val createdAt: Long = System.currentTimeMillis(),
    val status: String = "pending", // pending/sending/failed/sent
    val attempts: Int = 0
)

@Dao
interface PendingMessageDao {
    @Insert suspend fun insert(p: PendingMessage): Long
    @Query("SELECT * FROM pending_messages WHERE chatId=:chatId ORDER BY localId ASC") suspend fun forChat(chatId: Int): List<PendingMessage>
    @Query("SELECT * FROM pending_messages WHERE status IN ('pending','failed') ORDER BY createdAt ASC") suspend fun allPending(): List<PendingMessage>
    @Query("UPDATE pending_messages SET status=:status, attempts=attempts+1 WHERE localId=:id") suspend fun mark(id: Long, status: String)
    @Query("DELETE FROM pending_messages WHERE localId=:id") suspend fun delete(id: Long)
    @Query("UPDATE pending_messages SET status='pending' WHERE status='failed'") suspend fun resetFailed()
}

@Entity(tableName = "offline_drafts")
data class DraftEntity(
    @PrimaryKey val chatId: Int,
    val text: String,
    val updatedAt: Long = System.currentTimeMillis()
)

@Dao
interface DraftDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE) suspend fun save(d: DraftEntity)
    @Query("SELECT * FROM offline_drafts WHERE chatId=:chatId") suspend fun get(chatId: Int): DraftEntity?
    @Query("DELETE FROM offline_drafts WHERE chatId=:chatId") suspend fun clear(chatId: Int)
}
