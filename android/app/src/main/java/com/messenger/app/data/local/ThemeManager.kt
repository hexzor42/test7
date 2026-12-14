package com.messenger.app.data.local

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore by preferencesDataStore(name = "caducei_prefs")

class ThemeManager(private val context: Context) {
    private val keyDark = booleanPreferencesKey("dark_theme")
    private val keyFontScale = floatPreferencesKey("font_scale") // 0.85 small, 1.0 normal, 1.15 large
    private val keyBubbleStyle = intPreferencesKey("bubble_style") // 0 rounded, 1 square
    private val keyWallpaper = intPreferencesKey("wallpaper_idx") // 0 default, 1 dark, 2 gradient

    val darkFlow: Flow<Boolean> = context.dataStore.data.map { it[keyDark] ?: false }
    val fontScaleFlow: Flow<Float> = context.dataStore.data.map { it[keyFontScale] ?: 1f }
    val bubbleStyleFlow: Flow<Int> = context.dataStore.data.map { it[keyBubbleStyle] ?: 0 }
    val wallpaperFlow: Flow<Int> = context.dataStore.data.map { it[keyWallpaper] ?: 0 }

    suspend fun setDark(enabled: Boolean) { context.dataStore.edit { it[keyDark] = enabled } }
    suspend fun setFontScale(v: Float) { context.dataStore.edit { it[keyFontScale] = v } }
    suspend fun setBubbleStyle(v: Int) { context.dataStore.edit { it[keyBubbleStyle] = v } }
    suspend fun setWallpaper(v: Int) { context.dataStore.edit { it[keyWallpaper] = v } }
}
