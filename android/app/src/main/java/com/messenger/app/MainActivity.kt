package com.messenger.app

import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.messenger.app.data.local.ThemeManager
import com.messenger.app.ui.theme.CaduceiTheme

class MainActivity : ComponentActivity() {
    private val notifPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ -> }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Android 13+ — запрос POST_NOTIFICATIONS сразу, иначе пуши не покажутся
        if (Build.VERSION.SDK_INT >= 33) {
            try { notifPermission.launch(android.Manifest.permission.POST_NOTIFICATIONS) } catch (_: Exception) {}
        }
        setContent {
            val themeManager = remember { ThemeManager(applicationContext) }
            val isDark by themeManager.darkFlow.collectAsState(initial = false)
            CaduceiTheme(dark = isDark) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MaterialTheme.colorScheme.background
                ) {
                    AppNavHost()
                }
            }
        }
    }
}
