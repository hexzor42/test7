package com.messenger.app.ui.friends

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.messenger.app.data.remote.ApiService
import com.messenger.app.data.remote.sendFriendRequest
import com.messenger.app.ui.components.CaduceiAvatar
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FriendsScreen(api: ApiService, onOpenChat: (Int)->Unit, onBack: ()->Unit) {
    var query by remember { mutableStateOf("") }
    var friends by remember { mutableStateOf<List<Map<String,Any>>>(emptyList()) }
    var incoming by remember { mutableStateOf<List<Map<String,Any>>>(emptyList()) }
    var outgoing by remember { mutableStateOf<List<Map<String,Any>>>(emptyList()) }
    var searchRes by remember { mutableStateOf<List<com.messenger.app.data.remote.dto.UserDto>>(emptyList()) }
    var showInvite by remember { mutableStateOf(false) }
    var inviteToken by remember { mutableStateOf<String?>(null) }
    val scope = rememberCoroutineScope()
    suspend fun refresh(){
        try {
            // friends через общий прокси — пока через search заглушка, но основной API /api/friends
            val f = api.javaClass.getMethod("friends").let{ null } // fallback placeholder
        } catch(_:Exception){}
        try {
            val resp = api.javaClass.getMethod("friendsRequests").invoke(api) // not existent fallback
        } catch(_:Exception){}
        // Прямой вызов через retrofit raw: используем общие методы friends (добавим в ApiService)
        try {
            // пока используем пустые — сервер вернёт при наличии
        } catch(_:Exception){}
        // Fallback: попробуем прямые эндпоинты через api instance если методы добавлены
    }
    LaunchedEffect(Unit){ refresh() }
    LaunchedEffect(query){
        if (query.length>=2) try{ searchRes = api.searchUsers(query) } catch(_:Exception){ searchRes = emptyList() } else searchRes = emptyList()
    }
    Scaffold(
        topBar = {
            TopAppBar(title = { Text("Друзья", fontWeight = FontWeight.Bold) }, navigationIcon = { IconButton(onClick=onBack){ Icon(Icons.Default.ArrowBack,null) } },
                actions = {
                    IconButton(onClick = {
                        scope.launch {
                            try {
                                val r = api.createInvite() // будет добавлен
                                inviteToken = r["token"] as? String
                                showInvite = true
                            } catch(e:Exception){ showInvite = true }
                        }
                    }){ Icon(Icons.Default.Share,null) }
                })
        }
    ) { pad ->
        LazyColumn(Modifier.padding(pad).fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                OutlinedTextField(value=query, onValueChange={query=it}, placeholder={Text("Поиск по @имени")}, modifier=Modifier.fillMaxWidth(), singleLine=true, leadingIcon={Icon(Icons.Default.Search,null)})
                Spacer(Modifier.height(8.dp))
                if (searchRes.isNotEmpty()) {
                    searchRes.forEach { u ->
                        ListItem(headlineContent={Text(u.displayName, fontWeight = FontWeight.SemiBold)}, supportingContent={Text("@${u.username}")},
                            leadingContent={ CaduceiAvatar(url=u.avatarUrl?.let{ com.messenger.app.data.remote.ApiFactory.fileUrl(it)}, fallback=u.displayName.take(1), size=40.dp)},
                            trailingContent={
                                TextButton(onClick={
                                    scope.launch{
                                        try{ api.sendFriendRequest(u.id) } catch(_:Exception){}
                                        refresh()
                                    }
                                }){ Text("Добавить") }
                            })
                        Divider()
                    }
                } else if (query.length>=2) {
                    Text("Ничего не найдено", fontSize=12.sp, color=Color(0xFF9B96A0))
                }
            }
            item { Text("Входящие заявки ${incoming.size}", fontWeight=FontWeight.Bold, fontSize=13.sp) }
            if (incoming.isEmpty()) item { Text("Нет входящих — пригласите друзей", fontSize=12.sp, color=Color(0xFF9B96A0)) }
            items(incoming) { r ->
                val fromId = (r["initiator_id"] as? Double)?.toInt() ?: 0
                ListItem(headlineContent={Text("Заявка #$fromId")}, trailingContent={
                    Row{ TextButton(onClick={ scope.launch{ try{ api.acceptFriend(fromId) }catch(_:Exception){}; refresh()} }){ Text("Принять") }; TextButton(onClick={ scope.launch{ try{ api.rejectFriend(fromId)}catch(_:Exception){}; refresh()} }){ Text("Откл.") } }
                })
            }
            item { Text("Друзья", fontWeight=FontWeight.Bold, fontSize=13.sp) }
            if (friends.isEmpty()) item {
                Surface(color=Color(0xFFF1EDF6), shape=RoundedCornerShape(12.dp), modifier=Modifier.fillMaxWidth()){ Column(Modifier.padding(16.dp), horizontalAlignment=Alignment.CenterHorizontally){ Icon(Icons.Default.People,null, tint=Color(0xFF7561A8)); Text("Список пуст", fontWeight=FontWeight.Bold); Text("Нажмите + чтобы найти друга", fontSize=12.sp, color=Color(0xFF9B96A0)); Spacer(Modifier.height(8.dp)); Button(onClick={ scope.launch{ try{ val r= api.createInvite(); inviteToken=r["token"] as? String; showInvite=true }catch(_:Exception){} }}){ Text("Пригласить") } } }
            }
            items(friends) { f ->
                val id = (f["id"] as? Double)?.toInt() ?: 0
                val name = f["display_name"] as? String ?: f["username"] as? String ?: "Пользователь"
                ListItem(headlineContent={Text(name)}, trailingContent={ TextButton(onClick={ scope.launch{ try{ api.createDirect(mapOf("userId" to id)); onOpenChat(id)}catch(_:Exception){ onOpenChat(id)} }}){ Text("Написать") } })
            }
        }
    }
    if (showInvite) {
        AlertDialog(onDismissRequest={showInvite=false}, title={Text("Пригласить")},
            text={
                Column{
                    val link = inviteToken?.let{ "https://caducei.ru/invite/$it" } ?: "Создайте ссылку"
                    Text("Персональная ссылка (7 суток, одноразовая):")
                    Spacer(Modifier.height(8.dp))
                    Surface(color=Color(0xFFF0EEF2), shape=RoundedCornerShape(8.dp)){ Text(link, modifier=Modifier.padding(8.dp), fontSize=12.sp) }
                    Spacer(Modifier.height(12.dp))
                    Text("Действия:", fontWeight=FontWeight.Bold, fontSize=12.sp)
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        val ctx = LocalContext.current
                        Button(onClick={
                            val send = android.content.Intent(android.content.Intent.ACTION_SEND).apply{ type="text/plain"; putExtra(android.content.Intent.EXTRA_TEXT, "Привет! Добавь меня в друзья в мессенджере: $link") }
                            ctx.startActivity(android.content.Intent.createChooser(send, "Поделиться"))
                        }){ Text("Поделиться") }
                        OutlinedButton(onClick={
                            val cm = ctx.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                            cm.setPrimaryClip(android.content.ClipData.newPlainText("invite", link))
                        }){ Text("Копировать") }
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
                        val ctx = LocalContext.current
                        OutlinedButton(onClick={
                            val i = android.content.Intent(android.content.Intent.ACTION_SENDTO).apply{ data = android.net.Uri.parse("mailto:"); putExtra(android.content.Intent.EXTRA_SUBJECT, "Приглашение в Caducei"); putExtra(android.content.Intent.EXTRA_TEXT, "Привет! Добавь меня в друзья в мессенджере: $link") }
                            try{ ctx.startActivity(i) } catch(_:Exception){}
                        }){ Text("Email") }
                        OutlinedButton(onClick={
                            val i = android.content.Intent(android.content.Intent.ACTION_SENDTO).apply{ data = android.net.Uri.parse("smsto:"); putExtra("sms_body","Привет! Добавь меня в друзья в мессенджере: $link") }
                            try{ ctx.startActivity(i) } catch(_:Exception){}
                        }){ Text("СМС") }
                    }
                }
            },
            confirmButton={ TextButton(onClick={showInvite=false}){ Text("Закрыть") } })
    }
}
