package com.messenger.app.ui.calls

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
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
import androidx.compose.ui.unit.dp
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.messenger.app.data.remote.ApiService
import com.messenger.app.data.remote.SocketManager
import com.messenger.app.data.remote.WebRtcManager
import com.messenger.app.data.remote.dto.SfuParticipantDto
import kotlinx.coroutines.launch

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun SfuCallScreen(roomId:Int, chatId:Int, api:ApiService, socket:SocketManager, onLeave:()->Unit){
    val ctx=LocalContext.current
    var participants by remember{ mutableStateOf<List<SfuParticipantDto>>(emptyList()) }
    var title by remember{ mutableStateOf("Групповой звонок") }
    var isMuted by remember{ mutableStateOf(false) }
    var isVideoOn by remember{ mutableStateOf(false) }
    var isScreenShare by remember{ mutableStateOf(false) }
    var isRecording by remember{ mutableStateOf(false) }
    var recordings by remember{ mutableStateOf<List<Map<String,Any>>>(emptyList()) }
    val scope=rememberCoroutineScope()
    val micPerm = rememberPermissionState(Manifest.permission.RECORD_AUDIO)
    val camPerm = rememberPermissionState(Manifest.permission.CAMERA)

    suspend fun refresh(){
        try{
            val r = api.sfuRoom(roomId)
            title = r.title ?: "Групповой звонок"
            participants = r.participants ?: emptyList()
        } catch(e: Exception){}
    }
    LaunchedEffect(roomId){
        if(!micPerm.status.isGranted) micPerm.launchPermissionRequest()
        refresh()
        socket.sfuJoin(roomId)
        launch{ socket.sfuRoom.collect{ if(it.roomId==roomId) refresh() } }
        launch{ socket.sfuOffer.collect{ /* SFU: peer offer -> answer */ } }
        launch{ socket.sfuIce.collect{ /* add ice */ } }
    }
    DisposableEffect(roomId){
        onDispose{
            scope.launch{ try{ api.leaveSfu(roomId); socket.sfuLeave(roomId) } catch(e: Exception){} }
        }
    }

    Box(modifier=Modifier.fillMaxSize().background(Color(0xFF0E1621))){
        Column(Modifier.fillMaxSize()){
            // header как в Telegram group call
            Surface(color=Color(0xFF17212B)){
                Row(Modifier.fillMaxWidth().padding(12.dp), verticalAlignment=Alignment.CenterVertically){
                    Column(Modifier.weight(1f)){
                        Text(title, color=Color.White, style=MaterialTheme.typography.titleMedium)
                        Text("${participants.size} участников • SFU", color=Color.White.copy(0.7f), style=MaterialTheme.typography.labelSmall)
                    }
                    IconButton(onClick={ scope.launch{ try{ api.endSfu(roomId) } catch(e: Exception){}; onLeave() }}){ Icon(Icons.Default.Close, null, tint=Color.White) }
                }
            }
            // grid участников
            LazyVerticalGrid(columns=GridCells.Fixed(2), modifier=Modifier.weight(1f).padding(8.dp), verticalArrangement=Arrangement.spacedBy(8.dp), horizontalArrangement=Arrangement.spacedBy(8.dp)){
                items(participants, key={it.user_id}){ p ->
                    Box(modifier=Modifier.aspectRatio(0.75f).clip(RoundedCornerShape(16.dp)).background(Color(0xFF17212B)), contentAlignment=Alignment.Center){
                        Column(horizontalAlignment=Alignment.CenterHorizontally){
                            Surface(shape=CircleShape, color=MaterialTheme.colorScheme.primary, modifier=Modifier.size(64.dp)){
                                Box(contentAlignment=Alignment.Center){ Text(p.display_name?.take(1) ?: "?", color=Color.White) }
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(p.display_name ?: "User ${p.user_id}", color=Color.White, style=MaterialTheme.typography.bodyMedium)
                            Row(verticalAlignment=Alignment.CenterVertically, horizontalArrangement=Arrangement.spacedBy(4.dp)){
                                if(p.is_muted==1) Icon(Icons.Default.MicOff, null, tint=Color.Red, modifier=Modifier.size(14.dp))
                                else Icon(Icons.Default.Mic, null, tint=Color.Green, modifier=Modifier.size(14.dp))
                                if(p.is_video_on==1) Icon(Icons.Default.Videocam, null, tint=Color.White, modifier=Modifier.size(14.dp))
                                if(p.is_screen_share==1) Icon(Icons.Default.ScreenShare, null, tint=Color.Cyan, modifier=Modifier.size(14.dp))
                            }
                        }
                        if(p.user_id==participants.firstOrNull()?.user_id) Box(Modifier.align(Alignment.TopStart).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(8.dp)).padding(6.dp,2.dp)){ Text("SPEAKER", color=Color.White, style=MaterialTheme.typography.labelSmall) }
                    }
                }
            }
            // записи
            if(recordings.isNotEmpty()){
                Card(colors=CardDefaults.cardColors(containerColor=Color(0xFF1A2836)), modifier=Modifier.fillMaxWidth().padding(8.dp)){
                    Column(Modifier.padding(8.dp)){ Text("🎙 Записи комнаты:", color=Color.White, style=MaterialTheme.typography.labelMedium)
                        recordings.forEach{ r -> Text("• ${r["file_url"] ?: r["fileUrl"]} • ${r["duration"] ?: 0}с • ${r["status"]}", color=Color.White.copy(0.8f), style=MaterialTheme.typography.labelSmall) }
                    }
                }
            }
            // controls как в Telegram
            Surface(color=Color(0xFF17212B), tonalElevation=8.dp){
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement=Arrangement.SpaceEvenly, verticalAlignment=Alignment.CenterVertically){
                    FilledIconButton(onClick={
                        isMuted=!isMuted
                        scope.launch{ try{ api.sfuMedia(roomId, mapOf("isMuted" to isMuted, "isVideoOn" to isVideoOn, "isScreenShare" to isScreenShare)); socket.sfuLeave(roomId) } catch(e: Exception){} }
                    }, colors=IconButtonDefaults.filledIconButtonColors(containerColor=if(isMuted) Color.Red else Color(0xFF2AABEE)), modifier=Modifier.size(56.dp)){
                        Icon(if(isMuted) Icons.Default.MicOff else Icons.Default.Mic, null, tint=Color.White)
                    }
                    FilledIconButton(onClick={
                        isVideoOn=!isVideoOn
                        if(isVideoOn && !camPerm.status.isGranted) camPerm.launchPermissionRequest()
                        scope.launch{ api.sfuMedia(roomId, mapOf("isMuted" to isMuted, "isVideoOn" to isVideoOn, "isScreenShare" to isScreenShare)) }
                    }, colors=IconButtonDefaults.filledIconButtonColors(containerColor=if(isVideoOn) Color(0xFF2AABEE) else Color.Gray), modifier=Modifier.size(56.dp)){
                        Icon(if(isVideoOn) Icons.Default.Videocam else Icons.Default.VideocamOff, null, tint=Color.White)
                    }
                    FilledIconButton(onClick={
                        isScreenShare=!isScreenShare
                        scope.launch{ api.sfuMedia(roomId, mapOf("isMuted" to isMuted, "isVideoOn" to isVideoOn, "isScreenShare" to isScreenShare)) }
                    }, modifier=Modifier.size(56.dp)){ Icon(Icons.Default.ScreenShare, null) }
                    FilledIconButton(onClick={
                        scope.launch{
                            try{
                                if(!isRecording){ api.sfuRecordStart(roomId); isRecording=true } else { api.sfuRecordStop(roomId); isRecording=false }
                                try{ recordings = api.sfuRecordings(roomId) } catch(e: Exception){}
                            } catch(e: Exception){}
                        }
                    }, colors=IconButtonDefaults.filledIconButtonColors(containerColor=if(isRecording) Color.Red else Color(0xFF2AABEE)), modifier=Modifier.size(56.dp)){
                        Icon(if(isRecording) Icons.Default.Stop else Icons.Default.FiberManualRecord, null, tint=Color.White)
                    }
                    FilledIconButton(onClick={ scope.launch{ try{ api.leaveSfu(roomId); socket.sfuLeave(roomId) } catch(e: Exception){}; onLeave() } }, colors=IconButtonDefaults.filledIconButtonColors(containerColor=Color.Red), modifier=Modifier.size(64.dp)){
                        Icon(Icons.Default.CallEnd, null, tint=Color.White)
                    }
                }
            }
            Text("SFU: сервер форвардит потоки, не миксует — как в Telegram. До 50 участников.", color=Color.White.copy(0.5f), style=MaterialTheme.typography.labelSmall, modifier=Modifier.padding(8.dp))
        }
    }
}
