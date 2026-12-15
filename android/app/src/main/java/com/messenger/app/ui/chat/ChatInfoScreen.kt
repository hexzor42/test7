package com.messenger.app.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.messenger.app.data.local.ChatSettingsManager
import com.messenger.app.data.remote.ApiFactory
import com.messenger.app.data.remote.ApiService
import com.messenger.app.data.remote.dto.ChatDetailDto
import com.messenger.app.data.remote.dto.MessageDto
import com.messenger.app.ui.components.CaduceiAvatar
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatInfoScreen(chatId: Int, api: ApiService, onBack: ()->Unit, onOpenUser:(Int)->Unit, onOpenChat:(Int)->Unit) {
    var detail by remember { mutableStateOf<ChatDetailDto?>(null) }
    var messages by remember { mutableStateOf<List<MessageDto>>(emptyList()) }
    var tab by remember { mutableStateOf(0) } // 0 участники 1 медиа 2 файлы 3 ссылки
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val chatSettings = remember(ctx) { ChatSettingsManager(ctx) }
    val mutedIds by chatSettings.mutedFlow.collectAsState(initial = emptySet())
    val archivedIds by chatSettings.archivedFlow.collectAsState(initial = emptySet())
    val isMuted = mutedIds.contains(chatId)
    val isArchived = archivedIds.contains(chatId)
    var err by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(chatId) {
        try { detail = api.chatDetail(chatId) } catch(e:Exception){ err = e.message }
        try { messages = api.messages(chatId, limit = 100) } catch(_:Exception){}
    }

    val tabs = listOf("Участники", "Медиа", "Файлы", "Ссылки")

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Информация", fontWeight = FontWeight.Bold, fontSize = 17.sp) },
                navigationIcon = { IconButton(onClick = onBack){ Icon(Icons.Default.ArrowBack, null) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { pad ->
        if (detail == null) {
            Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) {
                if (err != null) Text(err!!, color = Color(0xFFB96467), fontSize = 13.sp) else CircularProgressIndicator()
            }
            return@Scaffold
        }
        val d = detail!!
        LazyColumn(Modifier.padding(pad).fillMaxSize(), contentPadding = PaddingValues(bottom = 16.dp)) {
            item {
                Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface).padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    CaduceiAvatar(url = d.avatarUrl?.let{ ApiFactory.fileUrl(it) }, fallback = (d.title ?: "Чат").take(1), size = 84.dp, isMuted = isMuted, isArchived = isArchived)
                    Spacer(Modifier.height(12.dp))
                    Text(d.title ?: "Чат #${d.id}", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Spacer(Modifier.height(4.dp))
                    val sub = when(d.type){ "direct" -> d.members.firstOrNull{ it.id != d.ownerId }?.let{ "@${it.username}" } ?: "Личный чат"; "group" -> "Группа • ${d.members.size} участников"; "channel" -> "Канал • ${d.members.size} подписчиков"; else -> d.type }
                    Text(sub, fontSize = 12.sp, color = Color(0xFF9B96A0), fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        // mute toggle
                        FilledTonalButton(onClick = { scope.launch{ chatSettings.toggleMute(chatId, isMuted) } }, shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.filledTonalButtonColors(containerColor = if(isMuted) Color(0xFFEEEAF5) else MaterialTheme.colorScheme.surfaceVariant)) {
                            Icon(if(isMuted) Icons.Default.NotificationsOff else Icons.Default.Notifications, null, modifier=Modifier.size(18.dp), tint = Color(0xFF7561A8))
                            Spacer(Modifier.width(6.dp)); Text(if(isMuted) "Вкл. звук" else "Без звука", fontSize=12.sp, fontWeight=FontWeight.Bold)
                        }
                        FilledTonalButton(onClick = { scope.launch{ chatSettings.toggleArchive(chatId, isArchived) } }, shape = RoundedCornerShape(14.dp)) {
                            Icon(Icons.Default.Archive, null, modifier=Modifier.size(18.dp)); Spacer(Modifier.width(6.dp)); Text(if(isArchived) "Раз-архив" else "Архив", fontSize=12.sp)
                        }
                    }
                }
                Divider()
            }
            item {
                ScrollableTabRow(selectedTabIndex = tab, containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.primary) {
                    tabs.forEachIndexed { idx, t -> Tab(selected = tab==idx, onClick={tab=idx}, text={ Text(t, fontSize=13.sp, fontWeight=FontWeight.Bold)} ) }
                }
                Spacer(Modifier.height(8.dp))
            }
            when(tab) {
                0 -> {
                    val mediaMsgs = messages.filter{ it.type=="image" || it.type=="video" }
                    // quick stats
                    item {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StatChip(label="Сообщений", value = messages.size.toString(), modifier=Modifier.weight(1f))
                            StatChip(label="Медиа", value = mediaMsgs.size.toString(), modifier=Modifier.weight(1f))
                            StatChip(label="Файлов", value = messages.count{ it.type=="file" }.toString(), modifier=Modifier.weight(1f))
                        }
                    }
                    items(d.members, key={it.id}) { m ->
                        val isMe = false // we don't have meId here easily, use owner check
                        ListItem(
                            headlineContent = { Text(m.displayName, fontWeight = FontWeight.SemiBold, fontSize = 14.sp) },
                            supportingContent = { Text("@${m.username} • ${m.role}" + if(m.online) " • в сети" else "", fontSize=12.sp, color=Color(0xFF8E8894)) },
                            leadingContent = { CaduceiAvatar(url=m.avatarUrl?.let{ ApiFactory.fileUrl(it)}, fallback=m.displayName.take(1), size=44.dp, isMuted=false, isArchived=false) },
                            trailingContent = {
                                IconButton(onClick={ onOpenUser(m.id) }) { Icon(Icons.Default.Person, null, tint=Color(0xFF7561A8)) }
                            },
                            modifier = Modifier.clickable{ onOpenUser(m.id) }
                        )
                        Divider(color=Color(0xFFF3F1F4))
                    }
                    if (d.type != "direct") {
                        item {
                            Spacer(Modifier.height(8.dp))
                            // add member (owner or any member allowed per server)
                            var showAdd by remember { mutableStateOf(false) }
                            if (showAdd) {
                                AddMemberSheet(chatId=chatId, api=api, onAdded={ scope.launch{ detail = try{ api.chatDetail(chatId)}catch(_:Exception){d} } ; showAdd=false }, onDismiss={ showAdd=false })
                            }
                            OutlinedButton(onClick={ showAdd=true }, modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp), shape=RoundedCornerShape(12.dp)) {
                                Icon(Icons.Default.PersonAdd, null, modifier=Modifier.size(16.dp)); Spacer(Modifier.width(8.dp)); Text("Добавить участника", fontWeight=FontWeight.Bold, fontSize=13.sp)
                            }
                            Spacer(Modifier.height(8.dp))
                            // leave / delete
                            OutlinedButton(onClick={
                                scope.launch{
                                    try{
                                        api.deleteChat(chatId); onBack()
                                    }catch(e:Exception){ err = e.message }
                                }
                            }, modifier=Modifier.fillMaxWidth().padding(horizontal=16.dp), shape=RoundedCornerShape(12.dp), colors=ButtonDefaults.outlinedButtonColors(contentColor=Color(0xFFB96467))) {
                                Icon(Icons.Default.ExitToApp, null, modifier=Modifier.size(16.dp)); Spacer(Modifier.width(8.dp)); Text(if(d.ownerId==d.members.firstOrNull()?.id) "Удалить чат" else "Выйти из чата", fontSize=13.sp)
                            }
                        }
                    }
                }
                1 -> {
                    val media = messages.filter{ it.type=="image" || it.fileUrl!=null && (it.type=="image"||it.type=="video") }
                    if (media.isEmpty()) {
                        item { Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment=Alignment.Center){ Text("Нет медиа", color=Color(0xFF9B96A0), fontSize=13.sp)} }
                    } else {
                        item {
                            LazyVerticalGrid(columns= GridCells.Fixed(3), modifier=Modifier.height( ( (media.size+2)/3 * 110).dp ).padding(horizontal=8.dp), verticalArrangement=Arrangement.spacedBy(4.dp), horizontalArrangement=Arrangement.spacedBy(4.dp)) {
                                items(media) { msg ->
                                    val url = msg.fileUrl?.let{ ApiFactory.fileUrl(it)} ?: ""
                                    Box(Modifier.size(110.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFFEEEAF5)).clickable{/* preview */}, contentAlignment=Alignment.Center) {
                                        if (url.isNotEmpty()) AsyncImage(model=url, contentDescription=null, modifier=Modifier.fillMaxSize(), contentScale=ContentScale.Crop) else Icon(Icons.Default.Image, null, tint=Color(0xFF9B96A0))
                                        if (msg.type=="video") Icon(Icons.Default.PlayCircle, null, tint=Color.White, modifier=Modifier.size(28.dp).background(Color.Black.copy(0.4f), CircleShape).padding(4.dp))
                                    }
                                }
                            }
                        }
                    }
                }
                2 -> {
                    val files = messages.filter{ it.type=="file" || (it.fileUrl!=null && it.type !in listOf("image","video","text","voice")) }
                    if (files.isEmpty()) item{ Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment=Alignment.Center){ Text("Нет файлов", color=Color(0xFF9B96A0), fontSize=13.sp)} }
                    else items(files, key={it.id}) { msg ->
                        ListItem(
                            headlineContent = { Text(msg.text ?: msg.fileUrl?.substringAfterLast("/") ?: "Файл", maxLines=1, overflow=TextOverflow.Ellipsis, fontSize=13.sp, fontWeight=FontWeight.Medium) },
                            supportingContent = { Text("#${msg.id} • ${msg.createdAt}", fontSize=11.sp, color=Color(0xFF9B96A0)) },
                            leadingContent = { Box(Modifier.size(38.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFFEEEAF5)), contentAlignment=Alignment.Center){ Icon(Icons.Default.InsertDriveFile, null, tint=Color(0xFF7561A8), modifier=Modifier.size(18.dp)) } },
                            modifier = Modifier.clickable{}
                        )
                    }
                }
                3 -> {
                    val links = messages.filter{ it.text?.contains("http") == true }
                    if (links.isEmpty()) item{ Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment=Alignment.Center){ Text("Нет ссылок", color=Color(0xFF9B96A0), fontSize=13.sp)} }
                    else items(links, key={it.id}) { msg ->
                        val url = Regex("https?://\\S+").find(msg.text!!)?.value ?: msg.text!!
                        ListItem(
                            headlineContent = { Text(url, maxLines=2, overflow=TextOverflow.Ellipsis, fontSize=12.sp, color=Color(0xFF7561A8), fontWeight=FontWeight.Medium) },
                            supportingContent = { Text(msg.text!!.take(80), maxLines=1, fontSize=11.sp, color=Color(0xFF8E8894)) },
                            leadingContent = { Icon(Icons.Default.Link, null, tint=Color(0xFF7561A8)) },
                            modifier = Modifier.clickable{}
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun StatChip(label:String, value:String, modifier: Modifier = Modifier){
    Surface(shape=RoundedCornerShape(12.dp), color=Color(0xFFF1EDF6), modifier=modifier) {
        Column(Modifier.padding(10.dp), horizontalAlignment=Alignment.CenterHorizontally){
            Text(value, fontWeight=FontWeight.ExtraBold, fontSize=16.sp, color=Color(0xFF7561A8))
            Text(label, fontSize=10.sp, color=Color(0xFF9B96A0), fontWeight=FontWeight.Medium)
        }
    }
}

@Composable
private fun AddMemberSheet(chatId:Int, api:ApiService, onAdded:()->Unit, onDismiss:()->Unit){
    var q by remember{ mutableStateOf("") }
    var res by remember{ mutableStateOf<List<com.messenger.app.data.remote.dto.UserDto>>(emptyList()) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(q){ if(q.length>=2) try{ res = api.searchUsers(q)}catch(_:Exception){} else res=emptyList() }
    AlertDialog(onDismissRequest=onDismiss, title={Text("Добавить участника", fontWeight=FontWeight.Bold)}, text={
        Column{
            OutlinedTextField(value=q, onValueChange={q=it}, placeholder={Text("Поиск @username", fontSize=13.sp)}, singleLine=true, modifier=Modifier.fillMaxWidth(), shape=RoundedCornerShape(12.dp))
            Spacer(Modifier.height(8.dp))
            LazyColumn(modifier=Modifier.heightIn(max=200.dp)){
                items(res, key={it.id}){ u ->
                    ListItem(headlineContent={Text(u.displayName, fontSize=13.sp, fontWeight=FontWeight.SemiBold)}, supportingContent={Text("@${u.username}", fontSize=11.sp)}, leadingContent={ CaduceiAvatar(url=u.avatarUrl?.let{ApiFactory.fileUrl(it)}, fallback=u.displayName.take(1), size=36.dp, isMuted=false, isArchived=false)}, trailingContent={
                        TextButton(onClick={
                            scope.launch{
                                try{ api.addMember(chatId, mapOf("userId" to u.id)); onAdded() }catch(e:Exception){}
                            }
                        }){ Text("Добавить", fontSize=12.sp, fontWeight=FontWeight.Bold)}
                    })
                }
            }
        }
    }, confirmButton={ TextButton(onClick=onDismiss){ Text("Закрыть")} }, dismissButton={})
}
