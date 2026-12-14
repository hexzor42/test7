package com.messenger.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pinnedStore by preferencesDataStore(name = "caducei_pinned")

class PinnedChatsManager(private val ctx: Context) {
    private val KEY = stringPreferencesKey("pinned_ids")

    val pinnedFlow: Flow<Set<Int>> = ctx.pinnedStore.data.map { prefs ->
        val raw = prefs[KEY] ?: ""
        if (raw.isBlank()) emptySet()
        else raw.split(",").mapNotNull { it.toIntOrNull() }.toSet()
    }

    suspend fun toggle(chatId: Int, currentlyPinned: Boolean): Set<Int> {
        var result = emptySet<Int>()
        ctx.pinnedStore.edit { prefs ->
            val raw = prefs[KEY] ?: ""
            val set = if (raw.isBlank()) mutableSetOf<Int>() else raw.split(",").mapNotNull { it.toIntOrNull() }.toMutableSet()
            if (currentlyPinned) set.remove(chatId) else {
                if (set.size < 5) set.add(chatId)
            }
            prefs[KEY] = set.joinToString(",")
            result = set
        }
        return result
    }

    suspend fun setPinned(ids: Set<Int>) {
        ctx.pinnedStore.edit { it[KEY] = ids.joinToString(",") }
    }
}
