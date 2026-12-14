package com.messenger.app.ui.bots

import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.messenger.app.data.remote.ApiService
import com.messenger.app.data.remote.dto.BotDto
import kotlinx.coroutines.launch
import com.messenger.app.ui.bots.CryptoPaySheet

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BotsScreen(api: ApiService, onBack:()->Unit){
    var bots by remember{ mutableStateOf<List<BotDto>>(emptyList()) }
    var username by remember{ mutableStateOf("") }
    var displayName by remember{ mutableStateOf("") }
    var desc by remember{ mutableStateOf("") }
    var demoChatId by remember{ mutableStateOf("") }
    val ctx = LocalContext.current
    val scope=rememberCoroutineScope()
    suspend fun load(){ try{ bots=api.bots() } catch(e: Exception){} }
    LaunchedEffect(Unit){ load() }
    Scaffold(topBar={ TopAppBar(title={ Text("Боты") }, navigationIcon={ IconButton(onClick=onBack){ Icon(Icons.Default.ArrowBack,null)} }) }){
        pad->
        Column(Modifier.padding(pad).padding(16.dp)){
            Card(colors=CardDefaults.cardColors(containerColor=MaterialTheme.colorScheme.secondaryContainer)){
                Column(Modifier.padding(12.dp)){
                    Text("Создайте бота как в @BotFather", style=MaterialTheme.typography.titleSmall)
                    Text("Бот получает токен и отвечает через POST /api/bot/:token/sendMessage. Есть webhook и команды /start /help. Демо: создайте 'echo' — он отвечает на /echo.", style=MaterialTheme.typography.bodySmall)
                }
            }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(value=username, onValueChange={username=it}, label={Text("username (a-z0_, 3-32)")}, modifier=Modifier.fillMaxWidth())
            OutlinedTextField(value=displayName, onValueChange={displayName=it}, label={Text("Имя")}, modifier=Modifier.fillMaxWidth())
            OutlinedTextField(value=desc, onValueChange={desc=it}, label={Text("Описание")}, modifier=Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Button(onClick={ scope.launch{ try{ val b=api.createBot(mapOf("username" to username, "displayName" to displayName.ifBlank{username}, "description" to desc)); bots=bots+b; username=""; displayName=""; desc="" } catch(e:Exception){} } }, enabled=username.length>=3){ Text("Создать бота") }
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(value=demoChatId, onValueChange={demoChatId=it}, label={Text("ID чата для теста инлайн-кнопок")}, modifier=Modifier.fillMaxWidth(), placeholder={Text("напр. 1")})
            Button(onClick={
                scope.launch{
                    val cid = demoChatId.toIntOrNull() ?: return@launch
                    val tok = bots.firstOrNull()?.token ?: return@launch
                    try{
                        api.botSendMessage(tok, mapOf(
                            "chatId" to cid,
                            "text" to "Выберите действие:",
                            "replyMarkup" to mapOf("inline_keyboard" to listOf(
                                listOf(mapOf("text" to "✅ Принять", "callback_data" to "accept"), mapOf("text" to "❌ Отклонить", "callback_data" to "decline")),
                                listOf(mapOf("text" to "🔗 Открыть", "url" to "https://example.com"))
                            ))
                        ))
                        Toast.makeText(ctx,"Инлайн-кнопки отправлены ✓", Toast.LENGTH_SHORT).show()
                    } catch(e:Exception){ Toast.makeText(ctx, e.message ?: "Ошибка", Toast.LENGTH_SHORT).show() }
                }
            }, enabled=bots.isNotEmpty() && demoChatId.isNotBlank()){ Text("Отправить инлайн-кнопки (демо)") }
            var showCrypto by remember{ mutableStateOf(false) }
            var selectedBotId by remember{ mutableStateOf<Int?>(null) }
            Button(onClick={ showCrypto=!showCrypto }){ Text(if(showCrypto) "Скрыть оплату криптой" else "💰 Крипто-платежи ботов (RU)") }
            if(showCrypto){
                Spacer(Modifier.height(8.dp))
                CryptoPaySheet(api=api, botId=selectedBotId ?: bots.firstOrNull()?.id, chatId=demoChatId.toIntOrNull())
            }
            Spacer(Modifier.height(16.dp))
            Text("Мои боты:", style=MaterialTheme.typography.titleMedium)
            LazyColumn{
                items(bots, key={it.id}){ b ->
                    ListItem(headlineContent={ Text("🤖 @${b.username} — ${b.displayName}") },
                        supportingContent={ Text("токен: ${b.token?.take(20)}…\n${b.description ?: ""}") },
                        leadingContent={ Icon(Icons.Default.SmartToy,null) },
                        modifier = Modifier.clickable(onClick = { selectedBotId = b.id; showCrypto=true }))
                    Divider()
                }
            }
        }
    }
}
