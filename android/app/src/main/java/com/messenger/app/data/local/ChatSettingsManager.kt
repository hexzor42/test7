package com.messenger.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.chatSettingsStore by preferencesDataStore(name = "caducei_chat_settings")

class ChatSettingsManager(private val ctx: Context) {
    private val MUTED = stringPreferencesKey("muted_ids")
    private val ARCHIVED = stringPreferencesKey("archived_ids")

    val mutedFlow: Flow<Set<Int>> = ctx.chatSettingsStore.data.map { p ->
        p[MUTED].orEmpty().split(",").mapNotNull { it.toIntOrNull() }.toSet()
    }
    val archivedFlow: Flow<Set<Int>> = ctx.chatSettingsStore.data.map { p ->
        p[ARCHIVED].orEmpty().split(",").mapNotNull { it.toIntOrNull() }.toSet()
    }

    suspend fun toggleMute(chatId: Int, isMuted: Boolean) {
        ctx.chatSettingsStore.edit { prefs ->
            val set = prefs[MUTED].orEmpty().split(",").mapNotNull { it.toIntOrNull() }.toMutableSet()
            if (isMuted) set.remove(chatId) else set.add(chatId)
            prefs[MUTED] = set.joinToString(",")
        }
    }
    suspend fun toggleArchive(chatId: Int, isArchived: Boolean) {
        ctx.chatSettingsStore.edit { prefs ->
            val set = prefs[ARCHIVED].orEmpty().split(",").mapNotNull { it.toIntOrNull() }.toMutableSet()
            if (isArchived) set.remove(chatId) else set.add(chatId)
            prefs[ARCHIVED] = set.joinToString(",")
        }
    }
}
