package com.messenger.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

// Единый стиль галочки Caducei — синяя/золотая как в Telegram
@Composable
fun VerifiedBadge(badge: String? = "blue", size: Dp = 16.dp) {
    val bg = when(badge) {
        "gold" -> Color(0xFFFFB800)
        "blue" -> Color(0xFF1A84FF)
        else -> Color(0xFF6C5CE7) // indigo/violet brand
    }
    Box(
        modifier = Modifier.size(size).clip(CircleShape).background(bg),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Default.Check,
            contentDescription = "Верифицирован",
            tint = Color.White,
            modifier = Modifier.size(size * 0.65f)
        )
    }
}

@Composable
fun VerifiedName(name: String, isVerified: Boolean, badge: String? = "blue") {
    Row(verticalAlignment = Alignment.CenterVertically) {
        androidx.compose.material3.Text(name)
        if (isVerified) {
            Spacer(Modifier.width(4.dp))
            VerifiedBadge(badge = badge, size = 14.dp)
        }
    }
}
