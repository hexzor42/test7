package com.messenger.app.ui.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import com.messenger.app.data.local.ThemeManager
import com.messenger.app.data.remote.ApiService
import com.messenger.app.data.remote.dto.UserDto
import com.messenger.app.ui.common.CaduceiBottomNav
import com.messenger.app.ui.common.CaduceiTab
import com.messenger.app.ui.components.BrandMark
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(api: ApiService, onBack: () -> Unit, onProfile: () -> Unit = {}, onSessions: () -> Unit = {}, onLogout: () -> Unit = {}, onAuth: () -> Unit = {}) {
    val ctx = LocalContext.current
    val themeManager = remember { ThemeManager(ctx) }
    val isDark by themeManager.darkFlow.collectAsState(initial = false)
    val scope = rememberCoroutineScope()
    var me by remember { mutableStateOf<UserDto?>(null) }
    var loadingMe by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) {
        try { me = api.me() } catch (_: Exception) {} finally { loadingMe = false }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            Column(Modifier.background(MaterialTheme.colorScheme.surface)) {
                Row(modifier = Modifier.fillMaxWidth().statusBarsPadding().height(60.dp).padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically) { BrandMark(30.dp); Spacer(Modifier.width(9.dp)); Text("Caducei", fontWeight = FontWeight.ExtraBold, fontSize = 18.sp) }
                    IconButton(onClick = { scope.launch { themeManager.setDark(!isDark) } }) { Icon(Icons.Default.DarkMode, null, tint = if (isDark) MaterialTheme.colorScheme.primary else Color(0xFF655E6D)) }
                }
            }
        },
        bottomBar = {
            Column {
                Divider(color = MaterialTheme.colorScheme.outlineVariant)
                CaduceiBottomNav(current = CaduceiTab.Settings, onSelect = { onBack() })
            }
        }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
            Row(modifier = Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Column { Text("Настройки", fontSize = 25.sp, fontWeight = FontWeight.Bold); Text("Настройте Caducei под себя", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(top = 4.dp)) }
            }
            Spacer(Modifier.height(12.dp))
            // profile card — не показываем шаблонное имя пока грузится
            if (loadingMe) {
                Surface(shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surfaceVariant, modifier = Modifier.fillMaxWidth().height(90.dp)) {
                    Box(contentAlignment = Alignment.Center) { CircularProgressIndicator(modifier = Modifier.size(24.dp)) }
                }
            } else {
                Surface(shape = RoundedCornerShape(22.dp), color = Color(0xFF706092), modifier = Modifier.fillMaxWidth().clickable { onProfile() }) {
                    Row(Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(modifier = Modifier.size(58.dp).clip(CircleShape).background(Color.White.copy(0.2f)), contentAlignment = Alignment.Center) {
                            val initials = (me?.displayName?.take(2) ?: "?").uppercase()
                            Text(initials, color = Color.White, fontWeight = FontWeight.Bold, fontSize = 17.sp)
                        }
                        Spacer(Modifier.width(13.dp))
                        Column(Modifier.weight(1f)) {
                            Text(me?.displayName ?: "", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Text(if (me?.username != null) "@${me!!.username}" else "", color = Color.White.copy(0.8f), fontSize = 10.sp)
                        }
                        Text("›", color = Color.White.copy(0.8f), fontSize = 22.sp)
                    }
                }
            }
            Spacer(Modifier.height(14.dp))
            Section("Аккаунт") {
                SettingRow(icon = Icons.Default.Email, title = "Электронная почта", subtitle = "Изменить адрес и способы входа", onClick = onAuth)
                SettingRow(icon = Icons.Default.PhoneAndroid, title = "Устройства", subtitle = "Сессии и связанные устройства", onClick = onSessions)
                SettingRow(icon = Icons.Default.Lock, title = "Приватность и безопасность", subtitle = "Шифрование, блокировка, сессии", onClick = onSessions)
            }
            Section("Внешний вид") {
                SettingToggleRow(title = "Тёмная тема", subtitle = if (isDark) "Включена" else "Комфортно вечером и ночью", checked = isDark, onToggle = { scope.launch { themeManager.setDark(it) } })
                val fontScale by themeManager.fontScaleFlow.collectAsState(initial = 1f)
                SectionFontSize(fontScale = fontScale, onSelect = { v -> scope.launch { themeManager.setFontScale(v) } })
                val wallpaperIdx by themeManager.wallpaperFlow.collectAsState(initial = 0)
                SectionWallpaper(selected = wallpaperIdx, onSelect = { v -> scope.launch { themeManager.setWallpaper(v) } })
            }
            Section("Помощь") {
                SettingRow(icon = Icons.Default.Help, title = "Справочный центр", subtitle = "Ответы и поддержка", onClick = {})
            }
            Spacer(Modifier.height(12.dp))
            OutlinedButton(onClick = onLogout, modifier = Modifier.fillMaxWidth(), shape = RoundedCornerShape(14.dp), colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                Icon(Icons.Default.Logout, null, modifier = Modifier.size(16.dp)); Spacer(Modifier.width(8.dp)); Text("Выйти")
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    Text(title.uppercase(), fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF948E9A), modifier = Modifier.padding(horizontal = 5.dp, vertical = 8.dp))
    Surface(shape = RoundedCornerShape(19.dp), color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), content = content)
    }
    Spacer(Modifier.height(8.dp))
}

@Composable
private fun SettingRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String, onClick: () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF1EDF6)), contentAlignment = Alignment.Center) { Icon(icon, null, tint = Color(0xFF7561A8), modifier = Modifier.size(17.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text(subtitle, fontSize = 11.sp, color = Color(0xFF99939E), fontWeight = FontWeight.Medium) }
        Text("›", color = Color(0xFFB0ABB5), fontSize = 19.sp)
    }
    Divider(color = Color(0xFFF3F1F4), thickness = 1.dp)
}

@Composable
private fun SectionFontSize(fontScale: Float, onSelect: (Float)->Unit) {
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF1EDF6)), contentAlignment = Alignment.Center) { Icon(Icons.Default.TextFields, null, tint=Color(0xFF7561A8), modifier=Modifier.size(17.dp)) }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) { Text("Размер текста", fontSize=13.sp, fontWeight=FontWeight.SemiBold); Text("Мелкий / Обычный / Крупный", fontSize=11.sp, color=Color(0xFF99939E)) }
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier=Modifier.fillMaxWidth()) {
            listOf(0.85f to "Мелкий", 1f to "Обычный", 1.15f to "Крупный").forEach { (v,label) ->
                val sel = fontScale==v
                FilterChip(selected = sel, onClick={onSelect(v)}, label={Text(label, fontSize=12.sp, fontWeight=FontWeight.Bold)}, colors=FilterChipDefaults.filterChipColors(selectedContainerColor=Color(0xFF7561A8), selectedLabelColor=Color.White))
            }
        }
        Text("Пример: Привет, как дела? — размер ${when(fontScale){0.85f->"14sp";1.15f->"18sp";else->"16sp"}}", fontSize = (13*fontScale).sp, color=Color(0xFF7561A8), modifier=Modifier.padding(top=6.dp))
    }
    Divider(color=Color(0xFFF3F1F4))
}
@Composable
private fun SectionWallpaper(selected:Int, onSelect:(Int)->Unit){
    Column(Modifier.fillMaxWidth().padding(vertical=8.dp)){
        Row(verticalAlignment=Alignment.CenterVertically){
            Box(Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF1EDF6)), contentAlignment=Alignment.Center){ Icon(Icons.Default.Wallpaper, null, tint=Color(0xFF7561A8), modifier=Modifier.size(17.dp))}
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)){ Text("Фон чатов", fontSize=13.sp, fontWeight=FontWeight.SemiBold); Text("Светлый / Тёмный / Градиент", fontSize=11.sp, color=Color(0xFF99939E))}
        }
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement=Arrangement.spacedBy(8.dp)){
            listOf(0 to "Светлый", 1 to "Тёмный", 2 to "Градиент").forEach{ (idx,label) ->
                val sel = selected==idx
                FilterChip(selected=sel, onClick={onSelect(idx)}, label={Text(label, fontSize=11.sp)}, colors=FilterChipDefaults.filterChipColors(selectedContainerColor=Color(0xFF7561A8), selectedLabelColor=Color.White))
            }
        }
    }
    Divider(color=Color(0xFFF3F1F4))
}

@Composable
private fun SettingToggleRow(title: String, subtitle: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(modifier = Modifier.fillMaxWidth().clickable { onToggle(!checked) }.padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(34.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFF1EDF6)), contentAlignment = Alignment.Center) { Icon(Icons.Default.DarkMode, null, tint = Color(0xFF7561A8), modifier = Modifier.size(17.dp)) }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) { Text(title, fontSize = 13.sp, fontWeight = FontWeight.SemiBold); Text(subtitle, fontSize = 11.sp, color = Color(0xFF99939E), fontWeight = FontWeight.Medium) }
        Switch(checked = checked, onCheckedChange = onToggle, colors = SwitchDefaults.colors(checkedTrackColor = Color(0xFF7561A8)))
    }
    Divider(color = Color(0xFFF3F1F4))
}
