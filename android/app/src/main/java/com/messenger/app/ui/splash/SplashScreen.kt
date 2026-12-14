package com.messenger.app.ui.splash

import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import com.messenger.app.ui.theme.CaduceiColors
import kotlinx.coroutines.delay

@Composable
fun SplashScreen(onFinished: () -> Unit) {
    val haptics = LocalHapticFeedback.current
    LaunchedEffect(Unit) {
        try { haptics.performHapticFeedback(HapticFeedbackType.LongPress) } catch (_: Exception) {}
        delay(1750)
        onFinished()
    }
    val infinite = rememberInfiniteTransition(label = "splash")
    val auraX1 by infinite.animateFloat(initialValue = -60f, targetValue = 60f, animationSpec = infiniteRepeatable(tween(3800, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "auraX1")
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { visible = true }
    val logoScale by animateFloatAsState(targetValue = if (visible) 1f else 0.88f, animationSpec = tween(900, easing = FastOutSlowInEasing), label = "logoScale")
    val logoAlpha by animateFloatAsState(targetValue = if (visible) 1f else 0f, animationSpec = tween(650, easing = FastOutSlowInEasing), label = "logoAlpha")
    val titleAlpha by animateFloatAsState(targetValue = if (visible) 1f else 0f, animationSpec = tween(700, delayMillis = 480, easing = FastOutSlowInEasing), label = "titleAlpha")
    val progress by animateFloatAsState(targetValue = if (visible) 1f else 0f, animationSpec = tween(1250, delayMillis = 400, easing = FastOutSlowInEasing), label = "progress")

    Box(modifier = Modifier.fillMaxSize().background(Color(0xFFF7F6F8)), contentAlignment = Alignment.Center) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFFF7F6F8), Color(0xFFEEEAF5), Color(0xFFF7F6F8)))))
        Box(Modifier.size(420.dp).offset(x = auraX1.dp, y = (-80).dp).background(CaduceiColors.Brand.copy(0.12f), CircleShape).blur(70.dp))
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxSize().padding(horizontal = 32.dp).statusBarsPadding()) {
            Spacer(Modifier.weight(1f))
            androidx.compose.foundation.Image(
                painter = androidx.compose.ui.res.painterResource(id = com.messenger.app.R.drawable.caducei_logo_1024),
                contentDescription = "Caducei",
                modifier = Modifier.size(140.dp).clip(RoundedCornerShape(32.dp))
            )
            Spacer(Modifier.height(18.dp))
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.alpha(titleAlpha)) {
                Text("CADUCEI", color = Color(0xFF352C43), fontSize = 26.sp, fontWeight = FontWeight.Light, letterSpacing = 8.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(6.dp))
                Box(Modifier.width(32.dp).height(1.dp).background(CaduceiColors.Brand.copy(0.4f), RoundedCornerShape(1.dp)))
                Spacer(Modifier.height(8.dp))
                Text("приватный  •  быстрый  •  защищённый", color = Color(0xFF77717F), fontSize = 11.sp, letterSpacing = 1.2.sp, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.weight(1f))
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(bottom = 36.dp).alpha(titleAlpha)) {
                Box(Modifier.width(120.dp).height(2.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFFECE9EF))) {
                    Box(Modifier.fillMaxHeight().fillMaxWidth(progress).clip(RoundedCornerShape(2.dp)).background(Brush.horizontalGradient(listOf(CaduceiColors.Brand, Color(0xFFA78BFA)))))
                }
                Spacer(Modifier.height(10.dp))
                Text("загрузка…", color = Color(0xFF9B96A0), fontSize = 11.sp, letterSpacing = 1.sp)
            }
        }
    }
}
