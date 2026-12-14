package com.messenger.app.ui.settings

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.PhoneAndroid
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.messenger.app.data.remote.ApiService
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionsScreen(api: ApiService, onBack: () -> Unit) {
    var tokens by remember { mutableStateOf<List<Map<String, Any>>>(emptyList()) }
    var loading by remember { mutableStateOf(true) }
    val scope = rememberCoroutineScope()
    suspend fun refresh() {
        try { tokens = api.pushTokens() } catch(_:Exception){} finally { loading = false }
    }
    LaunchedEffect(Unit){ refresh() }

    Scaffold(
        topBar = {
            TopAppBar(title={ Text("Сессии", fontWeight=FontWeight.Bold)}, navigationIcon={ IconButton(onClick=onBack){ Icon(Icons.Default.ArrowBack,null)} })
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().padding(16.dp)) {
            Text("Активные устройства с пушами", fontSize=12.sp, color=Color(0xFF7561A8))
            Spacer(Modifier.height(12.dp))
            if (loading) { CircularProgressIndicator() } else if (tokens.isEmpty()) {
                Text("Нет активных сессий", color=Color(0xFF8C8791))
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(tokens) { t ->
                        Card(shape=MaterialTheme.shapes.medium) {
                            ListItem(
                                headlineContent={ Text(t["token"] as? String ?: "device", fontSize=11.sp, maxLines=1) },
                                supportingContent={ Text("Создан: "+ try{ SimpleDateFormat("dd.MM.yyyy HH:mm", Locale.getDefault()).format(Date((t["createdAt"] as? Number)?.toLong() ?: 0L)) } catch(_:Exception){""}, fontSize=10.sp) },
                                leadingContent={ Icon(Icons.Default.PhoneAndroid, null, tint=Color(0xFF7561A8)) }
                            )
                        }
                    }
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick={ scope.launch{ try{ api.logoutAll(); refresh() } catch(_:Exception){} } },
                    colors=ButtonDefaults.buttonColors(containerColor=Color(0xFFB96467))
                ){ Text("Выйти со всех устройств") }
            }
        }
    }
}
