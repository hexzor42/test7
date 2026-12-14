package com.messenger.app.ui.calls

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.Videocam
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

@Composable
fun CallsListScreen(api: ApiService, onBack: () -> Unit, onCall: (Int) -> Unit) {
    var calls by remember { mutableStateOf<List<com.messenger.app.data.remote.dto.CallDto>>(emptyList()) }
    var filter by remember { mutableStateOf("Все") }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { try { calls = api.calls() } catch (_: Exception) {} }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
                Row(modifier = Modifier.fillMaxWidth().statusBarsPadding().height(60.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically) { BrandMark(30.dp); Spacer(Modifier.width(9.dp)); Text("Caducei", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp) }
                    IconButton(onClick = {}) { Text("⋮", fontSize = 18.sp, color = Color(0xFF655E6D)) }
                }
            }
        },
        bottomBar = {
            Column {
                Divider(color = MaterialTheme.colorScheme.outlineVariant)
                CaduceiBottomNav(current = CaduceiTab.Calls, onSelect = { onBack() })
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().background(MaterialTheme.colorScheme.background)) {
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 19.dp, vertical = 16.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Column { Text("Звонки", fontSize = 24.sp, fontWeight = FontWeight.Bold); Text("Разговоры, которые сближают", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }
            }
            Row(modifier = Modifier.padding(horizontal = 17.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = filter == "Все", onClick = { filter = "Все" }, label = { Text("Все", fontSize = 11.sp) }, colors = FilterChipDefaults.filterChipColors(selectedContainerColor = MaterialTheme.colorScheme.primary, selectedLabelColor = Color.White))
                FilterChip(selected = filter == "Пропущенные", onClick = { filter = "Пропущенные" }, label = { Text("Пропущенные", fontSize = 11.sp) })
            }
            Spacer(Modifier.height(12.dp))
            Surface(shape = RoundedCornerShape(19.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                if (calls.isEmpty()) {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        Text("Пока нет звонков", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 13.sp)
                    }
                } else {
                    LazyColumn {
                        items(calls) { c ->
                            Row(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                CaduceiAvatar(url = null, fallback = "C", size = 40.dp)
                                Spacer(Modifier.width(11.dp))
                                Column(Modifier.weight(1f)) {
                                    Text("Звонок #${c.id}", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                                    Text("${c.type} · ${c.status ?: "завершён"}", fontSize = 10.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                FilledTonalIconButton(onClick = { onCall(c.id) }, shape = CircleShape, colors = IconButtonDefaults.filledTonalIconButtonColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                                    Icon(if (c.type == "video") Icons.Default.Videocam else Icons.Default.Call, null, tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                            if (c != calls.last()) Divider(color = Color(0xFFF2F0F3))
                        }
                    }
                }
            }
        }
    }
}
