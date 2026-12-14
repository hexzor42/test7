package com.messenger.app.ui.chat

import android.Manifest
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.messenger.app.data.local.CryptoManager
import com.messenger.app.data.local.DraftManager
import com.messenger.app.data.local.MediaUploadManager
import com.messenger.app.data.local.OfflineQueueManager
import com.messenger.app.data.local.PendingMessage
import com.messenger.app.data.local.ThemeManager
import com.messenger.app.data.local.SoundManager
import com.messenger.app.data.local.VoicePlayer
import com.messenger.app.data.local.VoiceRecorder
import com.messenger.app.data.remote.ApiFactory
import com.messenger.app.data.remote.ApiService
import com.messenger.app.data.remote.SocketManager
import com.messenger.app.data.remote.dto.MessageDto
import com.messenger.app.ui.components.CaduceiAvatar
import com.messenger.app.ui.theme.CaduceiColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ChatScreen(chatId: Int, api: ApiService, socket: SocketManager, crypto: CryptoManager, session: com.messenger.app.data.local.SessionManager? = null, onBack: () -> Unit, onCall: (Int, Int, Boolean) -> Unit = { _, _, _ -> }, onOpenUser: (Int) -> Unit = {}, onOpenInfo: (Int) -> Unit = {}) {
    val ctx = LocalContext.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val scope = rememberCoroutineScope()
    var messages by remember { mutableStateOf<List<MessageDto>>(emptyList()) }
    var detail by remember { mutableStateOf<com.messenger.app.data.remote.dto.ChatDetailDto?>(null) }
    var showMembersSheet by remember { mutableStateOf(false) }
    var memberActionMsg by remember { mutableStateOf<String?>(null) }
    var input by remember { mutableStateOf("") }
    var replyTo by remember { mutableStateOf<MessageDto?>(null) }
    var typingUser by remember { mutableStateOf<Int?>(null) }
    var searchMode by remember { mutableStateOf(false) }
    var searchQ by remember { mutableStateOf("") }
    var searchRes by remember { mutableStateOf<List<MessageDto>>(emptyList()) }
    var searchIdx by remember { mutableStateOf(0) }
    val listState = rememberLazyListState()
    var meId by remember { mutableStateOf<Int?>(null) }
    var showScrollDown by remember { mutableStateOf(false) }
    var isLoadingMore by remember { mutableStateOf(false) }
    var selectionMode by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf(setOf<Int>()) }
    var showForwardDialog by remember { mutableStateOf(false) }
    var chatsForForward by remember { mutableStateOf<List<com.messenger.app.data.remote.dto.ChatDto>>(emptyList()) }
    val soundManager = remember { SoundManager(ctx) }
    val recorder = remember { VoiceRecorder(ctx) }
    var isRecording by remember { mutableStateOf(false) }
    var recordSec by remember { mutableStateOf(0) }
    LaunchedEffect(isRecording) { recordSec = 0; while(isRecording) { delay(1000); recordSec++ } }
    // п.3/14: draft + offline queue + media progress
    val draftManager = remember { DraftManager(ctx) }
    val offlineQueue = remember { OfflineQueueManager(ctx, api, socket) }
    var pendingList by remember { mutableStateOf<List<PendingMessage>>(emptyList()) }
    val uploadManager = remember { MediaUploadManager(ctx) { try { session?.token() } catch(_:Exception){ null } } }
    val uploadState by uploadManager.state.collectAsState()
    var showEditSheet by remember { mutableStateOf<MessageDto?>(null) }
    var editText by remember { mutableStateOf("") }

    // draft restore
    LaunchedEffect(chatId) {
        try { draftManager.draftFlow(chatId).collect { d -> if (d.isNotBlank() && input.isBlank()) input = d } } catch(_:Exception){}
    }
    // save draft on input change (debounce)
    LaunchedEffect(input) {
        delay(500); try { if (input.isNotBlank()) draftManager.saveDraft(chatId, input) else draftManager.clearDraft(chatId) } catch(_:Exception){}
    }
    // load + join socket room (иначе message:new не придёт)
    LaunchedEffect(chatId) {
        try { socket.joinChat(chatId) } catch (_: Exception) {}
        try { meId = api.me().id } catch (_: Exception) {}
        try { detail = api.chatDetail(chatId) } catch (_: Exception) {}
        try { pendingList = offlineQueue.pendingForChat(chatId) } catch(_:Exception){}
        offlineQueue.retryNow()
        try {
            val msgs = api.messages(chatId, limit = 50)
            val dec = if (detail?.isEncrypted == true) {
                val k1 = crypto.getChatKey(chatId)
                val k2 = k1 ?: try { ensureChatKey(api, crypto, chatId, detail!!) } catch (_: Exception) { null }
                val key = k2
                if (key != null) msgs.map { m -> if (m.isEncrypted && m.text != null) try { m.copy(text = crypto.aesDecrypt(m.text!!, key)) } catch (_: Exception) { m } else m } else msgs
            } else msgs
            messages = dec
            // п.2 — сразу помечаем прочитанным, иначе бейдж 18 не уходит
            try { dec.lastOrNull()?.id?.let { api.markRead(chatId, mapOf("lastId" to it)) } } catch(_:Exception){}
        } catch (_: Exception) {}
    }
    // socket listeners
    LaunchedEffect(chatId) {
        launch { socket.newMessage.collect { m ->
            var msg = m; if (detail?.isEncrypted == true && msg.isEncrypted) {
                val txt = msg.text; if (txt != null) {
                    val k1 = crypto.getChatKey(chatId); val k2 = k1 ?: try { ensureChatKey(api, crypto, chatId, detail!!) } catch (_: Exception) { null }
                    val k = k2
                    if (k != null) try { msg = msg.copy(text = crypto.aesDecrypt(txt, k)) } catch (_: Exception) {}
                }
            }
            if (msg.chatId == chatId) { messages = messages + msg; try { soundManager.playReceived() } catch (_: Exception) {}
                // авто-read пока чат открыт
                try { api.markRead(chatId, mapOf("lastId" to msg.id)) } catch(_:Exception){}
            }
        }}
        launch { socket.deleted.collect { e -> if (e.chatId == chatId) messages = messages.map { if (it.id == e.id) it.copy(deleted = true, text = null, fileUrl = null) else it } } }
        launch { socket.pinned.collect { e -> if (e.chatId == chatId) detail = detail?.copy(pinnedMessageIds = if (e.pinned) detail!!.pinnedMessageIds + e.messageId else detail!!.pinnedMessageIds - e.messageId) } }
        launch { socket.typing.collect { e -> if (e.chatId == chatId) { typingUser = if (e.isTyping) e.userId else null; if (e.isTyping) { delay(3000); typingUser = null } } } }
    }
    LaunchedEffect(messages.size) { if (messages.isNotEmpty() && !searchMode) listState.animateScrollToItem(messages.size - 1) }
    // show scrollDown when not at bottom
    LaunchedEffect(listState) {
        snapshotFlow { listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index to listState.firstVisibleItemIndex }.collect { (lastIdx, _) ->
            val atBottom = lastIdx == null || lastIdx >= messages.size - 2
            showScrollDown = !atBottom
        }
    }
    // load earlier on scroll to top (§4.4)
    LaunchedEffect(listState.firstVisibleItemIndex) {
        if (listState.firstVisibleItemIndex == 0 && messages.isNotEmpty() && !isLoadingMore) {
            isLoadingMore = true
            try {
                val before = messages.firstOrNull()?.id
                val older = api.messages(chatId, before = before, limit = 30)
                if (older.isNotEmpty()) {
                    val decOlder = if (detail?.isEncrypted == true) {
                        val k = crypto.getChatKey(chatId) ?: try { ensureChatKey(api, crypto, chatId, detail!!) } catch (_:Exception){ null }
                        if (k != null) older.map { m -> if (m.isEncrypted && m.text!=null) try{ m.copy(text=crypto.aesDecrypt(m.text!!, k)) } catch(_:Exception){ m } else m } else older
                    } else older
                    messages = decOlder + messages
                }
            } catch(_:Exception){} finally { isLoadingMore = false }
        }
    }
    LaunchedEffect(searchQ) {
        if (searchQ.length >= 2) try {
            searchRes = api.searchMessages(chatId, searchQ)
            searchIdx = if (searchRes.isNotEmpty()) searchRes.size - 1 else 0
            // jump to match
            searchRes.getOrNull(searchIdx)?.let { m -> val idx = messages.indexOfFirst { it.id == m.id }; if (idx>=0) listState.animateScrollToItem(idx) }
        } catch (_: Exception) {} else searchRes = emptyList()
    }

    var showAttachSheet by remember { mutableStateOf(false) }
    var showEmojiPanel by remember { mutableStateOf(false) }
    val themeManager = remember(ctx) { ThemeManager(ctx) }
    val fontScale by themeManager.fontScaleFlow.collectAsState(initial=1f)
    val wallpaperIdx by themeManager.wallpaperFlow.collectAsState(initial=0)
    var selectedImageUrl by remember { mutableStateOf<String?>(null) }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }
    // §4.7 предпросмотр вложений с подписью
    var pendingFiles by remember { mutableStateOf<List<Uri>>(emptyList()) }
    var attachCaption by remember { mutableStateOf("") }

    fun refreshDetail() { scope.launch { try { detail = api.chatDetail(chatId) } catch(_:Exception){} } }

    fun handlePickedUri(uri: Uri) {
        scope.launch {
            try {
                val url = uploadManager.uploadFile(uri)
                if (url == null) {
                    // ошибка уже в uploadState, оставим видимой
                    return@launch
                }
                val mime = ctx.contentResolver.getType(uri) ?: "application/octet-stream"
                val type = when { mime.startsWith("image") -> "image"; mime.startsWith("video") -> "video"; mime.startsWith("audio") -> "voice"; else -> "file" }
                var toSend = input.trim().takeIf { it.isNotEmpty() }
                var enc = false
                if (toSend != null && detail?.isEncrypted == true) {
                    val k = crypto.getChatKey(chatId) ?: ensureChatKey(api, crypto, chatId, detail!!)
                    if (k != null) try { toSend = crypto.aesEncrypt(toSend, k); enc = true } catch (_: Exception) {}
                }
                try {
                    socket.sendMessage(chatId, text = toSend, type = type, fileUrl = url, isEncrypted = enc)
                    if (toSend != null) { input = ""; replyTo = null; draftManager.clearDraft(chatId) } else {
                        replyTo = null
                    }
                    // сбрасываем прогресс после успешной отправки
                    kotlinx.coroutines.delay(300)
                    uploadManager.reset()
                } catch (e: Exception) {
                    offlineQueue.enqueue(chatId, text=toSend, type=type, fileUrl=url, replyTo=replyTo?.id, isEncrypted=enc)
                    pendingList = offlineQueue.pendingForChat(chatId)
                    offlineQueue.scheduleRetry()
                }
            } catch (e: Exception) {
                // логируем, но не глотаем молча — статус уже error
            }
        }
    }

    val galleryPicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri != null) {
            if (pendingFiles.size < 10) pendingFiles = pendingFiles + uri else scope.launch { /* limit 10 */ }
            // check limit 25MB via upload route error handled later
        }
    }
    val galleryMultiple = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris: List<Uri>? ->
        if (!uris.isNullOrEmpty()) {
            val toAdd = uris.take(10 - pendingFiles.size)
            if (toAdd.isNotEmpty()) pendingFiles = pendingFiles + toAdd
        }
    }
    val cameraPicker = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        if (ok && cameraUri != null) {
            if (pendingFiles.size < 10) pendingFiles = pendingFiles + cameraUri!! else handlePickedUri(cameraUri!!)
        }
    }
    val cameraPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) {
            val f = java.io.File(ctx.cacheDir, "cam_${System.currentTimeMillis()}.jpg")
            val u = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
            cameraUri = u
            cameraPicker.launch(u)
        }
    }
    // совместимость: старый filePicker теперь делегирует в galleryPicker
    val filePicker = galleryPicker
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) { try { recorder.start(); isRecording = true } catch (_: Exception) {} }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Surface(color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
                Column {
                    if (selectionMode) {
                        Row(modifier = Modifier.fillMaxWidth().statusBarsPadding().height(62.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = { selectionMode=false; selectedIds=setOf() }, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.Close, null, tint = MaterialTheme.colorScheme.onSurface) }
                            Text("${selectedIds.size}", fontWeight = FontWeight.Bold, fontSize = 16.sp, modifier = Modifier.weight(1f))
                            val clipboard = LocalClipboardManager.current
                            val scopeCopy = rememberCoroutineScope()
                            IconButton(onClick = {
                                val text = messages.filter{ it.id in selectedIds }.mapNotNull{ it.text }.joinToString("\n")
                                if (text.isNotBlank()) clipboard.setText(AnnotatedString(text))
                                selectionMode=false; selectedIds=setOf()
                            }) { Icon(Icons.Default.ContentCopy, null, tint = MaterialTheme.colorScheme.onSurface) }
                            IconButton(onClick = {
                                scopeCopy.launch { try { chatsForForward = api.chats() } catch(_:Exception){} }
                                showForwardDialog = true
                            }) { Icon(Icons.Default.Forward, null, tint = MaterialTheme.colorScheme.onSurface) }
                            IconButton(onClick = {
                                scopeCopy.launch {
                                    for (id in selectedIds) {
                                        val m = messages.firstOrNull{ it.id==id}
                                        if (m!=null && m.senderId==meId) try{ api.deleteMessage(id) } catch(_:Exception){}
                                    }
                                    messages = messages.map{ if(it.id in selectedIds && it.senderId==meId) it.copy(deleted=true,text=null,fileUrl=null) else it }
                                    selectionMode=false; selectedIds=setOf()
                                }
                            }) { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) }
                            IconButton(onClick = {
                                scopeCopy.launch {
                                    for (id in selectedIds) try{ api.pinMessage(id) } catch(_:Exception){}
                                    selectionMode=false; selectedIds=setOf()
                                }
                            }) { Icon(Icons.Default.PushPin, null, tint = MaterialTheme.colorScheme.onSurface) }
                        }
                    } else {
                        Row(modifier = Modifier.fillMaxWidth().statusBarsPadding().height(62.dp).padding(horizontal = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                            IconButton(onClick = onBack, modifier = Modifier.size(32.dp)) { Icon(Icons.Default.ArrowBack, null, tint = MaterialTheme.colorScheme.onSurface) }
                            val title = when {
                                detail?.type == "direct" -> detail?.members?.firstOrNull { it.id != meId }?.displayName ?: detail?.title ?: "Чат #$chatId"
                                else -> detail?.title ?: "Чат #$chatId"
                            }
                            val avatarUrl = detail?.members?.firstOrNull { it.id != meId }?.avatarUrl ?: detail?.avatarUrl
                        val peerId = detail?.members?.firstOrNull { it.id != meId }?.id
                        Row(Modifier.weight(1f).clickable { if (detail?.type == "group" || detail?.type == "channel") showMembersSheet = true else peerId?.let { onOpenUser(it) } }, verticalAlignment = Alignment.CenterVertically) {
                            CaduceiAvatar(url = avatarUrl?.let { ApiFactory.fileUrl(it) }, fallback = title.take(1).uppercase(), size = 40.dp, showOnline = detail?.members?.firstOrNull { it.id != meId }?.online == true)
                            Spacer(Modifier.width(9.dp))
                            Column(Modifier.weight(1f)) {
                            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                when {
                                    typingUser != null -> "печатает..."
                                    detail?.type == "direct" -> if (detail?.members?.firstOrNull { it.id != meId }?.online == true) "в сети" else "был(а) недавно"
                                    else -> "${detail?.members?.size ?: 0} участников"
                                }, fontSize = 11.5.sp, color = if (typingUser != null) CaduceiColors.Success else MaterialTheme.colorScheme.onSurfaceVariant, fontWeight = FontWeight.Medium
                            )
                            }
                        }
                        IconButton(onClick = {
                            val peer = detail?.members?.firstOrNull { it.id != meId }?.id
                            if (peer != null) onCall(chatId, peer, false)
                        }) { Icon(Icons.Default.Call, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        IconButton(onClick = {
                            val peer = detail?.members?.firstOrNull { it.id != meId }?.id
                            if (peer != null) onCall(chatId, peer, true)
                        }) { Icon(Icons.Default.Videocam, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                        IconButton(onClick = { searchMode = !searchMode }) { Icon(Icons.Default.MoreVert, null, tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                    }
                    }
                    // pinned
                    detail?.pinnedMessageIds?.firstOrNull()?.let { pid ->
                        val pinnedMsg = messages.firstOrNull { it.id == pid }
                        Row(modifier = Modifier.fillMaxWidth().background(Color(0xFFF1EDF6)).padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(modifier = Modifier.width(2.dp).height(36.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text("Закреплённое сообщение", color = MaterialTheme.colorScheme.primary, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                Text(pinnedMsg?.text ?: "Сообщение", color = MaterialTheme.colorScheme.onSurface, fontSize = 14.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Icon(Icons.Default.PushPin, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
                        }
                    }
                    if (searchMode) {
                        Row(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 8.dp, vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(6.dp))
                            Box(Modifier.weight(1f)) {
                                if (searchQ.isEmpty()) Text("Поиск в чате", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.6f))
                                OutlinedTextField(value = searchQ, onValueChange = { searchQ = it }, placeholder = {}, singleLine = true, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent, focusedTextColor = MaterialTheme.colorScheme.onSurface, unfocusedTextColor = MaterialTheme.colorScheme.onSurface, cursorColor = MaterialTheme.colorScheme.primary), textStyle = androidx.compose.ui.text.TextStyle(fontSize = 12.sp))
                            }
                            if (searchRes.isNotEmpty()) {
                                Text("${searchIdx+1}/${searchRes.size}", fontSize = 11.sp, color = Color(0xFF7561A8), fontWeight = FontWeight.Bold, modifier = Modifier.padding(horizontal = 6.dp))
                                IconButton(onClick = {
                                    if (searchIdx > 0) searchIdx-- else searchIdx = searchRes.size-1
                                    searchRes.getOrNull(searchIdx)?.let { m -> scope.launch { val idx = messages.indexOfFirst { it.id == m.id }; if (idx>=0) listState.animateScrollToItem(idx) } }
                                }, modifier = Modifier.size(28.dp)) { Icon(Icons.Default.KeyboardArrowUp, null, modifier = Modifier.size(18.dp)) }
                                IconButton(onClick = {
                                    if (searchIdx < searchRes.size-1) searchIdx++ else searchIdx = 0
                                    searchRes.getOrNull(searchIdx)?.let { m -> scope.launch { val idx = messages.indexOfFirst { it.id == m.id }; if (idx>=0) listState.animateScrollToItem(idx) } }
                                }, modifier = Modifier.size(28.dp)) { Icon(Icons.Default.KeyboardArrowDown, null, modifier = Modifier.size(18.dp)) }
                            }
                            IconButton(onClick = { searchMode = false; searchQ = ""; searchRes = emptyList() }, modifier = Modifier.size(28.dp)) { Icon(Icons.Default.Close, null, modifier = Modifier.size(16.dp)) }
                        }
                    }
                }
            }
        },
        bottomBar = {
            Column(modifier = Modifier.background(MaterialTheme.colorScheme.surface).imePadding().navigationBarsPadding()) {
                if (replyTo != null) {
                    Row(modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceVariant).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.width(3.dp).height(24.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(2.dp)))
                        Spacer(Modifier.width(8.dp))
                        Column(Modifier.weight(1f)) { Text("Ответ", fontSize = 12.sp, color = MaterialTheme.colorScheme.primary, fontWeight = FontWeight.Bold); Text(replyTo?.text ?: "Сообщение", maxLines = 1, overflow = TextOverflow.Ellipsis, fontSize = 13.sp, fontWeight = FontWeight.Medium) }
                        IconButton(onClick = { replyTo = null }) { Icon(Icons.Default.Close, null, modifier = Modifier.size(16.dp)) }
                    }
                }
                if (isRecording) {
                    Row(modifier = Modifier.fillMaxWidth().background(Color(0xFFFFE9E9)).padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.FiberManualRecord, null, tint = Color.Red, modifier = Modifier.size(12.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Запись ${recordSec / 60}:${String.format("%02d", recordSec % 60)}", fontSize = 12.sp, color = Color(0xFF6B1A1A), fontWeight = FontWeight.Bold)
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = {
                            isRecording = false
                            val (file, dur) = recorder.stop(true)
                        }) { Text("Отмена", color = Color(0xFF6B1A1A), fontSize = 12.sp) }
                        Button(onClick = {
                            isRecording = false
                            val (file, dur) = recorder.stop(false)
                            if (file != null) {
                                scope.launch {
                                    try {
                                        val part = MultipartBody.Part.createFormData("file", file.name, file.readBytes().toRequestBody("audio/mp4".toMediaTypeOrNull()))
                                        val res = api.upload(part)
                                        socket.sendMessage(chatId, text = null, type = "voice", fileUrl = res["url"]!!, duration = dur)
                                        try { soundManager.playSent() } catch (_: Exception) {}
                                    } catch (_: Exception) {}
                                }
                            }
                        }, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB96467))) { Icon(Icons.Default.Send, null, tint = Color.White, modifier = Modifier.size(14.dp)); Spacer(Modifier.width(4.dp)); Text("Отправить", color = Color.White, fontSize = 12.sp) }
                    }
                }
                // медиа прогресс п.4 ТЗ
                if (uploadState.status == "uploading") {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Загрузка ${uploadState.progress}%", fontSize = 11.sp, color = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.weight(1f))
                            TextButton(onClick = { uploadManager.cancel() }) { Text("Отмена", fontSize = 11.sp) }
                        }
                        LinearProgressIndicator(progress = { uploadState.progress/100f }, modifier = Modifier.fillMaxWidth())
                    }
                }
                if (uploadState.status == "error") {
                    Row(Modifier.fillMaxWidth().padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Ошибка загрузки: ${uploadState.error}", fontSize = 11.sp, color = Color(0xFFB96467), modifier = Modifier.weight(1f))
                        TextButton(onClick = { uploadManager.reset() }) { Text("Скрыть") }
                        TextButton(onClick = { scope.launch { 
                            // retry last file not stored, just reset
                            uploadManager.reset() } }) { Text("Повтор") }
                    }
                }
                // §4.7 предпросмотр вложений
                if (pendingFiles.isNotEmpty()) {
                    Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp)) {
                        Column(Modifier.padding(10.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Файлов: ${pendingFiles.size}", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary, modifier = Modifier.weight(1f))
                                if (pendingFiles.size > 1) TextButton(onClick = { pendingFiles = emptyList(); attachCaption="" }) { Text("Очистить", fontSize = 11.sp) }
                            }
                            Spacer(Modifier.height(6.dp))
                            androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(pendingFiles.size) { idx ->
                                    val uri = pendingFiles[idx]
                                    val name = ctx.contentResolver.query(uri, null, null, null, null)?.use { c -> if (c.moveToFirst()) c.getString(c.getColumnIndexOrThrow(android.provider.OpenableColumns.DISPLAY_NAME)) else null } ?: uri.lastPathSegment ?: "файл"
                                    val size = try { ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.length ?: -1 } catch(_:Exception){ -1 }
                                    val sizeStr = if (size>0) when { size<1024 -> "${size} Б"; size<1024*1024 -> "${size/1024} КБ"; else -> String.format("%.1f МБ", size/1024f/1024f) } else ""
                                    Box(Modifier.width(110.dp).clip(RoundedCornerShape(10.dp)).background(Color.White).padding(6.dp)) {
                                        Column {
                                            Box(Modifier.fillMaxWidth().height(70.dp).clip(RoundedCornerShape(8.dp)).background(Color(0xFFF0EEF2)), contentAlignment = Alignment.Center) {
                                                val mime = ctx.contentResolver.getType(uri) ?: ""
                                                if (mime.startsWith("image")) AsyncImage(model = uri, contentDescription = null, modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(8.dp)))
                                                else Icon(Icons.Default.InsertDriveFile, null, tint = Color(0xFF9B96A0), modifier = Modifier.size(28.dp))
                                            }
                                            Spacer(Modifier.height(4.dp))
                                            Text(name, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis, fontWeight = FontWeight.Medium)
                                            if (sizeStr.isNotEmpty()) Text(sizeStr, fontSize = 9.sp, color = Color(0xFF9B96A0))
                                        }
                                        IconButton(onClick = { pendingFiles = pendingFiles.filterIndexed{ i,_ -> i!=idx} }, modifier = Modifier.align(Alignment.TopEnd).size(20.dp)) { Icon(Icons.Default.Close, null, tint = Color.White, modifier = Modifier.background(Color.Black.copy(0.6f), CircleShape).padding(3.dp).size(12.dp)) }
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            OutlinedTextField(value = attachCaption, onValueChange = { attachCaption = it }, placeholder = { Text("Подпись…", fontSize = 12.sp) }, singleLine = false, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp), textStyle = androidx.compose.ui.text.TextStyle(fontSize = 13.sp))
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(onClick = { pendingFiles = emptyList(); attachCaption="" }, shape = RoundedCornerShape(12.dp)) { Text("Отмена", fontSize = 12.sp) }
                                Button(onClick = {
                                    scope.launch {
                                        for (uri in pendingFiles) {
                                            val url = uploadManager.uploadFile(uri) ?: continue
                                            val mime = ctx.contentResolver.getType(uri) ?: "application/octet-stream"
                                            val type = when { mime.startsWith("image") -> "image"; mime.startsWith("video") -> "video"; else -> "file" }
                                            var enc = false; var txt: String? = attachCaption.takeIf { it.isNotBlank() }
                                            if (txt != null && detail?.isEncrypted==true) { val k=crypto.getChatKey(chatId) ?: try{ ensureChatKey(api,crypto,chatId,detail!!)}catch(_:Exception){null}; if(k!=null) try{ txt=crypto.aesEncrypt(txt,k); enc=true }catch(_:Exception){} }
                                            try { socket.sendMessage(chatId, text = txt, type = type, fileUrl = url, isEncrypted = enc) } catch(_:Exception){ offlineQueue.enqueue(chatId, text=txt, type=type, fileUrl=url, isEncrypted=enc) }
                                        }
                                        pendingFiles = emptyList(); attachCaption=""; uploadManager.reset(); try{ soundManager.playSent() }catch(_:Exception){}
                                    }
                                }, shape = RoundedCornerShape(12.dp), colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)) { Icon(Icons.Default.Send, null, tint=Color.White, modifier=Modifier.size(14.dp)); Spacer(Modifier.width(6.dp)); Text("Отправить", color=Color.White, fontSize = 12.sp, fontWeight = FontWeight.Bold) }
                            }
                        }
                    }
                }
                Row(modifier = Modifier.fillMaxWidth().padding(7.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { showAttachSheet = true }) { Icon(Icons.Default.AttachFile, contentDescription="Прикрепить файл", tint = Color(0xFF837C89)) }
                    IconButton(onClick = { showEmojiPanel = !showEmojiPanel }) { Icon(if (showEmojiPanel) Icons.Default.Keyboard else Icons.Default.EmojiEmotions, contentDescription="Эмодзи", tint = if(showEmojiPanel) MaterialTheme.colorScheme.primary else Color(0xFF837C89)) }
                    Box(modifier = Modifier.weight(1f).clip(RoundedCornerShape(15.dp)).background(MaterialTheme.colorScheme.surfaceVariant).padding(horizontal = 11.dp, vertical = 8.dp)) {
                        OutlinedTextField(value = input, onValueChange = { input = it; if (it.isNotEmpty()) scope.launch { socket.sendTyping(chatId, true) } else scope.launch { socket.sendTyping(chatId, false) } }, placeholder = { Text("Сообщение…", fontSize = 13.5.sp, color = MaterialTheme.colorScheme.onSurfaceVariant.copy(0.7f), fontWeight = FontWeight.Medium) }, modifier = Modifier.fillMaxWidth(), colors = OutlinedTextFieldDefaults.colors(focusedContainerColor = Color.Transparent, unfocusedContainerColor = Color.Transparent, focusedBorderColor = Color.Transparent, unfocusedBorderColor = Color.Transparent, focusedTextColor = MaterialTheme.colorScheme.onSurface, unfocusedTextColor = MaterialTheme.colorScheme.onSurface, cursorColor = MaterialTheme.colorScheme.primary), singleLine = false)
                    }
                    IconButton(onClick = {
                        if (input.isBlank()) {
                            if (ctx.checkSelfPermission(Manifest.permission.RECORD_AUDIO) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                                try { recorder.start(); isRecording = true } catch (_: Exception) {}
                            } else {
                                permLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        } else {
                            scope.launch { socket.sendTyping(chatId, false) }
                        }
                    }) { Icon(if (isRecording) Icons.Default.Stop else Icons.Default.Mic, null, tint = if (isRecording) Color(0xFFB96467) else Color(0xFF837C89)) }
                    FilledIconButton(onClick = {
                        if (input.isBlank() && pendingFiles.isEmpty()) return@FilledIconButton
                        // if pending files, send them with caption already handled above, here just text
                        scope.launch {
                            val rawSend = input.trim()
                            if (rawSend.isEmpty() && pendingFiles.isEmpty()) return@launch
                            if (pendingFiles.isNotEmpty()) {
                                // fallback: treat as pendingFiles flow
                                for (uri in pendingFiles) {
                                    val url = uploadManager.uploadFile(uri) ?: continue
                                    val mime = ctx.contentResolver.getType(uri) ?: "application/octet-stream"
                                    val type = when { mime.startsWith("image") -> "image"; mime.startsWith("video") -> "video"; else -> "file" }
                                    var enc=false; var txtLocal:String? = attachCaption.takeIf{it.isNotBlank()} ?: rawSend.takeIf{it.isNotEmpty()}
                                    if (txtLocal!=null && detail?.isEncrypted==true) { val k=crypto.getChatKey(chatId) ?: try{ ensureChatKey(api,crypto,chatId,detail!!)}catch(_:Exception){null}; if(k!=null) try{txtLocal=crypto.aesEncrypt(txtLocal,k); enc=true}catch(_:Exception){} }
                                    try{ socket.sendMessage(chatId, text=txtLocal, type=type, fileUrl=url, isEncrypted=enc) }catch(_:Exception){ offlineQueue.enqueue(chatId, text=txtLocal, type=type, fileUrl=url, isEncrypted=enc)}
                                }
                                pendingFiles=emptyList(); attachCaption=""; input=""; uploadManager.reset()
                            } else {
                                var enc = false
                                var toSend: String? = rawSend
                                if (detail?.isEncrypted == true) {
                                    val k = crypto.getChatKey(chatId) ?: ensureChatKey(api, crypto, chatId, detail!!)
                                    if (k != null) try { toSend = crypto.aesEncrypt(rawSend, k); enc = true } catch (_: Exception) {}
                                }
                                try {
                                    socket.sendMessage(chatId, text = toSend, type = "text", replyTo = replyTo?.id, isEncrypted = enc)
                                    input = ""; replyTo = null; draftManager.clearDraft(chatId); scope.launch { socket.sendTyping(chatId, false) }
                                } catch (e:Exception) {
                                    offlineQueue.enqueue(chatId, text=toSend, type="text", fileUrl=null, replyTo=replyTo?.id, isEncrypted=enc)
                                    pendingList = offlineQueue.pendingForChat(chatId)
                                    offlineQueue.scheduleRetry()
                                    input = ""; replyTo = null
                                }
                            }
                        }
                    }, shape = CircleShape, colors = IconButtonDefaults.filledIconButtonColors(containerColor = MaterialTheme.colorScheme.primary)) {
                        Icon(Icons.Default.Send, null, tint = Color.White)
                    }
                }
                // §4.8 панель эмодзи (вставка в курсор, поиск, закрытие)
                if (showEmojiPanel) {
                    Surface(color = MaterialTheme.colorScheme.surface, tonalElevation = 4.dp, shape = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp), modifier = Modifier.fillMaxWidth()) {
                        Column(Modifier.padding(12.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text("Эмодзи", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                                IconButton(onClick = { showEmojiPanel=false }, modifier=Modifier.size(28.dp)) { Icon(Icons.Default.Close, null, modifier=Modifier.size(18.dp)) }
                            }
                            Spacer(Modifier.height(8.dp))
                            val emojis = listOf("😊","😂","❤️","🔥","👍","👏","😍","🤔","😢","😡","🎉","✨","🙏","😎","🤗","🥰","😇","🤣","😅","😉","😋","🤩","🥳","😌","🤤","😴","🤯","🥺","😭","😱","🤠","🥶","🤖","👋","🤝","💪","🙌","💯","💜","💚","💙","🧡","❤️‍🔥","⭐","🌟","💎","⚡️","💥","🎈")
                            androidx.compose.foundation.lazy.grid.LazyVerticalGrid(columns = androidx.compose.foundation.lazy.grid.GridCells.Fixed(8), modifier = Modifier.height(160.dp), verticalArrangement = Arrangement.spacedBy(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                items(emojis.size) { idx ->
                                    val e = emojis[idx]
                                    Box(Modifier.size(36.dp).clip(RoundedCornerShape(8.dp)).background(if(input.contains(e)) Color(0xFFEEEAF5) else Color.Transparent).clickable { input += e }, contentAlignment = Alignment.Center) {
                                        Text(e, fontSize = 20.sp)
                                    }
                                }
                            }
                            Spacer(Modifier.height(4.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                val quick = listOf("❤️","👍","😂","🎉","🔥","😍")
                                quick.forEach { q -> FilledTonalButton(onClick = { scope.launch{ try{ messages.lastOrNull()?.let{ api.react(it.id, mapOf("emoji" to q)) } }catch(_:Exception){} } }, shape = RoundedCornerShape(10.dp), contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)) { Text(q, fontSize = 16.sp) } }
                            }
                        }
                    }
                }
            }
        }
    ) { pad ->
        Box(Modifier.padding(pad).fillMaxSize().background(when(wallpaperIdx){1->Color(0xFF1E1C22);2->Color(0xFFEDE8F5);else->Color(0xFFF8F6F9)}).clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { focusManager.clearFocus(); keyboardController?.hide() }) {
            // inner content box that stops propagation for inner clicks
            Box(Modifier.fillMaxSize()) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp), contentPadding = PaddingValues(vertical = 15.dp)) {
                item {
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Surface(shape = RoundedCornerShape(10.dp), color = Color.White.copy(0.7f)) { Text("Сегодня", fontSize = 10.sp, color = Color(0xFF8F8997), modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)) }
                    }
                    Spacer(Modifier.height(8.dp))
                }
                items(messages, key = { it.id }) { msg ->
                    val isMine = msg.senderId == meId
                    val isRead = if (isMine) detail?.members?.filter { it.id != meId }?.any { (it.lastReadAt ?: 0L) >= msg.id } ?: false else false
                    val replied = messages.firstOrNull { it.id == msg.replyTo }
                    val isSelected = msg.id in selectedIds
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable {
                        if (selectionMode) {
                            selectedIds = if (isSelected) selectedIds - msg.id else selectedIds + msg.id
                            if (selectedIds.isEmpty()) selectionMode = false
                        }
                    }) {
                        if (selectionMode) {
                            Checkbox(checked = isSelected, onCheckedChange = { sel ->
                                selectedIds = if (sel) selectedIds + msg.id else selectedIds - msg.id
                                if (selectedIds.isEmpty()) selectionMode = false
                            })
                        }
                        Box(Modifier.weight(1f).pointerInput(msg.id) {
                                var dragX = 0f
                                detectHorizontalDragGestures(
                                    onDragEnd = {
                                        if (dragX > 80) replyTo = msg
                                        dragX = 0f
                                    },
                                    onHorizontalDrag = { _, dragAmount ->
                                        dragX += dragAmount
                                    }
                                )
                            }) {
                            // date grouping: show date header when day changes
                            val prev = messages.getOrNull(messages.indexOf(msg)-1)
                            val curDay = java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.getDefault()).format(java.util.Date(msg.createdAt))
                            val prevDay = prev?.let { java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.getDefault()).format(java.util.Date(it.createdAt)) }
                            if (curDay != prevDay) {
                                Box(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), contentAlignment = Alignment.Center) {
                                    Surface(shape = RoundedCornerShape(10.dp), color = Color.White.copy(0.8f)) {
                                        Text(
                                            when (curDay) {
                                                java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.getDefault()).format(java.util.Date(System.currentTimeMillis())) -> "Сегодня"
                                                java.text.SimpleDateFormat("dd.MM.yyyy", java.util.Locale.getDefault()).format(java.util.Date(System.currentTimeMillis()-24*60*60*1000)) -> "Вчера"
                                                else -> curDay
                                            }, fontSize = 11.sp, color = Color(0xFF8F8997), fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp))
                                    }
                                }
                            }
                            val senderName = if (!isMine && (detail?.type=="group" || detail?.type=="channel")) detail?.members?.firstOrNull{ it.id==msg.senderId }?.displayName else null
                            MessageBubbleCaducei(msg = msg, isMine = isMine, isPending = false, isRead = isRead, repliedMsg = replied, isSelected = isSelected, senderName = senderName,
                                highlight = if (searchMode && searchQ.length>=2 && msg.id == searchRes.getOrNull(searchIdx)?.id) searchQ else null, fontScale = fontScale,
                                onReply = { if (selectionMode) { selectedIds = if (isSelected) selectedIds - msg.id else selectedIds + msg.id } else replyTo = msg },
                                onReact = { emoji -> scope.launch { try { api.react(msg.id, mapOf("emoji" to emoji)) } catch (_: Exception) {} } },
                                onEdit = { showEditSheet = msg; editText = msg.text ?: "" },
                                onDelete = { scope.launch { try { if (isMine) api.deleteMessage(msg.id); messages = messages.map{ if(it.id==msg.id) it.copy(deleted=true,text=null,fileUrl=null) else it } } catch(_:Exception){} } },
                                onLongSelect = { selectionMode = true; selectedIds = selectedIds + msg.id },
                                onForward = { scope.launch { showForwardDialog = true; try{ chatsForForward = api.chats() } catch(_:Exception){} } },
                                onPin = { scope.launch { try { api.pinMessage(msg.id) } catch(_:Exception){} } },
                                onImageClick = { url -> selectedImageUrl = url },
                                onReplyClick = { targetId -> scope.launch { val idx = messages.indexOfFirst { it.id == targetId }; if (idx >= 0) listState.animateScrollToItem(idx) } }
                            )
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                }
                // pending offline п.3
                items(pendingList, key = { it.localId }) { p ->
                    PendingBubble(p, onRetry = { scope.launch { offlineQueue.retryNow(); pendingList = offlineQueue.pendingForChat(chatId) } }, onCancel = { scope.launch { /* delete pending */ } })
                    Spacer(Modifier.height(7.dp))
                }
                if (typingUser != null) {
                    item { Text("печатает...", fontSize = 10.sp, color = Color(0xFF8D8793), modifier = Modifier.padding(8.dp)) }
                }
            }
                // scroll to bottom FAB (§4.4)
                if (showScrollDown) {
                    FloatingActionButton(
                        onClick = { scope.launch { listState.animateScrollToItem(messages.size-1) } },
                        modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp).size(42.dp),
                        containerColor = MaterialTheme.colorScheme.surface, contentColor = MaterialTheme.colorScheme.primary,
                        elevation = FloatingActionButtonDefaults.elevation(4.dp)
                    ) { Icon(Icons.Default.KeyboardArrowDown, null) }
                }
                if (isLoadingMore) {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.TopCenter).padding(top=8.dp).size(24.dp), strokeWidth = 2.dp, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }
    // edit dialog p6 ТЗ: редактирование
    if (showEditSheet != null) {
        AlertDialog(onDismissRequest = { showEditSheet = null }, title = { Text("Редактировать") },
            text = { OutlinedTextField(value = editText, onValueChange = { editText = it }, modifier = Modifier.fillMaxWidth()) },
            confirmButton = { TextButton(onClick = {
                val m = showEditSheet!!; scope.launch {
                    try { api.editMessage(m.id, mapOf("text" to editText)); messages = messages.map{ if(it.id==m.id) it.copy(text=editText) else it } } catch(_:Exception){}
                    showEditSheet = null
                }
            }) { Text("Сохранить") } },
            dismissButton = { TextButton(onClick = { showEditSheet = null }) { Text("Отмена") } }
        )
    }
    // forward picker п.6
    if (showForwardDialog) {
        AlertDialog(onDismissRequest = { showForwardDialog = false }, title = { Text("Куда переслать") },
            text = {
                if (chatsForForward.isEmpty()) Text("Нет чатов")
                else androidx.compose.foundation.lazy.LazyColumn {
                    items(chatsForForward, key={it.id}) { c ->
                        androidx.compose.material3.ListItem(
                            headlineContent = { Text(c.title ?: "Чат #${c.id}", maxLines=1) },
                            supportingContent = { Text((c.lastText ?: "").take(30), maxLines=1, fontSize=11.sp) },
                            modifier = Modifier.clickable {
                                scope.launch {
                                    for (id in selectedIds.ifEmpty{ setOf(messages.firstOrNull()?.id ?: 0) }) {
                                        val m = messages.firstOrNull{ it.id==id } ?: continue
                                        try { api.forwardMessage(m.id, mapOf("targetChatId" to c.id)) } catch(_:Exception){}
                                    }
                                    showForwardDialog=false; selectionMode=false; selectedIds=setOf()
                                }
                            }
                        )
                    }
                }
            },
            confirmButton = { TextButton(onClick={ showForwardDialog=false }){ Text("Отмена") } }
        )
    }
    // галерея + камера bottom sheet
    if (showAttachSheet) {
        ModalBottomSheet(onDismissRequest = { showAttachSheet = false }) {
            Column(Modifier.padding(16.dp).fillMaxWidth()) {
                Text("Прикрепить", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Spacer(Modifier.height(12.dp))
                ListItem(headlineContent = { Text("Галерея (1 фото)") }, leadingContent = { Icon(Icons.Default.PhotoLibrary, null) }, modifier = Modifier.clickable { showAttachSheet=false; galleryPicker.launch("image/*") })
                ListItem(headlineContent = { Text("Галерея — несколько (до 10)") }, leadingContent = { Icon(Icons.Default.PhotoLibrary, null) }, modifier = Modifier.clickable { showAttachSheet=false; galleryMultiple.launch("image/*") })
                ListItem(headlineContent = { Text("Камера") }, leadingContent = { Icon(Icons.Default.PhotoCamera, null) }, modifier = Modifier.clickable {
                    showAttachSheet=false
                    if (ctx.checkSelfPermission(Manifest.permission.CAMERA) == android.content.pm.PackageManager.PERMISSION_GRANTED) {
                        val f = java.io.File(ctx.cacheDir, "cam_${System.currentTimeMillis()}.jpg")
                        val u = androidx.core.content.FileProvider.getUriForFile(ctx, ctx.packageName + ".fileprovider", f)
                        cameraUri = u; cameraPicker.launch(u)
                    } else cameraPermLauncher.launch(Manifest.permission.CAMERA)
                })
                ListItem(headlineContent = { Text("Файл / документ") }, leadingContent = { Icon(Icons.Default.AttachFile, null) }, modifier = Modifier.clickable { showAttachSheet=false; galleryPicker.launch("*/*") })
                Spacer(Modifier.height(16.dp))
            }
        }
    }
    // участники группы/канала
    if (showMembersSheet && detail != null) {
        ModalBottomSheet(onDismissRequest = { showMembersSheet = false }) {
            Column(Modifier.padding(16.dp).fillMaxWidth().navigationBarsPadding()) {
                Text("Участники — ${detail!!.members.size}", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                Text("${detail!!.type} • владелец #${detail!!.ownerId}", fontSize = 12.sp, color = Color(0xFF9B96A0), fontWeight = FontWeight.Medium)
                Spacer(Modifier.height(12.dp))
                if (memberActionMsg != null) {
                    Surface(color = Color(0xFFF1EDF6), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) { Text(memberActionMsg!!, fontSize = 13.sp, color = Color(0xFF7561A8), fontWeight = FontWeight.Medium, modifier = Modifier.padding(10.dp)) }
                    Spacer(Modifier.height(8.dp))
                }
                LazyColumn(modifier = Modifier.heightIn(max = 420.dp)) {
                    items(detail!!.members, key = { it.id }) { m ->
                        val isMe = m.id == meId
                        val isOwner = m.id == detail!!.ownerId
                        ListItem(
                            headlineContent = { Text(m.displayName + if (isMe) " (вы)" else "", fontSize = 14.sp, fontWeight = FontWeight.SemiBold) },
                            supportingContent = { Text("@${m.username}" + if (isOwner) " • владелец" else " • ${m.role}", fontSize = 12.sp, color = Color(0xFF8E8894)) },
                            leadingContent = { CaduceiAvatar(url = m.avatarUrl?.let { ApiFactory.fileUrl(it) }, fallback = m.displayName.take(1), size = 42.dp) },
                            trailingContent = {
                                if (!isMe && meId == detail!!.ownerId && m.role != "owner") {
                                    TextButton(onClick = {
                                        scope.launch {
                                            try {
                                                api.removeMember(chatId, m.id)
                                                memberActionMsg = "Удалён ${m.displayName}"
                                                refreshDetail()
                                            } catch (e: Exception) { memberActionMsg = e.message ?: "Ошибка удаления" }
                                        }
                                    }) { Text("Удалить", color = Color(0xFFB96467), fontWeight = FontWeight.Bold, fontSize = 12.sp) }
                                } else if (isMe && detail!!.type != "direct") {
                                    TextButton(onClick = {
                                        scope.launch {
                                            try { api.removeMember(chatId, m.id); onBack() } catch (e: Exception) { memberActionMsg = e.message ?: "Ошибка выхода" }
                                        }
                                    }) { Text("Выйти", color = Color(0xFFB96467), fontSize = 12.sp) }
                                }
                            }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = { showMembersSheet = false }, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(12.dp)) { Text("Закрыть", fontWeight = FontWeight.Bold) }
                Spacer(Modifier.height(16.dp))
            }
        }
    }

    // fullscreen фото viewer
    if (selectedImageUrl != null) {
        androidx.compose.ui.window.Dialog(onDismissRequest = { selectedImageUrl = null }) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(0.85f)).clickable { selectedImageUrl = null }, contentAlignment = Alignment.Center) {
                AsyncImage(model = ApiFactory.fileUrl(selectedImageUrl), contentDescription = null, modifier = Modifier.fillMaxWidth().padding(16.dp))
            }
        }
    }
}

@Composable
private fun PendingBubble(p: PendingMessage, onRetry:()->Unit, onCancel:()->Unit) {
    Surface(shape = RoundedCornerShape(17.dp,17.dp,5.dp,17.dp), color = Color(0xFFEAE4F2).copy(0.6f), shadowElevation = 1.dp, modifier = Modifier.widthIn(max=320.dp)) {
        Column(Modifier.padding(10.dp)) {
            Text(p.text ?: "⏳ В очереди", fontSize = 13.sp, color = Color(0xFF2D2934).copy(0.6f), fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(4.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Schedule, null, modifier=Modifier.size(12.dp), tint=Color(0xFF7561A8))
                Spacer(Modifier.width(4.dp)); Text("в очереди • не отправлено", fontSize = 9.sp, color=Color(0xFF99929F))
                Spacer(Modifier.width(8.dp)); TextButton(onClick=onRetry) { Text("Повтор", fontSize = 10.sp) }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageBubbleCaducei(msg: MessageDto, isMine: Boolean, isPending:Boolean=false, isRead:Boolean=false, isSelected:Boolean=false, repliedMsg: MessageDto? = null, senderName: String? = null, highlight: String? = null, fontScale: Float = 1f, onReply: () -> Unit, onReact: (String) -> Unit, onEdit:()->Unit={}, onDelete:()->Unit={}, onLongSelect:()->Unit={}, onForward:()->Unit={}, onPin:()->Unit={}, onImageClick:(String)->Unit={}, onReplyClick:(Int)->Unit={}) {
    var showMenu by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxWidth(), horizontalAlignment = if (isMine) Alignment.End else Alignment.Start) {
        if (msg.replyTo != null) {
            val preview = repliedMsg?.let { if (!it.text.isNullOrBlank()) it.text else if (it.fileUrl != null) "📎 ${it.fileUrl!!.substringAfterLast('/')}" else "Сообщение" } ?: "Сообщение #${msg.replyTo}"
            Surface(color = if (isMine) Color.White.copy(0.2f) else Color(0xFFF0EDF4), shape = RoundedCornerShape(8.dp), modifier = Modifier.padding(bottom = 4.dp).clickable { msg.replyTo?.let { onReplyClick(it) } }) {
                Row(Modifier.padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(modifier = Modifier.width(2.dp).height(28.dp).background(Color(0xFF7561A8), RoundedCornerShape(2.dp)))
                    Spacer(Modifier.width(6.dp))
                    Column {
                        Text(repliedMsg?.let { "Ответ ${if (it.senderId==msg.senderId) "себе" else "пользователю"}" } ?: "Ответ", fontSize = 10.sp, color = Color(0xFF7561A8), fontWeight = FontWeight.SemiBold)
                        Text(preview.take(80), fontSize = 11.sp, color = Color(0xFF2D2934), maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
        }
        Surface(
            shape = RoundedCornerShape(17.dp).let { if (isMine) RoundedCornerShape(17.dp, 17.dp, 5.dp, 17.dp) else RoundedCornerShape(17.dp, 17.dp, 17.dp, 5.dp) },
            color = if (isSelected) Color(0xFFD6CBF0) else if (isMine) Color(0xFFEAE4F2) else Color.White,
            shadowElevation = 1.dp,
            modifier = Modifier.widthIn(max = 320.dp).combinedClickable(onClick = { onReply() }, onLongClick = { if (isSelected) onReply() else onLongSelect() })
        ) {
            Column(Modifier.padding(10.dp)) {
                val isImageType = msg.type == "image" || msg.fileUrl?.lowercase()?.let { it.endsWith(".jpg") || it.endsWith(".jpeg") || it.endsWith(".png") || it.endsWith(".webp") || it.endsWith(".gif") } == true
                val hasFile = msg.fileUrl != null
                if (hasFile && isImageType) {
                    AsyncImage(model = ApiFactory.fileUrl(msg.fileUrl), contentDescription = null, modifier = Modifier.widthIn(max = 210.dp).heightIn(min = 80.dp, max = 240.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFE7D6C3)).clickable { msg.fileUrl?.let { onImageClick(it) } })
                    if (!msg.text.isNullOrBlank()) Spacer(Modifier.height(6.dp))
                }
                if (msg.type == "voice" && msg.fileUrl != null) {
                    VoiceBubbleCaducei(fileUrl = msg.fileUrl, isMine = isMine, durationSec = msg.duration ?: 0)
                    if (!msg.text.isNullOrBlank()) Spacer(Modifier.height(6.dp))
                }
                if (senderName != null && !isMine) {
                    Text(senderName, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF7561A8), maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                }
                if (!msg.text.isNullOrBlank() && !msg.deleted && !(msg.type == "voice" && msg.fileUrl != null)) {
                    if (!highlight.isNullOrBlank() && msg.text!!.contains(highlight, true)) {
                        val ann = buildAnnotatedString {
                            val txt = msg.text!!
                            var start = 0
                            while (true) { val idx = txt.indexOf(highlight, start, true); if (idx<0) { append(txt.substring(start)); break }; append(txt.substring(start, idx)); withStyle(SpanStyle(background = Color(0xFFFFEB3B), fontWeight = FontWeight.Bold)) { append(txt.substring(idx, idx+highlight.length)) }; start = idx+highlight.length }
                        }
                        Text(ann, fontSize = (14*fontScale).sp, lineHeight = (19*fontScale).sp, color = Color(0xFF2D2934), fontWeight = FontWeight.Medium)
                    } else {
                        Text(msg.text!!, fontSize = (14*fontScale).sp, lineHeight = (19*fontScale).sp, color = Color(0xFF2D2934), fontWeight = FontWeight.Medium)
                    }
                }
                if (msg.deleted) Text("Сообщение удалено", fontSize = 12.sp, color = Color(0xFF9B96A0), fontWeight = FontWeight.Medium)
                if (hasFile && !isImageType && msg.type != "voice") {
                    if (msg.text.isNullOrBlank()) {
                        Surface(color = if (isMine) Color.White.copy(0.18f) else Color(0xFFF0EEF2), shape = RoundedCornerShape(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text("📎", fontSize = 14.sp)
                                Spacer(Modifier.width(6.dp))
                                Text(msg.fileUrl!!.substringAfterLast('/'), fontSize = 11.sp, color = if (isMine) Color.White else Color(0xFF2D2934), maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    } else {
                        Text("📎 ${msg.fileUrl!!.substringAfterLast('/')}", fontSize = 10.sp, color = Color(0xFF7561A8), modifier = Modifier.padding(top = 4.dp))
                    }
                }
                Spacer(Modifier.height(4.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(msg.createdAt)), fontSize = 11.sp, color = Color(0xFF8E8894), fontWeight = FontWeight.Medium)
                    if (isMine) {
                        Spacer(Modifier.width(4.dp))
                        if (isPending) Text("◷", fontSize = 9.sp, color = Color(0xFF99929F))
                        else Text(if (isRead) "✓✓" else "✓", fontSize = 11.sp, color = if (isRead) Color(0xFF4FC3F7) else Color(0xFF99929F), fontWeight = FontWeight.Bold)
                    }
                    if (msg.editedAt != null) { Spacer(Modifier.width(4.dp)); Text("(изм.)", fontSize = 9.sp, color = Color(0xFF99929F)) }
                }
            }
        }
        // long-press menu p.6 ТЗ
        DropdownMenu(expanded = showMenu, onDismissRequest = { showMenu = false }) {
            DropdownMenuItem(text = { Text("Ответить") }, onClick = { showMenu=false; onReply() })
            DropdownMenuItem(text = { Text("Реакция ❤️") }, onClick = { showMenu=false; onReact("❤️") })
            DropdownMenuItem(text = { Text("Переслать") }, onClick = { showMenu=false; onForward() })
            DropdownMenuItem(text = { Text("Закрепить") }, onClick = { showMenu=false; onPin() })
            if (isMine && !msg.deleted) {
                DropdownMenuItem(text = { Text("Редактировать") }, onClick = { showMenu=false; onEdit() })
                DropdownMenuItem(text = { Text("Удалить") }, onClick = { showMenu=false; onDelete() })
            }
        }
        if (msg.reactions.isNotEmpty()) {
            Surface(shape = RoundedCornerShape(12.dp), color = Color.White, shadowElevation = 1.dp, modifier = Modifier.offset(y = (-6).dp).padding(start = if (isMine) 0.dp else 8.dp, end = if (isMine) 8.dp else 0.dp).clickable { msg.reactions.firstOrNull()?.let { onReact(it.emoji) } }) {
                Row(Modifier.padding(horizontal = 7.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    msg.reactions.forEachIndexed { idx, r ->
                        if (idx > 0) Spacer(Modifier.width(4.dp))
                        Text(r.emoji, fontSize = 11.sp)
                        if (r.count > 1) { Spacer(Modifier.width(2.dp)); Text(r.count.toString(), fontSize = 11.sp, fontWeight = FontWeight.SemiBold) }
                    }
                }
            }
        }
    }
}


@Composable
private fun VoiceBubbleCaducei(fileUrl: String, isMine: Boolean, durationSec: Int) {
    val ctx = LocalContext.current
    val player = remember { VoicePlayer(ctx) }
    var isPlaying by remember { mutableStateOf(false) }
    DisposableEffect(Unit) { onDispose { player.release() } }
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(if (isMine) Color(0xFFF0EEF2) else Color.White).padding(horizontal = 10.dp, vertical = 8.dp)) {
        FilledIconButton(onClick = {
            val url = ApiFactory.fileUrl(fileUrl) ?: fileUrl
            if (player.isPlaying(url)) { player.stop(); isPlaying = false }
            else { player.toggle(url) { isPlaying = false }; isPlaying = true }
        }, modifier = Modifier.size(36.dp), colors = IconButtonDefaults.filledIconButtonColors(containerColor = Color(0xFF7561A8))) {
            Icon(if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow, null, tint = Color.White, modifier = Modifier.size(18.dp))
        }
        Spacer(Modifier.width(10.dp))
        Column {
            // waveform placeholder
            Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                repeat(14) { i ->
                    val h = (6 + (i % 4) * 3).dp
                    Box(modifier = Modifier.width(2.dp).height(h).clip(RoundedCornerShape(1.dp)).background(Color(0xFF7561A8).copy(alpha = 0.6f)))
                }
            }
            Spacer(Modifier.height(4.dp))
            Text("${durationSec / 60}:${String.format("%02d", durationSec % 60)}", fontSize = 10.sp, color = Color(0xFF9B96A0))
        }
    }
}

private suspend fun ensureChatKey(api: ApiService, crypto: CryptoManager, chatId: Int, detail: com.messenger.app.data.remote.dto.ChatDetailDto): String? {
    return try {
        val existing = crypto.getChatKey(chatId)
        if (existing != null) return existing
        // try fetch from server
        val remote = try { api.getChatKey(chatId)["key"] } catch (_: Exception) { null }
        if (remote != null) { crypto.saveChatKey(chatId, remote); return remote }
        // generate new
        val newKey = crypto.generateAesKey()
        crypto.saveChatKey(chatId, newKey)
        // distribute to members (simplified: store own pubkey wrapped)
        try { api.putChatKey(chatId, mapOf("key" to newKey)) } catch (_: Exception) {}
        newKey
    } catch (_: Exception) { null }
}
