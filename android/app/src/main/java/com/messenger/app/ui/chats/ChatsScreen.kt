package com.messenger.app.ui.chats

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.messenger.app.data.local.ChatSettingsManager
import com.messenger.app.data.local.PinnedChatsManager
import com.messenger.app.data.local.SessionManager
import com.messenger.app.data.remote.ApiFactory
import com.messenger.app.data.remote.ApiService
import com.messenger.app.data.remote.SocketManager
import com.messenger.app.data.remote.dto.ChatDto
import com.messenger.app.data.remote.dto.StoryFeedDto
import com.messenger.app.ui.common.CaduceiBottomNav
import com.messenger.app.ui.common.CaduceiTab
import com.messenger.app.ui.components.BrandMark
import com.messenger.app.ui.components.CaduceiAvatar
import com.messenger.app.ui.components.VerifiedBadge
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ChatsScreen(
    api: ApiService,
    socket: SocketManager,
    session: SessionManager,
    onOpenChat: (Int) -> Unit,
    onOpenFolders: () -> Unit = {},
    onOpenBots: () -> Unit = {},
    onOpenPremium: () -> Unit = {},
    onOpenReports: () -> Unit = {},
    onOpenVerification: () -> Unit = {},
    onOpenProfile: () -> Unit = {},
    onOpenGroupCreate: () -> Unit = {},
    onOpenChannelCreate: () -> Unit = {},
    onLogout: () -> Unit = {}
) {
    var chats by remember { mutableStateOf<List<ChatDto>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    var query by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("Все") }
    var showSearchDialog by remember { mutableStateOf(false) }
    var searchQ by remember { mutableStateOf("") }
    var searchResults by remember { mutableStateOf(emptyList<com.messenger.app.data.remote.dto.UserDto>()) }
    var stories by remember { mutableStateOf<List<StoryFeedDto>>(emptyList()) }
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    val pinnedManager = remember(ctx) { PinnedChatsManager(ctx) }
    val pinnedIds by pinnedManager.pinnedFlow.collectAsState(initial = emptySet())
    val chatSettings = remember(ctx) { ChatSettingsManager(ctx) }
    val mutedIds by chatSettings.mutedFlow.collectAsState(initial = emptySet())
    val archivedIds by chatSettings.archivedFlow.collectAsState(initial = emptySet())
    var searchActive by remember { mutableStateOf(false) }
    var deleteConfirm by remember { mutableStateOf<ChatDto?>(null) }
    suspend fun refresh() {
        try { chats = api.chats() } catch (_: Exception) {} finally { loading = false }
        try { stories = api.storiesFeed() } catch (_: Exception) {}
    }
    // синхронизируем бейдж на иконке с сервером
    LaunchedEffect(chats) {
        try {
            val total = chats.sumOf { it.unread }
            com.messenger.app.data.local.BadgeHelper.apply(ctx, total)
        } catch (_: Exception) {}
    }
    LaunchedEffect(Unit) { refresh() }
    LaunchedEffect(Unit) { socket.chatUpdated.collect { refresh() } }
    LaunchedEffect(searchQ) {
        if (searchQ.length >= 2) try { searchResults = api.searchUsers(searchQ) } catch (_: Exception) {} else searchResults = emptyList()
    }

    val filters = listOf("Все", "Личные", "Группы", "Непрочитанные", "Архив")
    val filtered = remember(chats, query, filter, pinnedIds) {
        var list = chats
        if (query.isNotBlank()) {
            list = list.filter { (it.title ?: "").contains(query, true) || (it.lastText ?: "").contains(query, true) || (it.otherUser?.username ?: "").contains(query, true) }
        } else {
            list = when (filter) {
                "Личные" -> list.filter { it.type == "direct" && it.id !in archivedIds }
                "Группы" -> list.filter { (it.type == "group" || it.type == "channel") && it.id !in archivedIds }
                "Непрочитанные" -> list.filter { it.unread > 0 && it.id !in archivedIds }
                "Архив" -> list.filter { it.id in archivedIds }
                else -> list.filter { it.id !in archivedIds }
            }
        }
        list.sortedWith(compareByDescending<ChatDto> { pinnedIds.contains(it.id) }.thenByDescending { it.lastAt ?: 0 })
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
                Row(
                    modifier = Modifier.fillMaxWidth().statusBarsPadding().height(60.dp).padding(horizontal = 18.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (searchActive) {
                        IconButton(onClick = { searchActive=false; query="" }) { Icon(Icons.Default.ArrowBack, null, tint = Color(0xFF655E6D)) }
                        OutlinedTextField(
                            value = query, onValueChange = { query = it },
                            placeholder = { Text("Поиск чатов…", fontSize = 13.sp) },
                            singleLine = true, modifier = Modifier.weight(1f),
                            shape = RoundedCornerShape(12.dp),
                            colors = OutlinedTextFieldDefaults.colors(focusedBorderColor = MaterialTheme.colorScheme.primary, unfocusedBorderColor = Color.Transparent, focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant, unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant),
                            textStyle = androidx.compose.ui.text.TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium)
                        )
                        if (query.isNotEmpty()) IconButton(onClick = { query="" }) { Icon(Icons.Default.Close, null, tint = Color(0xFF8C8791), modifier = Modifier.size(18.dp)) }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            BrandMark(30.dp)
                            Spacer(Modifier.width(9.dp))
                            Text("Caducei", fontWeight = FontWeight.ExtraBold, fontSize = 19.sp, color = MaterialTheme.colorScheme.onSurface)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            IconButton(onClick = { searchActive = true }) { Icon(Icons.Default.Search, contentDescription="Поиск", tint = Color(0xFF655E6D)) }
                            IconButton(onClick = { onOpenProfile() }) { Icon(Icons.Default.Person, null, tint = Color(0xFF655E6D)) }
                        }
                    }
                }
                if (archivedIds.isNotEmpty()) {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Архив: ${archivedIds.size}", fontSize = 12.sp, color = Color(0xFF9B96A0), fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                        TextButton(onClick = { filter = if (filter=="Архив") "Все" else "Архив" }) { Text(if (filter=="Архив") "Все" else "Показать", fontSize = 12.sp) }
                    }
                }
            }
        },
        snackbarHost = { SnackbarHost(snackbarHostState) },
        floatingActionButton = {
            var fabMenu by remember { mutableStateOf(false) }
            Box {
                FloatingActionButton(
                    onClick = { fabMenu = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = Color.White,
                    shape = RoundedCornerShape(19.dp),
                    modifier = Modifier.size(54.dp)
                ) { Icon(Icons.Default.Add, null) }
                DropdownMenu(expanded = fabMenu, onDismissRequest = { fabMenu = false }) {
                    DropdownMenuItem(text = { Text("Новый чат") }, onClick = { fabMenu = false; showSearchDialog = true })
                    DropdownMenuItem(text = { Text("Новая группа") }, onClick = { fabMenu = false; onOpenGroupCreate() })
                    DropdownMenuItem(text = { Text("Новый канал") }, onClick = { fabMenu = false; onOpenChannelCreate() })
                }
            }
        },
        bottomBar = {
            Column {
                Divider(color = MaterialTheme.colorScheme.outlineVariant, thickness = 1.dp)
                CaduceiBottomNav(current = CaduceiTab.Chats, onSelect = {
                    when (it) {
                        CaduceiTab.Calls -> onOpenFolders()
                        CaduceiTab.Contacts -> onOpenBots()
                        CaduceiTab.Settings -> onOpenProfile()
                        else -> {}
                    }
                })
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Spacer(Modifier.height(8.dp))
            // chips
            Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                filters.forEach { f ->
                    val sel = filter == f
                    FilterChip(
                        selected = sel,
                        onClick = { filter = f },
                        label = { Text(f, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primary,
                            selectedLabelColor = Color.White,
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = Color(0xFF716B77)
                        ),
                        border = FilterChipDefaults.filterChipBorder(enabled = true, selected = sel, borderColor = MaterialTheme.colorScheme.outlineVariant, selectedBorderColor = MaterialTheme.colorScheme.primary)
                    )
                }
            }
            Spacer(Modifier.height(12.dp))
            // chat list card
            Surface(shape = RoundedCornerShape(topStart = 22.dp, topEnd = 22.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxSize()) {
                when {
                    loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MaterialTheme.colorScheme.primary) }
                    filtered.isEmpty() -> Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Пока нет чатов", fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                            Text("Нажмите + чтобы начать", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                    else -> LazyColumn(modifier = Modifier.fillMaxSize()) {
                        items(filtered, key = { it.id }) { chat ->
                            val isPinned = chat.id in pinnedIds
                            val isMuted = chat.id in mutedIds
                            val isArchived = chat.id in archivedIds
                            ChatRowCaducei(
                                chat = chat,
                                isPinned = isPinned,
                                isMuted = isMuted,
                                isArchived = isArchived,
                                pinnedTotal = pinnedIds.size,
                                onClick = { onOpenChat(chat.id) },
                                onTogglePin = {
                                    scope.launch {
                                        if (pinnedIds.size >= 5 && !isPinned) snackbarHostState.showSnackbar("Можно закрепить только 5 чатов")
                                        else pinnedManager.toggle(chat.id, isPinned)
                                    }
                                },
                                onToggleMute = { scope.launch { chatSettings.toggleMute(chat.id, isMuted); snackbarHostState.showSnackbar(if (isMuted) "Уведомления включены" else "Чат заглушён") } },
                                onToggleArchive = { scope.launch { chatSettings.toggleArchive(chat.id, isArchived) } },
                                onMarkRead = { scope.launch { try { val lastId = chat.lastAt?.toInt() ?: chat.id; api.markRead(chat.id, mapOf("lastId" to lastId)); if (chat.unread>0) refresh(); snackbarHostState.showSnackbar("Отмечено прочитанным") } catch(_:Exception){} } },
                                onMarkUnread = { scope.launch { try { api.markRead(chat.id, mapOf("lastId" to 0)); refresh(); snackbarHostState.showSnackbar("Отмечено непрочитанным") } catch(_:Exception){} } },
                                onDelete = { deleteConfirm = chat }
                            )
                            Divider(color = Color(0xFFF2F0F3), thickness = 1.dp, modifier = Modifier.padding(start = 68.dp))
                        }
                    }
                }
            }
        }
    }

    if (deleteConfirm != null) {
        val dc = deleteConfirm!!
        AlertDialog(
            onDismissRequest = { deleteConfirm = null },
            title = { Text("Удалить чат?", fontWeight = FontWeight.Bold) },
            text = { Text("Удалить \"${dc.title ?: "Чат #${dc.id}"}\"? Для владельца чат удалится у всех, для участника — выйдете из чата.") },
            confirmButton = { TextButton(onClick = {
                val id = dc.id; deleteConfirm = null
                scope.launch { try { api.deleteChat(id); refresh(); snackbarHostState.showSnackbar("Чат удалён") } catch(e:Exception){ snackbarHostState.showSnackbar(e.message ?: "Ошибка удаления") } }
            }) { Text("Удалить", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { deleteConfirm = null }) { Text("Отмена") } }
        )
    }

    if (showSearchDialog) {
        AlertDialog(
            onDismissRequest = { showSearchDialog = false },
            title = { Text("Новый чат") },
            text = {
                Column {
                    OutlinedTextField(value = searchQ, onValueChange = { searchQ = it }, placeholder = { Text("Поиск пользователей...") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(8.dp))
                    if (searchResults.isNotEmpty()) {
                        Column {
                            searchResults.take(6).forEach { u ->
                                ListItem(
                                    headlineContent = { Text(u.displayName) },
                                    supportingContent = { Text("@${u.username}") },
                                    leadingContent = { CaduceiAvatar(url = u.avatarUrl?.let { ApiFactory.fileUrl(it) }, fallback = u.displayName.take(1), size = 40.dp) },
                                    trailingContent = {
                                        FilledTonalButton(onClick = {
                                            scope.launch {
                                                try {
                                                    val r = api.createDirect(mapOf("userId" to u.id))
                                                    showSearchDialog = false; searchQ = ""; searchResults = emptyList()
                                                    refresh()
                                                    onOpenChat(r["id"]!!)
                                                } catch (_: Exception) {}
                                            }
                                        }) { Text("Чат") }
                                    },
                                    modifier = Modifier.clickable {}
                                )
                            }
                        }
                    } else if (searchQ.length >= 2) Text("Ничего не найдено", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { TextButton(onClick = { showSearchDialog = false }) { Text("Закрыть") } }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun ChatRowCaducei(
    chat: ChatDto, isPinned: Boolean, isMuted: Boolean = false, isArchived: Boolean = false, pinnedTotal: Int = 0,
    onClick: () -> Unit, onTogglePin: () -> Unit,
    onToggleMute: () -> Unit = {}, onToggleArchive: () -> Unit = {}, onMarkRead: () -> Unit = {}, onMarkUnread: () -> Unit = {}, onDelete: () -> Unit = {}
) {
    var showMenu by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = { showMenu = true }).padding(horizontal = 8.dp, vertical = 4.dp).clip(RoundedCornerShape(14.dp)).padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box {
            val avatarUrlForRow = chat.avatarUrl ?: chat.otherUser?.avatarUrl
            CaduceiAvatar(url = avatarUrlForRow?.let { ApiFactory.fileUrl(it) }, fallback = (chat.title ?: chat.otherUser?.displayName ?: "#").take(1).uppercase(), size = 48.dp, showOnline = chat.otherUser?.online == true)
            if (chat.otherUser?.online == true) {
                // online dot already in avatar component but keep
            }
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(chat.title ?: "Чат #${chat.id}", fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, false), color = if (isArchived) Color(0xFF9B96A0) else MaterialTheme.colorScheme.onSurface)
                if (chat.otherUser?.isVerified == true) { Spacer(Modifier.width(4.dp)); VerifiedBadge(badge = chat.otherUser.verifiedBadge, size = 13.dp) }
                if (chat.isEncrypted) { Spacer(Modifier.width(4.dp)); Icon(Icons.Default.Lock, null, tint = Color(0xFF7561A8), modifier = Modifier.size(13.dp)) }
                if (isMuted) { Spacer(Modifier.width(4.dp)); Icon(Icons.Default.NotificationsOff, null, tint = Color(0xFF9B96A0), modifier = Modifier.size(13.dp)) }
                if (isArchived) { Spacer(Modifier.width(4.dp)); Icon(Icons.Default.Archive, null, tint = Color(0xFF9B96A0), modifier = Modifier.size(13.dp)) }
                Spacer(Modifier.width(6.dp))
                Text(chat.lastAt?.let { SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(it)) } ?: "", fontSize = 11.sp, color = Color(0xFF8E8798), fontWeight = FontWeight.Medium)
            }
            Spacer(Modifier.height(5.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = chat.lastText ?: when (chat.lastType) {
                        "voice" -> "Голосовое сообщение · 0:18"
                        "image" -> "Фото · изображение"
                        "file" -> "Файл"
                        else -> "Начните общение"
                    },
                    fontSize = 13.sp, color = Color(0xFF706B77), fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(6.dp))
                if (chat.unread > 0) {
                    Box(modifier = Modifier.clip(RoundedCornerShape(9.dp)).background(if (isMuted) Color(0xFF9B96A0) else MaterialTheme.colorScheme.primary).padding(horizontal = 5.dp, vertical = 2.dp), contentAlignment = Alignment.Center) {
                        Text(if (chat.unread > 99) "99+" else chat.unread.toString(), color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                } else if (isPinned) {
                    Icon(Icons.Default.PushPin, null, tint = if (isArchived) Color(0xFFB0ABB5) else Color(0xFF7561A8), modifier = Modifier.size(16.dp))
                } else if (isMuted) {
                    Icon(Icons.Default.NotificationsOff, null, tint = Color(0xFFB0ABB5), modifier = Modifier.size(14.dp))
                }
            }
        }
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            DropdownMenuItem(text = { Text("Открыть") }, leadingIcon = { Icon(Icons.Default.Chat, null, modifier = Modifier.size(18.dp)) }, onClick = { showMenu=false; onClick() })
            DropdownMenuItem(text = { Text(if (isPinned) "Открепить" else "Закрепить") }, leadingIcon = { Icon(Icons.Default.PushPin, null, modifier = Modifier.size(18.dp)) }, onClick = { showMenu = false; onTogglePin() })
            DropdownMenuItem(
                text = { Text(if (isMuted) "Включить уведомления" else "Выключить уведомления") },
                leadingIcon = { Icon(if (isMuted) Icons.Default.NotificationsActive else Icons.Default.NotificationsOff, null, modifier = Modifier.size(18.dp)) },
                onClick = { showMenu=false; onToggleMute() }
            )
            if (chat.unread > 0) DropdownMenuItem(text = { Text("Отметить прочитанным") }, leadingIcon = { Icon(Icons.Default.DoneAll, null, modifier = Modifier.size(18.dp)) }, onClick = { showMenu=false; onMarkRead() })
            else DropdownMenuItem(text = { Text("Отметить непрочитанным") }, leadingIcon = { Icon(Icons.Default.Drafts, null, modifier = Modifier.size(18.dp)) }, onClick = { showMenu=false; onMarkUnread() })
            DropdownMenuItem(text = { Text(if (isArchived) "Разархивировать" else "Архивировать") }, leadingIcon = { Icon(Icons.Default.Archive, null, modifier = Modifier.size(18.dp)) }, onClick = { showMenu=false; onToggleArchive() })
            DropdownMenuItem(text = { Text("Удалить", color = MaterialTheme.colorScheme.error) }, leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp)) }, onClick = { showMenu=false; onDelete() })
            DropdownMenuItem(text = { Text("Закреплено: $pinnedTotal/5", color = Color(0xFF99929F), fontSize = 11.sp) }, onClick = {})
        }
    }
}
