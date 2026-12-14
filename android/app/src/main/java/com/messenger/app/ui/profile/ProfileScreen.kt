package com.messenger.app.ui.profile

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.messenger.app.data.remote.ApiFactory
import com.messenger.app.data.remote.ApiService
import com.messenger.app.data.remote.dto.UserDto
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.MultipartBody
import okhttp3.RequestBody.Companion.toRequestBody

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun ProfileScreen(api: ApiService, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var me by remember { mutableStateOf<UserDto?>(null) }
    var displayName by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var lastName by remember { mutableStateOf("") }
    var middleName by remember { mutableStateOf("") }
    var bio by remember { mutableStateOf("") }
    var url by remember { mutableStateOf("") }
    var avatarUrl by remember { mutableStateOf<String?>(null) }
    var saving by remember { mutableStateOf(false) }
    var msg by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }

    suspend fun load() {
        loading = true
        try {
            val u = api.me()
            me = u
            displayName = u.displayName
            username = u.username
            lastName = u.lastName ?: ""
            middleName = u.middleName ?: ""
            bio = u.bio ?: ""
            url = u.url ?: ""
            avatarUrl = u.avatarUrl
        } catch (_: Exception) {} finally { loading = false }
    }
    LaunchedEffect(Unit) { load() }

    var photos by remember { mutableStateOf<List<String>>(emptyList()) }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    suspend fun loadPhotos(uid: Int) {
        try {
            val list = api.userPhotos(uid)
            photos = list.mapNotNull { it["file_url"] as? String ?: it["fileUrl"] as? String }
        } catch(_:Exception) {}
    }
    LaunchedEffect(me?.id) { me?.id?.let { loadPhotos(it) } }

    val pickImage = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri: Uri? ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            try {
                val bytes = ctx.contentResolver.openInputStream(uri)?.readBytes() ?: return@launch
                val mime = ctx.contentResolver.getType(uri) ?: "image/jpeg"
                val part = MultipartBody.Part.createFormData("file", "avatar_${System.currentTimeMillis()}.jpg", bytes.toRequestBody(mime.toMediaTypeOrNull()))
                val res = api.upload(part)
                val newUrl = res["url"]!!
                saving = true
                try { api.addUserPhoto(mapOf("fileUrl" to newUrl)) } catch(_:Exception){}
                // keep avatar as latest
                api.updateMe(mapOf("avatarUrl" to newUrl))
                avatarUrl = newUrl; me = api.me(); msg = "Фото добавлено ✓"
                me?.id?.let { loadPhotos(it) }
            } catch (e: Exception) { msg = "Ошибка загрузки: ${e.message}" } finally { saving = false }
        }
    }
    val pickMultiple = rememberLauncherForActivityResult(ActivityResultContracts.GetMultipleContents()) { uris: List<Uri>? ->
        if (uris.isNullOrEmpty()) return@rememberLauncherForActivityResult
        scope.launch {
            saving = true
            for (uri in uris.take(10)) {
                try {
                    val bytes = ctx.contentResolver.openInputStream(uri)?.readBytes() ?: continue
                    val mime = ctx.contentResolver.getType(uri) ?: "image/jpeg"
                    val part = MultipartBody.Part.createFormData("file", "avatar_${System.currentTimeMillis()}.jpg", bytes.toRequestBody(mime.toMediaTypeOrNull()))
                    val res = api.upload(part)
                    val newUrl = res["url"]!!
                    try { api.addUserPhoto(mapOf("fileUrl" to newUrl)) } catch(_:Exception){}
                    avatarUrl = newUrl
                } catch(_:Exception){}
            }
            try { api.updateMe(mapOf("avatarUrl" to avatarUrl!!)) } catch(_:Exception){}
            me = try{ api.me()}catch(_:Exception){me}
            me?.id?.let { loadPhotos(it) }
            msg = "Фото добавлены ✓"
            saving = false
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Профиль", fontWeight = FontWeight.SemiBold) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.Default.ArrowBack, null) } },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface, titleContentColor = MaterialTheme.colorScheme.onSurface)
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { pad ->
        if (loading && me == null) {
            Box(Modifier.padding(pad).fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator(color = MaterialTheme.colorScheme.primary) }
            return@Scaffold
        }
        Column(
            modifier = Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).background(MaterialTheme.colorScheme.background).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(Modifier.height(12.dp))
            Box(contentAlignment = Alignment.BottomEnd, modifier = Modifier.size(132.dp).clickable { if (photos.isNotEmpty()) viewerIndex = 0 else pickImage.launch("image/*") }) {
                if (avatarUrl != null) {
                    AsyncImage(model = ApiFactory.fileUrl(avatarUrl), contentDescription = null, modifier = Modifier.size(132.dp).clip(CircleShape).background(Color(0xFFF0EEF2)))
                } else {
                    Box(modifier = Modifier.size(132.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Color(0xFF7561A8), Color(0xFFB2A0CE)))), contentAlignment = Alignment.Center) {
                        val letter = (me?.displayName ?: displayName).take(1).ifBlank { "C" }.uppercase()
                        Text(letter, color = Color.White, fontSize = 52.sp, fontWeight = FontWeight.Black)
                    }
                }
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primary, shadowElevation = 6.dp, modifier = Modifier.size(36.dp).align(Alignment.BottomEnd)) {
                    Box(contentAlignment = Alignment.Center, modifier = Modifier.fillMaxSize()) { Icon(Icons.Default.CameraAlt, null, tint = Color.White, modifier = Modifier.size(18.dp)) }
                }
            }
            if (photos.isNotEmpty()) {
                Spacer(Modifier.height(12.dp))
                Text("Фото профиля — ${photos.size}", fontSize = 12.sp, color = Color(0xFF948E9A), fontWeight = FontWeight.Bold, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                androidx.compose.foundation.lazy.LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    items(photos.size) { idx ->
                        val url = photos[idx]
                        Box(modifier = Modifier.size(84.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF0EEF2)).clickable { viewerIndex = idx }) {
                            AsyncImage(model = ApiFactory.fileUrl(url), contentDescription = null, modifier = Modifier.fillMaxSize())
                        }
                    }
                    item {
                        Surface(shape = RoundedCornerShape(12.dp), color = Color(0xFFF1EDF6), modifier = Modifier.size(84.dp).clickable { pickMultiple.launch("image/*") }) {
                            Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.Add, null, tint = Color(0xFF7561A8))
                                Text("+10", fontSize = 11.sp, color = Color(0xFF7561A8))
                            }
                        }
                    }
                }
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickImage.launch("image/*") }, shape = RoundedCornerShape(12.dp)) { Text("Добавить 1", fontSize=12.sp) }
                    OutlinedButton(onClick = { pickMultiple.launch("image/*") }, shape = RoundedCornerShape(12.dp)) { Text("Добавить до 10", fontSize=12.sp) }
                }
            } else {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(onClick = { pickImage.launch("image/*") }, shape = RoundedCornerShape(12.dp)) { Text("Добавить фото", fontSize=12.sp) }
                    OutlinedButton(onClick = { pickMultiple.launch("image/*") }, shape = RoundedCornerShape(12.dp)) { Text("Несколько", fontSize=12.sp) }
                }
            }
            Spacer(Modifier.height(16.dp))
            Text(me?.displayName ?: displayName.ifBlank { "Загрузка..." }, color = MaterialTheme.colorScheme.onBackground, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text("@${me?.username ?: ""}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 14.sp)
            if (me?.isVerified == true) {
                Spacer(Modifier.height(6.dp))
                Surface(color = MaterialTheme.colorScheme.primary, shape = RoundedCornerShape(8.dp)) { Text("✓ Верифицирован", color = Color.White, modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 12.sp) }
            }
            Spacer(Modifier.height(28.dp))
            OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Имя") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp))
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(value = username, onValueChange = { username = it.lowercase().replace(Regex("[^a-z0-9_@]"), "") }, label = { Text("Имя пользователя") }, prefix = { Text("@") }, supportingText = { Text("3-24 символов a-z 0-9 _ — по нему тебя найдут в поиске", fontSize = 10.sp) }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp))
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(value = lastName, onValueChange = { lastName = it }, label = { Text("Фамилия") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp))
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(value = middleName, onValueChange = { middleName = it }, label = { Text("Отчество") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp))
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(value = bio, onValueChange = { bio = it }, label = { Text("О себе") }, modifier = Modifier.fillMaxWidth(), minLines = 2, maxLines = 4, shape = RoundedCornerShape(14.dp))
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(value = url, onValueChange = { url = it }, label = { Text("Сайт / ссылка") }, placeholder = { Text("https://example.com") }, modifier = Modifier.fillMaxWidth(), singleLine = true, shape = RoundedCornerShape(14.dp))
            Spacer(Modifier.height(16.dp))
            Button(
                onClick = {
                    scope.launch {
                        saving = true; msg = null
                        try {
                            api.updateMe(mapOf("displayName" to displayName, "username" to username.lowercase().replace("@",""), "lastName" to lastName, "middleName" to middleName, "bio" to bio, "url" to url, "avatarUrl" to avatarUrl))
                            me = api.me(); msg = "Сохранено ✓"
                        } catch (e: Exception) { msg = "Ошибка: ${e.message}" } finally { saving = false }
                    }
                },
                enabled = !saving && displayName.isNotBlank(),
                modifier = Modifier.fillMaxWidth().height(50.dp),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                shape = RoundedCornerShape(14.dp)
            ) {
                if (saving) CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                else Text("Сохранить", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
            }
            if (msg != null) { Spacer(Modifier.height(12.dp)); Text(msg!!, color = if (msg!!.contains("✓")) Color(0xFF6D917D) else Color(0xFFB96467), fontSize = 13.sp) }
            Spacer(Modifier.height(12.dp))
            Text("Нажми на аватар, чтобы выбрать фото. Фамилия/отчество/о себе и ссылка видны всем пользователям.", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
        }
    }
    // фото viewer с листалкой
    if (viewerIndex != null) {
        val pagerState = androidx.compose.foundation.pager.rememberPagerState(initialPage = viewerIndex!!, pageCount = { photos.size })
        androidx.compose.ui.window.Dialog(onDismissRequest = { viewerIndex = null }) {
            Box(Modifier.fillMaxSize().background(Color.Black.copy(0.9f)), contentAlignment = Alignment.Center) {
                androidx.compose.foundation.pager.HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize()) { page ->
                    AsyncImage(model = ApiFactory.fileUrl(photos[page]), contentDescription = null, modifier = Modifier.fillMaxWidth().padding(16.dp))
                }
                Row(Modifier.align(Alignment.TopCenter).padding(top=24.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("${pagerState.currentPage + 1}/${photos.size}", color = Color.White, fontSize = 12.sp)
                    Spacer(Modifier.width(12.dp))
                    TextButton(onClick = { viewerIndex = null }) { Text("Закрыть", color = Color.White) }
                }
                Row(Modifier.align(Alignment.BottomCenter).padding(bottom=24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    photos.indices.forEach { i ->
                        Box(Modifier.size(if (i == pagerState.currentPage) 8.dp else 6.dp).clip(CircleShape).background(if (i == pagerState.currentPage) Color.White else Color.White.copy(0.4f)))
                    }
                }
            }
        }
    }
}
