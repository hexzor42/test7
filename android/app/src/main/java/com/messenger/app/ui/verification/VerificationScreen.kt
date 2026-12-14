package com.messenger.app.ui.verification

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.messenger.app.data.remote.ApiService
import com.messenger.app.ui.components.VerifiedBadge
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VerificationScreen(api: ApiService, onBack: ()->Unit){
    var me by remember{ mutableStateOf<com.messenger.app.data.remote.dto.VerificationMeDto?>(null) }
    var myId by remember{ mutableStateOf<Int?>(null) }
    var isAdmin by remember{ mutableStateOf(false) }
    var pending by remember{ mutableStateOf<List<Map<String,Any>>>(emptyList()) }
    var loading by remember{ mutableStateOf(true) }
    val scope = rememberCoroutineScope()

    suspend fun refresh(){
        try{ me = api.verificationMe() } catch(e: Exception){}
        try{ myId = api.me().id; isAdmin = api.me().isAdmin } catch(e: Exception){}
        if(isAdmin) {
            try{
                val r = api.verificationRequests()
                @Suppress("UNCHECKED_CAST")
                pending = (r["requests"] as? List<Map<String,Any>>) ?: emptyList()
            } catch(e: Exception){}
        }
        loading=false
    }
    LaunchedEffect(Unit){ refresh() }

    var showRequest by remember{ mutableStateOf(false) }

    Scaffold(
        topBar = { TopAppBar(title={ Text("Верификация") }, navigationIcon={ IconButton(onClick=onBack){ Icon(Icons.Default.ArrowBack,null) } }) }
    ){ pad ->
        if(loading) Box(Modifier.padding(pad).fillMaxSize(), contentAlignment=Alignment.Center){ CircularProgressIndicator() }
        else Column(Modifier.padding(pad).fillMaxSize().padding(16.dp)){
            // Мой статус
            Card(Modifier.fillMaxWidth(), colors=CardDefaults.cardColors(containerColor= if(me?.isVerified==true) Color(0xFFE8F5E9) else MaterialTheme.colorScheme.surfaceVariant)){
                Column(Modifier.padding(16.dp)){
                    Row(verticalAlignment=Alignment.CenterVertically){
                        if(me?.isVerified==true) VerifiedBadge(badge=me?.badge, size=24.dp) else Icon(Icons.Default.Verified, null, Modifier.size(24.dp))
                        Spacer(Modifier.width(10.dp))
                        Text(if(me?.isVerified==true) "Вы верифицированы ★ ${me?.badge}" else "Нет галочки", style=MaterialTheme.typography.titleMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(if(me?.isVerified==true) "Галочка отображается возле вашего имени во всех чатах и поисках. Badge: ${me?.badge}" else "Получите синюю галочку — как в Telegram. Оставьте заявку, админ проверит.", style=MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(12.dp))
                    if(me?.isVerified!=true){
                        Button(onClick={ showRequest=true }){ Icon(Icons.Default.VerifiedUser,null, Modifier.size(16.dp)); Spacer(Modifier.width(6.dp)); Text("Запросить верификацию") }
                    } else {
                        AssistChip(onClick={}, label={ Text("Верифицирован") }, leadingIcon={ VerifiedBadge(size=14.dp) })
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            if(me?.requests?.isNotEmpty()==true){
                Text("Мои заявки:", style=MaterialTheme.typography.titleSmall)
                me?.requests?.forEach{ r ->
                    Card(Modifier.fillMaxWidth().padding(vertical=4.dp)){
                        ListItem(headlineContent={ Text("#${r.id} • ${r.status}")}, supportingContent={ Text(r.reason)}, trailingContent={ Text(if(r.status=="pending") "⏳" else if(r.status=="approved") "✓" else "✕") })
                    }
                }
                Spacer(Modifier.height(16.dp))
            }
            if(isAdmin){
                Divider(); Spacer(Modifier.height(12.dp))
                Text("Заявки на проверку (админ):", style=MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                if(pending.isEmpty()) Text("Нет pending заявок.", style=MaterialTheme.typography.bodySmall)
                else LazyColumn(Modifier.fillMaxWidth().weight(1f)){
                    items(pending, key={ (it["id"] as? Double)?.toInt()?.toString() ?: it["id"].toString() }){ r ->
                        Card(Modifier.fillMaxWidth().padding(vertical=4.dp)){
                            ListItem(
                                headlineContent={ Text("${r["display_name"] ?: r["username"] ?: "User #${r["user_id"]}"} ") },
                                supportingContent={ Column{ Text("ID:${r["id"]} • user:${r["user_id"]} • ${r["reason"]}"); if(r["docs_url"]!=null) Text("Доки: ${r["docs_url"]}", style=MaterialTheme.typography.bodySmall) } },
                                trailingContent={
                                    Row{
                                        IconButton(onClick={ scope.launch{ try{ api.approveVerification((r["id"] as Double).toInt(), mapOf("badge" to "blue")); refresh() } catch(e: Exception){} } }){ Icon(Icons.Default.CheckCircle,null, tint=Color(0xFF2E7D32)) }
                                        IconButton(onClick={ scope.launch{ try{ api.rejectVerification((r["id"] as Double).toInt()); refresh() } catch(e: Exception){} } }){ Icon(Icons.Default.Cancel,null, tint=MaterialTheme.colorScheme.error) }
                                    }
                                }
                            )
                        }
                    }
                }
                // Прямая верификация по ID
                var directId by remember{ mutableStateOf("") }
                Row(verticalAlignment=Alignment.CenterVertically, modifier=Modifier.padding(top=12.dp)){
                    OutlinedTextField(value=directId, onValueChange={directId=it}, label={ Text("ID пользователя")}, singleLine=true, modifier=Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    Button(onClick={ scope.launch{ val id=directId.toIntOrNull() ?: return@launch; try{ api.setUserVerify(id, mapOf("verified" to true, "badge" to "blue")); refresh() } catch(e: Exception){} } }){ Text("Выдать ✓") }
                    Spacer(Modifier.width(4.dp))
                    OutlinedButton(onClick={ scope.launch{ val id=directId.toIntOrNull() ?: return@launch; try{ api.setUserVerify(id, mapOf("verified" to false)); refresh() } catch(e: Exception){} } }){ Text("Снять") }
                }
            }
        }
    }
    if(showRequest){
        var reason by remember{ mutableStateOf("") }
        var docsUrl by remember{ mutableStateOf("") }
        var err by remember{ mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest={ showRequest=false },
            title={ Text("Заявка на верификацию") },
            text={
                Column{
                    Text("Напишите, почему вам нужна галочка (блогер, компания, публичная личность?). Админ проверит вручную.", style=MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value=reason, onValueChange={reason=it}, label={ Text("Причина (мин. 10 символов)")}, minLines=3)
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value=docsUrl, onValueChange={docsUrl=it}, label={ Text("Ссылка на доки/сайт (необязательно)")}, singleLine=true)
                    if(err!=null){ Spacer(Modifier.height(6.dp)); Text(err!!, color=MaterialTheme.colorScheme.error, style=MaterialTheme.typography.bodySmall) }
                }
            },
            confirmButton={
                TextButton(onClick={
                    if(reason.length<10){ err="Минимум 10 символов"; return@TextButton }
                    scope.launch{
                        try{ api.requestVerification(mapOf("reason" to reason, "docsUrl" to docsUrl.ifBlank{ null })); showRequest=false; refresh() } catch(e:Exception){ err=e.message }
                    }
                }){ Text("Отправить") }
            },
            dismissButton={ TextButton(onClick={ showRequest=false }){ Text("Отмена") } }
        )
    }
}
