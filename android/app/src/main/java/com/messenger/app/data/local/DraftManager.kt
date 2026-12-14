package com.messenger.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.draftStore by preferencesDataStore(name = "caducei_drafts")

class DraftManager(private val context: Context) {
    fun draftFlow(chatId: Int): Flow<String> {
        val key = stringPreferencesKey("draft_$chatId")
        return context.draftStore.data.map { it[key] ?: "" }
    }
    suspend fun saveDraft(chatId: Int, text: String) {
        val key = stringPreferencesKey("draft_$chatId")
        context.draftStore.edit { it[key] = text }
    }
    suspend fun clearDraft(chatId: Int) {
        val key = stringPreferencesKey("draft_$chatId")
        context.draftStore.edit { it.remove(key) }
    }
}
