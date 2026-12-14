package com.messenger.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.ds by preferencesDataStore("session")

class SessionManager(private val ctx: Context) {
    private val TOKEN = stringPreferencesKey("token")
    private val USER_ID = stringPreferencesKey("user_id")

    suspend fun save(token: String, userId: Int) {
        ctx.ds.edit { it[TOKEN] = token; it[USER_ID] = userId.toString() }
    }
    suspend fun clear() { ctx.ds.edit { it.clear() } }
    suspend fun token(): String? = ctx.ds.data.map { it[TOKEN] }.first()
    suspend fun isLoggedIn(): Boolean = token() != null
}
