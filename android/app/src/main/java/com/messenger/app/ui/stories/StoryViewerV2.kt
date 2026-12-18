package com.messenger.app.ui.stories

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.media3.common.MediaItem
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.ui.PlayerView
import coil.compose.AsyncImage
import com.messenger.app.data.remote.ApiFactory
import com.messenger.app.data.remote.ApiService
import com.messenger.app.data.remote.SocketManager
import com.messenger.app.data.remote.dto.StoryDto
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun StoryViewerV2(
    stories: List<StoryDto>,
    api: ApiService,
    socket: SocketManager? = null,
    onClose: ()->Unit,
    onView: (Int)->Unit,
    onNextAuthor: ()->Unit = {},
    onPrevAuthor: ()->Unit = {}
) {
    var idx by remember { mutableStateOf(0) }
    var paused by remember { mutableStateOf(false) }
    var progress by remember { mutableStateOf(0f) }
    val cur = stories.getOrNull(idx) ?: run { onClose(); return }
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    DisposableEffect(lifecycle) {
        val obs = LifecycleEventObserver { _, e ->
            if (e == Lifecycle.Event.ON_PAUSE) paused = true
            if (e == Lifecycle.Event.ON_RESUME) paused = false
        }
        lifecycle.addObserver(obs)
        onDispose { lifecycle.removeObserver(obs) }
    }
    LaunchedEffect(idx) {
        delay(300)
        onView(cur.id)
        try { api.viewStory(cur.id) } catch(_:Exception){}
    }
    val photoDuration = 5000L
    LaunchedEffect(idx, paused, cur.id) {
        if (cur.type == "image") {
            progress = 0f
            val step = 50L
            var elapsed = 0L
            while (elapsed < photoDuration) {
                if (!paused) {
                    delay(step)
                    elapsed += step
                    progress = elapsed.toFloat() / photoDuration
                } else {
                    delay(step)
                }
            }
            if (idx < stories.size - 1) idx++ else { onNextAuthor(); if (stories.size==1) onClose() }
        }
    }
    LaunchedEffect(idx) {
        val next = stories.getOrNull(idx+1) ?: return@LaunchedEffect
        try {
            val url = ApiFactory.fileUrl(next.fileUrl)
            coil.ImageLoader(ctx).enqueue(coil.request.ImageRequest.Builder(ctx).data(url).build())
        } catch(_:Exception){}
    }
    var dragOffset by remember { mutableStateOf(0f) }
    BackHandler { onClose() }
    Box(modifier=Modifier.fillMaxSize().background(Color.Black)
        .pointerInput(cur.id){
            detectTapGestures(
                onPress = {
                    paused = true
                    tryAwaitRelease()
                    paused = false
                },
                onTap = { offset ->
                    val w = size.width
                    if (offset.x < w * 0.3f) {
                        if (idx > 0) idx-- else onPrevAuthor()
                    } else if (offset.x > w * 0.7f) {
                        if (idx < stories.size - 1) idx++ else { onNextAuthor(); if (idx==stories.size-1) onClose() }
                    }
                }
            )
        }
        .pointerInput(Unit){
            detectHorizontalDragGestures(
                onDragEnd = {
                    if (dragOffset > 120) onPrevAuthor() else if (dragOffset < -120) onNextAuthor()
                    dragOffset = 0f
                },
                onHorizontalDrag = { _, amt -> dragOffset += amt }
            )
        }
    ) {
        if (cur.type == "video") {
            VideoPlayer(url = ApiFactory.fileUrl(cur.fileUrl) ?: "", paused = paused, onEnded = { if (idx < stories.size-1) idx++ else onNextAuthor() })
        } else {
            AsyncImage(model=ApiFactory.fileUrl(cur.fileUrl), contentDescription=null, modifier=Modifier.fillMaxSize())
        }
        Row(modifier=Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(6.dp).statusBarsPadding(), horizontalArrangement=Arrangement.spacedBy(4.dp)) {
            stories.forEachIndexed { i, _ ->
                val p = when {
                    i < idx -> 1f
                    i == idx -> if (cur.type=="image") progress else 0f
                    else -> 0f
                }
                LinearProgressIndicator(progress={ p }, modifier=Modifier.weight(1f).height(3.dp), color=Color.White, trackColor=Color.White.copy(0.3f))
            }
        }
        Row(modifier=Modifier.align(Alignment.TopCenter).fillMaxWidth().padding(top=18.dp).statusBarsPadding().padding(horizontal=12.dp, vertical=8.dp), verticalAlignment=Alignment.CenterVertically) {
            Text("Автор #${cur.userId}", color=Color.White)
            Spacer(Modifier.weight(1f))
            TextButton(onClick=onClose){ Text("✕", color=Color.White) }
        }
        Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().navigationBarsPadding().background(Color.Black.copy(0.5f)).padding(12.dp)) {
            if (cur.caption != null) Text(cur.caption, color=Color.White)
            Row(horizontalArrangement=Arrangement.spacedBy(8.dp)) {
                listOf("❤️","🔥","😂").forEach { e ->
                    SuggestionChip(onClick={ scope.launch{ try{ api.reactStory(cur.id, mapOf("emoji" to e)) }catch(_:Exception){} } }, label={ Text(e) })
                }
            }
        }
        if (paused) {
            Box(modifier=Modifier.align(Alignment.Center).background(Color.Black.copy(0.4f), RoundedCornerShape(8.dp)).padding(8.dp)){
                Text("⏸️ Пауза", color=Color.White)
            }
        }
    }
}

@Composable
private fun VideoPlayer(url: String, paused: Boolean, onEnded: ()->Unit) {
    val ctx = LocalContext.current
    val exo = remember(url) {
        ExoPlayer.Builder(ctx).build().apply {
            setMediaItem(MediaItem.fromUri(url))
            prepare()
            playWhenReady = !paused
        }
    }
    DisposableEffect(paused) {
        exo.playWhenReady = !paused
        onDispose {}
    }
    DisposableEffect(Unit){
        val listener = object: androidx.media3.common.Player.Listener {
            override fun onPlaybackStateChanged(state: Int) {
                if (state == androidx.media3.common.Player.STATE_ENDED) onEnded()
            }
        }
        exo.addListener(listener)
        onDispose { exo.removeListener(listener); exo.release() }
    }
    AndroidView(factory={ PlayerView(ctx).apply{ player = exo; useController = false } }, modifier=Modifier.fillMaxSize())
}
