package com.messenger.app.ui.chat

import androidx.compose.animation.core.*
import androidx.compose.foundation.layout.offset
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.scale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp

// TZ 04: 220ms cubic-bezier(0.2,0,0,1), проявление 140ms, масштаб 0.96 offset 16dp из BottomEnd
private val EasingSend = CubicBezierEasing(0.2f, 0f, 0f, 1f)

@Composable
fun Modifier.smoothSendAnimate(isNew: Boolean, enabled: Boolean = true): Modifier {
    if (!enabled || !isNew) return this
    // Respect system animator scale: if disabled, show final state immediately
    val systemEnabled = remember { try { android.animation.ValueAnimator.areAnimatorsEnabled() } catch(_:Exception){ true } }
    if (!systemEnabled) return this

    var started by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { started = true }

    val offsetAnim by animateDpAsState(
        targetValue = if (started) 0.dp else 16.dp,
        animationSpec = tween(220, easing = EasingSend), label = "offsetY"
    )
    val scaleAnim by animateFloatAsState(
        targetValue = if (started) 1f else 0.96f,
        animationSpec = tween(220, easing = EasingEasingOrDefault()), label = "scale"
    )
    val alphaAnim by animateFloatAsState(
        targetValue = if (started) 1f else 0f,
        animationSpec = tween(140, easing = LinearEasing), label = "alpha"
    )
    val density = LocalDensity.current
    return this
        .offset { IntOffset(0, with(density) { offsetAnim.roundToPx() }) }
        .scale(scaleAnim)
        .alpha(alphaAnim)
}

private fun EasingEasingOrDefault(): Easing = EasingSend

// Helper for status icon fade (100ms fixed width)
@Composable
fun AnimatedStatusIcon(show: Boolean, content: @Composable ()->Unit) {
    val alpha by animateFloatAsState(if (show) 1f else 0f, tween(100), label="status")
    androidx.compose.foundation.layout.Box(modifier = Modifier.alpha(alpha)) { content() }
}
