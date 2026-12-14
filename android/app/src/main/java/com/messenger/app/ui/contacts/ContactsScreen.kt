package com.messenger.app.ui.contacts

import androidx.compose.foundation.background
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.messenger.app.data.remote.ApiService
import com.messenger.app.ui.common.CaduceiBottomNav
import com.messenger.app.ui.common.CaduceiTab
import com.messenger.app.ui.components.BrandMark
import com.messenger.app.ui.components.CaduceiAvatar
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(api: ApiService, onOpenChat: (Int) -> Unit, onBack: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var users by remember { mutableStateOf(emptyList<com.messenger.app.data.remote.dto.UserDto>()) }
    val scope = rememberCoroutineScope()
    // load recent via search empty? we will search when typing
    var allUsers by remember { mutableStateOf(emptyList<com.messenger.app.data.remote.dto.UserDto>()) }
    LaunchedEffect(query) {
        if (query.length >= 2) try { users = api.searchUsers(query) } catch (_: Exception) {}
        else users = emptyList()
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
                Row(modifier = Modifier.fillMaxWidth().statusBarsPadding().height(60.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically) { BrandMark(30.dp); Spacer(Modifier.width(9.dp)); Text("Caducei", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp) }
                    IconButton(onClick = {}) { Icon(Icons.Default.Add, null) }
                }
            }
        },
        bottomBar = {
            Column {
                Divider(color = MaterialTheme.colorScheme.outlineVariant)
                CaduceiBottomNav(current = CaduceiTab.Contacts, onSelect = { onBack() })
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 19.dp, vertical = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Column { Text("Контакты", fontSize = 24.sp, fontWeight = FontWeight.Bold); Text("Люди, с которыми вы на связи", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }
            }
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp).clip(RoundedCornerShape(14.dp)).background(Color(0xFFF0EEF2)).padding(horizontal = 13.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Search, null, tint = Color(0xFF8E8995), modifier = Modifier.size(17.dp)); Spacer(Modifier.width(9.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text("Имя или имя пользователя", color = Color(0xFF8E8995), fontSize = 13.sp)
                    OutlinedTextField(value = query, onValueChange = { query = it }, placeholder = {}, colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent), modifier = Modifier.fillMaxWidth(), singleLine = true)
                }
            }
            Spacer(Modifier.height(12.dp))
            Surface(shape = RoundedCornerShape(19.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                Column(Modifier.padding(8.dp)) {
                    Text("Недавно в сети", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF948E9A), modifier = Modifier.padding(8.dp))
                    if (users.isEmpty() && query.isEmpty()) {
                        Text("Начните поиск, чтобы найти людей", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(12.dp))
                    } else {
                        users.forEach { u ->
                            Row(modifier = Modifier.fillMaxWidth().padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                CaduceiAvatar(url = u.avatarUrl?.let { com.messenger.app.data.remote.ApiFactory.fileUrl(it) }, fallback = u.displayName.take(1), size = 40.dp, showOnline = u.online)
                                Spacer(Modifier.width(11.dp))
                                Column(Modifier.weight(1f)) { Text(u.displayName, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text(if (u.online) "в сети" else "был(а) недавно", fontSize = 10.5.sp, color = Color(0xFF918B97)) }
                                FilledTonalIconButton(onClick = {
                                    scope.launch {
                                        try {
                                            val r = api.createDirect(mapOf("userId" to u.id))
                                            onOpenChat(r["id"]!!)
                                        } catch (_: Exception) {}
                                    }
                                }, shape = RoundedCornerShape(12.dp)) { Icon(Icons.Default.ChatBubble, null, modifier = Modifier.size(17.dp)) }
                            }
                            Divider(color = Color(0xFFF2F0F3))
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Пригласить в Caducei", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF948E9A), modifier = Modifier.padding(8.dp))
                    Row(modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Color(0xFFF7F4FA)).padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) { Text("＋", color = MaterialTheme.colorScheme.primary) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) { Text("Поделиться приглашением", fontWeight = FontWeight.SemiBold, fontSize = 12.sp); Text("Отправьте ссылку удобным способом", fontSize = 10.sp, color = Color(0xFF99939E)) }
                        Text("›", color = Color(0xFFB0ABB5), fontSize = 19.sp)
                    }
                }
            }
        }
    }
}
