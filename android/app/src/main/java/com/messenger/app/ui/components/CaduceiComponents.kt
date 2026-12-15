package com.messenger.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.messenger.app.data.remote.ApiFactory
import com.messenger.app.ui.theme.CaduceiColors

// Avatar с градиентами из прототипа
@Composable
fun CaduceiAvatar(url: String?, fallback: String, size: Dp = 48.dp, showOnline: Boolean = false, gradient: List<Color>? = null, isMuted: Boolean = false, isArchived: Boolean = false) {
    Box(contentAlignment = Alignment.Center) {
        if (url != null) {
            AsyncImage(
                model = ApiFactory.fileUrl(url),
                contentDescription = null,
                modifier = Modifier.size(size).clip(RoundedCornerShape(17.dp)).background(Color(0xFFF0EEF2))
            )
        } else {
            val colors = gradient ?: when (fallback.uppercase().firstOrNull()) {
                'A', 'А', 'C' -> CaduceiColors.AvLilac
                'M', 'М' -> CaduceiColors.AvCoral
                'К', 'K', 'К' -> CaduceiColors.AvOlive
                'П', 'P' -> CaduceiColors.AvBlue
                'Д', 'D' -> CaduceiColors.AvGold
                'К' -> CaduceiColors.AvRose
                else -> CaduceiColors.AvLilac
            }
            // детерминированно по хешу для стабильности
            val hash = fallback.hashCode()
            val palettes = listOf(CaduceiColors.AvLilac, CaduceiColors.AvCoral, CaduceiColors.AvOlive, CaduceiColors.AvBlue, CaduceiColors.AvGold, CaduceiColors.AvRose)
            val chosen = palettes[Math.floorMod(hash, palettes.size)]
            Box(
                modifier = Modifier.size(size).clip(RoundedCornerShape(17.dp)).background(Brush.linearGradient(chosen)),
                contentAlignment = Alignment.Center
            ) {
                Text(fallback.take(2).uppercase(), color = Color.White, fontWeight = FontWeight.Bold, fontSize = (size.value * 0.32).sp)
            }
        }
        if (showOnline) {
            Box(
                modifier = Modifier.size(10.dp).clip(CircleShape).background(Color(0xFF76A68C)).align(Alignment.BottomEnd).offset(x = 1.dp, y = 1.dp)
            )
        }
    }
}

// Совместимость со старым импортом com.messenger.app.ui.chats.Avatar
@Composable
fun Avatar(url: String?, fallback: String, size: Int = 36) {
    CaduceiAvatar(url = url, fallback = fallback, size = size.dp)
}

@Composable
fun AvatarPremium(url: String?, fallback: String, size: Int = 54) {
    CaduceiAvatar(url = url, fallback = fallback, size = size.dp)
}

// Brand mark "C" с кадуцеем — как на выбранном скрине
@Composable
fun BrandMark(size: Dp = 30.dp) {
    androidx.compose.foundation.Image(
        painter = androidx.compose.ui.res.painterResource(id = com.messenger.app.R.drawable.caducei_logo),
        contentDescription = "Caducei",
        modifier = Modifier.size(size).clip(RoundedCornerShape(11.dp))
    )
} 
