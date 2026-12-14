package com.messenger.app.ui.stories

import androidx.compose.foundation.background
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.Send
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.messenger.app.data.remote.ApiFactory
import com.messenger.app.data.remote.ApiService
import com.messenger.app.data.remote.SocketManager
import com.messenger.app.data.remote.dto.StoryDto
import com.messenger.app.data.remote.dto.StoryFeedDto
import kotlinx.coroutines.launch

@Composable
fun StoriesBar(api: ApiService, socket: SocketManager? = null, onOpenUser: (Int)->Unit, onAddClick: ()->Unit){
    var feed by remember{ mutableStateOf<List<StoryFeedDto>>(emptyList()) }
    val scope = rememberCoroutineScope()
    suspend fun refresh(){ try{ feed = api.storiesFeed() } catch(e: Exception){} }
    LaunchedEffect(Unit){ refresh() }
    LaunchedEffect(socket){
        socket?.let{
            launch { it.storyNew.collect{ refresh() } }
            launch { it.storyReply.collect{ refresh() } }
        }
    }
    Row(modifier=Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(8.dp), verticalAlignment=Alignment.CenterVertically){
        Column(horizontalAlignment=Alignment.CenterHorizontally, modifier=Modifier.clickable(onClick=onAddClick).padding(end=12.dp)){
            Surface(shape=CircleShape, color=MaterialTheme.colorScheme.primaryContainer, modifier=Modifier.size(56.dp)){
                Box(contentAlignment=Alignment.Center){ Icon(Icons.Default.Add, null, modifier=Modifier.size(28.dp)) }
            }
            Spacer(Modifier.height(4.dp)); Text("Моя", style=MaterialTheme.typography.labelSmall)
        }
        feed.forEach{ group ->
            Column(horizontalAlignment=Alignment.CenterHorizontally, modifier=Modifier.clickable{ onOpenUser(group.user.id) }.padding(end=12.dp)){
                Surface(shape=CircleShape, border=BorderStroke(2.dp, Brush.linearGradient(listOf(Color(0xFFF56040), Color(0xFFFFD543), Color(0xFF8A2BE2)))), modifier=Modifier.size(58.dp)){
                    Box(modifier=Modifier.padding(3.dp).clip(CircleShape)){
                        AsyncImage(model=ApiFactory.fileUrl(group.user.avatarUrl) ?: group.stories.firstOrNull()?.fileUrl?.let{ ApiFactory.fileUrl(it) },
                            contentDescription=null, modifier=Modifier.fillMaxSize().clip(CircleShape))
                    }
                }
                Text(group.user.displayName.take(8), style=MaterialTheme.typography.labelSmall, maxLines=1)
                Text("${group.stories.size} • ${group.stories.firstOrNull()?.views ?: 0}👁", style=MaterialTheme.typography.labelSmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if(feed.isEmpty()){
            Text("Stories 24ч — нажмите + чтобы добавить", style=MaterialTheme.typography.bodySmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

data class StoryPollUi(val id:Int, val question:String, val options:List<Map<String,Any>>)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StoryViewer(stories: List<StoryDto>, api: ApiService, socket: SocketManager? = null, onClose:()->Unit, onView: (Int)->Unit){
    var idx by remember{ mutableStateOf(0) }
    val cur = stories.getOrNull(idx) ?: run{ onClose(); return }
    var replyText by remember{ mutableStateOf("") }
    var replies by remember{ mutableStateOf<List<Map<String,Any>>>(emptyList()) }
    var reaction by remember{ mutableStateOf<String?>(null) }
    var poll by remember{ mutableStateOf<Map<String,Any>?>(null) }
    var showAddPoll by remember{ mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    suspend fun loadPoll(){ try{ val p = api.storyPoll(cur.id); poll = if(p["id"]!=null) p else null } catch(e: Exception){ poll=null } }
    LaunchedEffect(idx){ onView(cur.id); try{ replies = api.storyReplies(cur.id).map{ mapOf("text" to (it as Map<*,*>)["text"].toString()) } } catch(e: Exception){}; loadPoll() }
    LaunchedEffect(socket){
        socket?.storyReply?.collect{ if(it.storyId==cur.id) { try{ replies = api.storyReplies(cur.id).map{ m-> mapOf("text" to (m as Map<*,*>)["text"].toString()) } } catch(e: Exception){} } }
    }
    Surface(modifier=Modifier.fillMaxSize(), color=Color.Black){
        Box(contentAlignment=Alignment.Center){
            AsyncImage(model=ApiFactory.fileUrl(cur.fileUrl), contentDescription=null, modifier=Modifier.fillMaxWidth())
            // прогресс-бар как в Telegram
            LinearProgressIndicator(progress = { (idx+1)/stories.size.toFloat() }, modifier=Modifier.align(Alignment.TopCenter).fillMaxWidth().height(3.dp), color=Color.White, trackColor=Color.White.copy(0.3f))
            Column(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color.Black.copy(0.6f)).padding(12.dp)){
                Text(cur.caption ?: "", color=Color.White, style=MaterialTheme.typography.bodyMedium)
                Text("${cur.views} просмотров • ${formatStoryTime(cur.createdAt)}", color=Color.White.copy(0.8f), style=MaterialTheme.typography.labelSmall)
                Spacer(Modifier.height(6.dp))
                // опрос 3.1
                if(poll!=null){
                    val q = poll!!["question"] as? String ?: ""
                    @Suppress("UNCHECKED_CAST") val opts = poll!!["options"] as? List<Map<String,Any>> ?: emptyList()
                    Card(colors=CardDefaults.cardColors(containerColor=Color.White.copy(0.15f)), shape=RoundedCornerShape(12.dp)){
                        Column(Modifier.padding(10.dp)){
                            Text("📊 $q", color=Color.White, style=MaterialTheme.typography.titleSmall)
                            Spacer(Modifier.height(6.dp))
                            opts.forEach{ o ->
                                val id = (o["id"] as? Double)?.toInt() ?: (o["id"] as? Int ?: 0)
                                val text = o["text"] as? String ?: ""
                                val votes = (o["votes"] as? Double)?.toInt() ?: (o["votes"] as? Int ?: 0)
                                val total = opts.sumOf{ (it["votes"] as? Double)?.toInt() ?: (it["votes"] as? Int ?: 0) }.coerceAtLeast(1)
                                val pct = votes*100/total
                                Button(onClick={ scope.launch{ try{ api.voteStoryPoll(cur.id, mapOf("optionId" to id)); loadPoll() } catch(e: Exception){} } }, modifier=Modifier.fillMaxWidth(), colors=ButtonDefaults.buttonColors(containerColor=Color.White.copy(0.2f)), contentPadding=PaddingValues(8.dp)){
                                    Column(Modifier.fillMaxWidth()){ Text(text, color=Color.White, style=MaterialTheme.typography.bodySmall); LinearProgressIndicator(progress={ pct/100f }, modifier=Modifier.fillMaxWidth().height(4.dp)); Text("$pct% • $votes", color=Color.White.copy(0.8f), style=MaterialTheme.typography.labelSmall) }
                                }
                                Spacer(Modifier.height(4.dp))
                            }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                } else {
                    OutlinedButton(onClick={ showAddPoll=true }, border=BorderStroke(1.dp, Color.White.copy(0.5f))){ Text("＋ Добавить опрос", color=Color.White, style=MaterialTheme.typography.labelSmall) }
                    Spacer(Modifier.height(6.dp))
                }
                // реакции
                Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                    listOf("❤️","🔥","😂","😮","😢").forEach{ e ->
                        FilterChip(selected = reaction==e, onClick={
                            reaction=e
                            scope.launch{ try{ api.reactStory(cur.id, mapOf("emoji" to e)) } catch(e: Exception){} }
                        }, label={ Text(e) }, colors=FilterChipDefaults.filterChipColors(selectedContainerColor=Color.White.copy(0.2f)))
                    }
                }
                Spacer(Modifier.height(6.dp))
                // ответы
                if(replies.isNotEmpty()){
                    Card(colors=CardDefaults.cardColors(containerColor=Color.White.copy(0.15f)), shape=RoundedCornerShape(12.dp)){
                        Column(Modifier.padding(8.dp)){
                            Text("Ответы:", color=Color.White, style=MaterialTheme.typography.labelSmall)
                            replies.take(3).forEach{ r -> Text("• ${r["text"]}", color=Color.White, style=MaterialTheme.typography.bodySmall) }
                        }
                    }
                    Spacer(Modifier.height(6.dp))
                }
                Row(verticalAlignment=Alignment.CenterVertically){
                    OutlinedTextField(
                        value=replyText, onValueChange={replyText=it},
                        placeholder={ Text("Ответить...", color=Color.White.copy(0.6f)) },
                        modifier=Modifier.weight(1f),
                        colors=OutlinedTextFieldDefaults.colors(focusedTextColor=Color.White, unfocusedTextColor=Color.White, focusedBorderColor=Color.White.copy(0.5f)),
                        singleLine=true
                    )
                    Spacer(Modifier.width(8.dp))
                    FilledIconButton(onClick={
                        if(replyText.isBlank()) return@FilledIconButton
                        val t=replyText; replyText=""
                        scope.launch{ try{ api.replyStory(cur.id, mapOf("text" to t)) } catch(e: Exception){} }
                    }){ Icon(Icons.Default.Send, null) }
                }
                Spacer(Modifier.height(8.dp))
                Row{ if(idx>0) TextButton(onClick={idx--}){ Text("Назад", color=Color.White) }; Spacer(Modifier.weight(1f)); if(idx < stories.size-1) TextButton(onClick={idx++}){ Text("Далее", color=Color.White) } else TextButton(onClick=onClose){ Text("Закрыть", color=Color.White) } }
            }
            // крестик сверху
            IconButton(onClick=onClose, modifier=Modifier.align(Alignment.TopEnd).padding(12.dp)){ Text("✕", color=Color.White, style=MaterialTheme.typography.titleLarge) }
        }
    }
    if(showAddPoll){
        var q by remember{ mutableStateOf("") }; var o1 by remember{ mutableStateOf("") }; var o2 by remember{ mutableStateOf("") }; var o3 by remember{ mutableStateOf("") }; var o4 by remember{ mutableStateOf("") }
        AlertDialog(onDismissRequest={ showAddPoll=false }, title={ Text("Опрос в истории 📊") }, text={
            Column{ OutlinedTextField(value=q, onValueChange={q=it}, label={Text("Вопрос")}, singleLine=true)
                OutlinedTextField(value=o1, onValueChange={o1=it}, label={Text("Вариант 1")}, singleLine=true)
                OutlinedTextField(value=o2, onValueChange={o2=it}, label={Text("Вариант 2")}, singleLine=true)
                OutlinedTextField(value=o3, onValueChange={o3=it}, label={Text("Вариант 3")}, singleLine=true)
                OutlinedTextField(value=o4, onValueChange={o4=it}, label={Text("Вариант 4 (опц.)")}, singleLine=true) }
        }, confirmButton={ TextButton(onClick={ val opts=listOf(o1,o2,o3,o4).filter{it.isNotBlank()}; if(q.isNotBlank()&&opts.size>=2){ scope.launch{ try{ api.createStoryPoll(cur.id, mapOf("question" to q, "options" to opts)); loadPoll() } catch(e: Exception){} }; showAddPoll=false } }){ Text("Создать") } }, dismissButton={ TextButton(onClick={ showAddPoll=false }){ Text("Отмена") } })
    }
}
private fun formatStoryTime(ms:Long): String = "${(System.currentTimeMillis()-ms)/1000/60}м назад"
