package com.messenger.app.ui.stories

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.messenger.app.data.remote.ApiFactory
import com.messenger.app.data.remote.ApiService
import com.messenger.app.data.remote.SocketManager
import kotlinx.coroutines.launch

@Composable
fun StoriesBarV2(api: ApiService, socket: SocketManager? = null, onOpenUser: (Int)->Unit, onAddClick: ()->Unit){
    var feed by remember{ mutableStateOf<List<com.messenger.app.data.remote.dto.StoryFeedDto>>(emptyList()) }
    suspend fun refresh(){ try{ feed = api.storiesFeed() } catch(_:Exception){} }
    LaunchedEffect(Unit){ refresh() }
    LaunchedEffect(socket){
        socket?.let{
            launch { it.storyNew.collect{ refresh() } }
            launch { it.storyReply.collect{ refresh() } }
        }
    }
    LazyRow(modifier=Modifier.fillMaxWidth().padding(vertical=8.dp), contentPadding=PaddingValues(horizontal=8.dp), horizontalArrangement=Arrangement.spacedBy(12.dp)) {
        item {
            Column(horizontalAlignment=Alignment.CenterHorizontally, modifier=Modifier.clickable(onClick=onAddClick)) {
                Box(contentAlignment=Alignment.Center, modifier=Modifier.size(60.dp)) {
                    Surface(shape=CircleShape, color=MaterialTheme.colorScheme.primaryContainer, modifier=Modifier.size(56.dp)){
                        Box(contentAlignment=Alignment.Center){ Icon(Icons.Default.Add, null, modifier=Modifier.size(28.dp)) }
                    }
                    Surface(shape=CircleShape, color=Color(0xFF6750A4), modifier=Modifier.size(18.dp).align(Alignment.BottomEnd)){
                        Box(contentAlignment=Alignment.Center){ Text("+", color=Color.White, style=MaterialTheme.typography.labelSmall) }
                    }
                }
                Spacer(Modifier.height(4.dp)); Text("Моя", style=MaterialTheme.typography.labelSmall)
            }
        }
        items(feed) { group ->
            val hasUnviewed = group.stories.any{ !it.viewed }
            val storyCount = group.stories.size
            Column(horizontalAlignment=Alignment.CenterHorizontally, modifier=Modifier.clickable{ onOpenUser(group.user.id) }) {
                Box(contentAlignment=Alignment.Center, modifier=Modifier.size(60.dp)) {
                    if (hasUnviewed) {
                        Canvas(modifier=Modifier.size(60.dp)){
                            val stroke = 3.dp.toPx()
                            val gap = 6f
                            val sweep = (360f - storyCount * gap) / storyCount
                            val colors = listOf(Color(0xFFF56040), Color(0xFFFFD543), Color(0xFF8A2BE2))
                            for (i in 0 until storyCount) {
                                drawArc(
                                    brush = Brush.linearGradient(colors),
                                    startAngle = -90f + i*(sweep+gap),
                                    sweepAngle = sweep,
                                    useCenter = false,
                                    style = Stroke(width=stroke, cap=StrokeCap.Round)
                                )
                            }
                        }
                    } else {
                        Canvas(modifier=Modifier.size(60.dp)){
                            drawCircle(color=Color(0xFFE0E0E0), style=Stroke(width=3.dp.toPx()))
                        }
                    }
                    Box(modifier=Modifier.padding(4.dp).clip(CircleShape).background(Color.White)){
                        AsyncImage(model=ApiFactory.fileUrl(group.user.avatarUrl ?: group.stories.firstOrNull()?.fileUrl) ,
                            contentDescription=null, modifier=Modifier.size(52.dp).clip(CircleShape))
                    }
                }
                Text(group.user.displayName.take(9), style=MaterialTheme.typography.labelSmall, maxLines=1)
                Text("${group.stories.size} • ${group.stories.firstOrNull()?.views ?: 0}👁", style=MaterialTheme.typography.labelSmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if(feed.isEmpty()){
            item{
                Text("Stories 24ч — нажмите + чтобы добавить", style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurfaceVariant, modifier=Modifier.padding(start=12.dp))
            }
        }
    }
}
