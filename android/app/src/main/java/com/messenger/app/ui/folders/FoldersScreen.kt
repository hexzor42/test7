package com.messenger.app.ui.folders

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.messenger.app.data.remote.ApiService
import com.messenger.app.data.remote.dto.FolderDto
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FoldersScreen(api: ApiService, onBack:()->Unit){
    var folders by remember{ mutableStateOf<List<FolderDto>>(emptyList()) }
    var title by remember{ mutableStateOf("") }
    var icon by remember{ mutableStateOf("📁") }
    val scope = rememberCoroutineScope()
    suspend fun load(){ try{ folders = api.folders() } catch(e: Exception){} }
    LaunchedEffect(Unit){ load() }
    Scaffold(topBar={ TopAppBar(title={ Text("Папки чатов") }, navigationIcon={ IconButton(onClick=onBack){ Icon(Icons.Default.ArrowBack,null)} }) }){
        pad ->
        Column(Modifier.padding(pad).padding(16.dp)){
            Text("Папки как в Telegram — сортируйте чаты", style=MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(12.dp))
            OutlinedTextField(value=title, onValueChange={title=it}, label={ Text("Название папки") }, modifier=Modifier.fillMaxWidth())
            OutlinedTextField(value=icon, onValueChange={icon=it}, label={ Text("Иконка эмодзи") }, modifier=Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            Button(onClick={ scope.launch{ try{ api.createFolder(mapOf("title" to title, "icon" to icon)); title=""; load() } catch(e: Exception){} } }, enabled=title.isNotBlank()){ Text("Создать папку") }
            Spacer(Modifier.height(16.dp)); Divider(); Spacer(Modifier.height(12.dp))
            LazyColumn{
                items(folders, key={it.id}){ f ->
                    ListItem(
                        headlineContent={ Text("${f.icon} ${f.title}") },
                        supportingContent={ Text("${f.chatIds.size} чатов • ID: ${f.chatIds.joinToString()}") },
                        trailingContent={
                            Row{
                                IconButton(onClick={ scope.launch{ try{ api.deleteFolder(f.id); load()} catch(e: Exception){} } }){ Icon(Icons.Default.Delete, null) }
                            }
                        },
                        modifier=Modifier.clickable{}
                    )
                    Divider()
                }
            }
            Text("Добавить чат в папку: POST /api/folders/{id}/chats {chatId}", style=MaterialTheme.typography.labelSmall, color=MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
