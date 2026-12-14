package com.messenger.app.ui.profile

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.ClickableText
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.material3.LocalTextStyle
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.messenger.app.data.remote.ApiFactory
import com.messenger.app.data.remote.ApiService
import com.messenger.app.data.remote.dto.UserDto
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun UserProfileScreen(api: ApiService, userId: Int, onBack: () -> Unit, onOpenChat: (Int) -> Unit = {}, onCall: (Int) -> Unit = {}) {
    var user by remember { mutableStateOf<UserDto?>(null) }
    var loading by remember { mutableStateOf(true) }
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()

    var photos by remember { mutableStateOf<List<String>>(emptyList()) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(userId) {
        loading = true
        try { user = api.userById(userId) } catch (_: Exception) {}
        try {
            val list = api.userPhotos(userId)
            photos = list.mapNotNull { it["file_url"] as? String ?: it["fileUrl"] as? String }
        } catch(_:Exception){}
        loading = false
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Профиль", fontWeight = FontWeight.SemiBold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { pad ->
        if (loading) {
            Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            return@Scaffold
        }
        if (user == null) {
            Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { Text("Пользователь не найден", color = MaterialTheme.colorScheme.onSurfaceVariant) }
            return@Scaffold
        }
        val u = user!!
        Column(
            Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(modifier = Modifier.size(120.dp).clickable { if (photos.isNotEmpty()) viewerIndex = 0 else if (u.avatarUrl != null) viewerIndex = -1 }) {
                if (u.avatarUrl != null) {
                    AsyncImage(model = ApiFactory.fileUrl(u.avatarUrl), contentDescription = null, modifier = Modifier.size(120.dp).clip(CircleShape).background(Color(0xFFF0EEF2)))
                } else {
                    Box(modifier = Modifier.size(120.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF7561A8), Color(0xFFB2A0CE)))), contentAlignment = Alignment.Center) {
                        Text((u.displayName.take(1)).uppercase(), color = Color.White, fontSize = 48.sp, fontWeight = FontWeight.Black)
                    }
                }
            }
            if (photos.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("Фото — ${photos.size}", fontSize = 12.sp, color = Color(0xFF948E9A), fontWeight = FontWeight.Bold)
                Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(photos.size) { idx ->
                        val url = photos[idx]
                        Box(modifier = Modifier.size(72.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF0EEF2)).clickable { viewerIndex = idx }) {
                            AsyncImage(model = ApiFactory.fileUrl(url), contentDescription = null, modifier = Modifier.fillMaxSize())
                        }
                    }
                }
            } else if (u.avatarUrl != null) {
                Spacer(Modifier.height(8.dp))
                Text("Нажми на аватар чтобы открыть", fontSize = 11.sp, color = Color(0xFF9B96A0))
            }
            Spacer(Modifier.height(14.dp))
            Text(u.displayName, fontSize = 23.sp, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onBackground)
            if (!u.lastName.isNullOrBlank() || !u.middleName.isNullOrBlank()) {
                Text(listOfNotNull(u.lastName, u.middleName).joinToString(" "), fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Text("@${u.username}", fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (u.isVerified) {
                Spacer(Modifier.height(6.dp))
                Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(8.dp)) { Text("✓ Верифицирован", color = Color.White, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 12.sp) }
            }
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = {
                    scope.launch {
                        try {
                            val r = api.createDirect(mapOf("userId" to u.id))
                            onOpenChat(r["id"]!!)
                        } catch (_: Exception) {}
                    }
                }, shape = RoundedCornerShape(12.dp)) { Icon(Icons.Default.ChatBubble, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Написать") }
                OutlinedButton(onClick = { onCall(u.id) }, shape = RoundedCornerShape(12.dp)) { Icon(Icons.Default.Call, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Позвонить") }
            }
            Spacer(Modifier.height(24.dp))
            if (!u.bio.isNullOrBlank()) {
                InfoCard(title = "О себе", content = u.bio!!)
                Spacer(Modifier.height(12.dp))
            }
            if (!u.url.isNullOrBlank()) {
                val url = u.url!!
                val annotated = buildAnnotatedString {
                    pushStringAnnotation(tag = "URL", annotation = url)
                    withStyle(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline, fontSize = 13.sp)) { append(text = url) }
                    pop()
                }
                Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp)) {
                        Text("Сайт / ссылка", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF948E9A))
                        Spacer(Modifier.height(6.dp))
                        ClickableText(text = annotated, style = LocalTextStyle.current.copy(fontSize = 13.sp), onClick = { offset ->
                            annotated.getStringAnnotations(tag = "URL", start = offset, end = offset).firstOrNull()?.let {
                                try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(it.item))) } catch (_: Exception) {}
                            }
                        })
                    }
                }
                Spacer(Modifier.height(12.dp))
            }
            if (u.online) {
                Text("в сети", fontSize = 12.sp, color = Color(0xFF6D917D))
            } else if (u.lastSeen != null) {
                Text("был(а) недавно", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (viewerIndex != null) {
        val currentUser = user
        val list = if (photos.isNotEmpty()) photos else listOfNotNull(currentUser?.avatarUrl)
        val start = if (viewerIndex == -1) 0 else viewerIndex!!
        val pagerState = androidx.compose.foundation.pager.rememberPagerState(initialPage = start, pageCount = { list.size })
        androidx.compose.ui.window.Dialog(onDismissRequest = { viewerIndex = null }) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(0.9f)), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.pager.HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                    AsyncImage(model = ApiFactory.fileUrl(list[page]), contentDescription = null, modifier = Modifier.fillMaxWidth().padding(16.dp))
                }
                Row(Modifier.align(Alignment.TopCenter).padding(top=24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${pagerState.currentPage + 1}/${list.size}", color = Color.White, fontSize = 12.sp)
                    Spacer(Modifier.width(12.dp))
                    TextButton(onClick = { viewerIndex = null }) { Text("Закрыть", color = Color.White) }
                }
                Row(Modifier.align(Alignment.BottomCenter).padding(bottom=24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    list.indices.forEach { i ->
                        Box(Modifier.size(if (i == pagerState.currentPage) 8.dp else 6.dp).clip(CircleShape).background(if (i == pagerState.currentPage) Color.White else Color.White.copy(0.4f)))
                    }
                }
            }
        }
    }
}

@Composable
private fun InfoCard(title: String, content: String) {
    Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text(title, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF948E9A))
            Spacer(Modifier.height(6.dp))
            Text(content, fontSize = 14.sp, color = MaterialTheme.colorScheme.onSurface, lineHeight = 19.sp, fontWeight = FontWeight.Medium)
        }
    }
}
