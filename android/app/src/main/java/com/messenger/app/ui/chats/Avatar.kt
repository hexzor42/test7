package com.messenger.app.ui.chats

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.messenger.app.ui.components.CaduceiAvatar

@Composable
fun Avatar(url: String?, fallback: String, size: Int = 36) {
    CaduceiAvatar(url = url, fallback = fallback, size = size.dp)
}

@Composable
fun AvatarPremium(url: String?, fallback: String, size: Int = 54) {
    CaduceiAvatar(url = url, fallback = fallback, size = size.dp)
}
