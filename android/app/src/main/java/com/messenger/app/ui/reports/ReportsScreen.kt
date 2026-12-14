package com.messenger.app.ui.reports

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.messenger.app.data.remote.ApiService
import kotlinx.coroutines.launch

private val REASONS = listOf(
    "spam" to "Спам",
    "scam" to "Мошенничество",
    "harassment" to "Оскорбления / травля",
    "fake" to "Фейк / выдаёт себя за другого",
    "nsfw" to "Неприемлемый контент 18+",
    "violence" to "Насилие / угрозы",
    "other" to "Другое"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportsScreen(api: ApiService, onBack: () -> Unit) {
    var reports by remember { mutableStateOf<List<Map<String,Any>>>(emptyList()) }
    var isAdmin by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(true) }
    var showCreate by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    suspend fun refresh() {
        try {
            val r = api.reports()
            @Suppress("UNCHECKED_CAST")
            reports = (r["reports"] as? List<Map<String,Any>>) ?: emptyList()
            isAdmin = r["isAdmin"] as? Boolean ?: false
        } catch (_:Exception) {}
        loading=false
    }
    LaunchedEffect(Unit){ refresh() }

    Scaffold(
        topBar = { TopAppBar(title={ Text(if(isAdmin) "Жалобы (админ)" else "Мои жалобы") }, navigationIcon={ IconButton(onClick=onBack){ Icon(Icons.Default.ArrowBack,null)} }) },
        floatingActionButton = { FloatingActionButton(onClick={ showCreate=true }){ Icon(Icons.Default.Flag,null)} }
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            if(loading) Box(Modifier.fillMaxSize(), contentAlignment=Alignment.Center){ CircularProgressIndicator() }
            else if(reports.isEmpty()) Box(Modifier.fillMaxSize().padding(24.dp), contentAlignment=Alignment.Center){
                Column(horizontalAlignment=Alignment.CenterHorizontally){
                    Icon(Icons.Default.Shield, null, Modifier.size(56.dp), tint=MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.height(12.dp))
                    Text("Пока нет жалоб", style=MaterialTheme.typography.titleMedium)
                    Text("Нажми на флаг на сообщении или в профиле, чтобы пожаловаться.", style=MaterialTheme.typography.bodySmall)
                }
            } else {
                LazyColumn(Modifier.fillMaxSize()) {
                    items(reports) { r ->
                        ReportRow(r, isAdmin,
                            onReview={ action ->
                                scope.launch{ try{ api.reviewReport((r["id"] as Double).toInt(), mapOf("action" to action)); refresh() } catch(e: Exception){} }
                            }
                        )
                        Divider()
                    }
                }
            }
        }
    }
    if(showCreate){
        // Быстрый диалог жалобы
        var targetType by remember{ mutableStateOf("user") }
        var targetUserId by remember{ mutableStateOf("") }
        var targetMessageId by remember{ mutableStateOf("") }
        var reason by remember{ mutableStateOf("spam") }
        var desc by remember{ mutableStateOf("") }
        var expanded by remember{ mutableStateOf(false) }
        AlertDialog(
            onDismissRequest={ showCreate=false },
            title={ Text("Новая жалоба") },
            text={
                Column {
                    Row{
                        FilterChip(selected=targetType=="user", onClick={ targetType="user" }, label={ Text("На аккаунт") })
                        Spacer(Modifier.width(8.dp))
                        FilterChip(selected=targetType=="message", onClick={ targetType="message" }, label={ Text("На сообщение") })
                    }
                    Spacer(Modifier.height(8.dp))
                    if(targetType=="user") OutlinedTextField(value=targetUserId, onValueChange={targetUserId=it}, label={ Text("ID пользователя")}, singleLine=true)
                    else OutlinedTextField(value=targetMessageId, onValueChange={targetMessageId=it}, label={ Text("ID сообщения")}, singleLine=true)
                    Spacer(Modifier.height(8.dp))
                    ExposedDropdownMenuBox(expanded=expanded, onExpandedChange={ expanded=!expanded }){
                        OutlinedTextField(value=REASONS.find{ it.first==reason }?.second ?: reason, onValueChange={}, readOnly=true, label={ Text("Причина")}, trailingIcon={ ExposedDropdownMenuDefaults.TrailingIcon(expanded=expanded) }, modifier=Modifier.menuAnchor(), singleLine=true)
                        ExposedDropdownMenu(expanded=expanded, onDismissRequest={ expanded=false }){
                            REASONS.forEach{ (k,v) -> DropdownMenuItem(text={ Text(v)}, onClick={ reason=k; expanded=false }) }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    OutlinedTextField(value=desc, onValueChange={desc=it}, label={ Text("Описание (необязательно)")}, maxLines=3)
                }
            },
            confirmButton={
                TextButton(onClick={
                    scope.launch{
                        try{
                            val body = mutableMapOf<String, Any?>("targetType" to targetType, "reason" to reason, "description" to desc.ifBlank{ null })
                            if(targetType=="user") body["targetUserId"] = targetUserId.toIntOrNull() ?: 0 else body["targetMessageId"] = targetMessageId.toIntOrNull() ?: 0
                            api.createReport(body); showCreate=false; refresh()
                        } catch(e: Exception){}
                    }
                }){ Text("Отправить") }
            },
            dismissButton={ TextButton(onClick={ showCreate=false }){ Text("Отмена") } }
        )
    }
}

@Composable
private fun ReportRow(r: Map<String,Any>, isAdmin:Boolean, onReview:(String)->Unit){
    val status = r["status"] as? String ?: "pending"
    val reason = r["reason"] as? String ?: ""
    val targetType = r["target_type"] as? String ?: r["targetType"] as? String ?: ""
    val reporter = r["reporter_username"] as? String ?: (r["reporter_id"]?.toString() ?: "")
    ListItem(
        headlineContent={ Text("#${(r["id"] as? Double)?.toInt() ?: r["id"].toString()} • $targetType • $reason") },
        supportingContent={ Column{ Text("От: $reporter • Статус: $status"); if(r["description"]!=null) Text(r["description"].toString(), style=MaterialTheme.typography.bodySmall) } },
        leadingContent={ Icon(when(status){ "pending"->Icons.Default.HourglassTop; "resolved"->Icons.Default.CheckCircle; "rejected"->Icons.Default.Block; else->Icons.Default.Flag }, null) },
        trailingContent={
            if(isAdmin && status=="pending"){
                Row{
                    TextButton(onClick={ onReview("resolved") }){ Text("✓") }
                    TextButton(onClick={ onReview("rejected") }){ Text("✕") }
                }
            }
        }
    )
}
