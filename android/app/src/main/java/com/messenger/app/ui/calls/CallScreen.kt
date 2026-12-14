package com.messenger.app.ui.calls

import android.Manifest
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.isGranted
import com.google.accompanist.permissions.rememberPermissionState
import com.messenger.app.data.remote.ApiService
import com.messenger.app.data.remote.SocketManager
import com.messenger.app.data.remote.WebRtcManager
import kotlinx.coroutines.launch

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun CallScreen(callId:Int, peerId:Int, isOutgoing:Boolean, isVideo:Boolean, peerName:String, api:ApiService, socket:SocketManager, onHangup:()->Unit){
    val ctx=LocalContext.current
    var status by remember{ mutableStateOf(if(isOutgoing) "Вызов..." else "Входящий вызов") }
    var durationSec by remember{ mutableStateOf(0) }
    var micOn by remember{ mutableStateOf(true) }
    var camOn by remember{ mutableStateOf(isVideo) }
    var accepted by remember { mutableStateOf(isOutgoing) }
    val scope=rememberCoroutineScope()
    val micPerm = rememberPermissionState(Manifest.permission.RECORD_AUDIO)
    val camPerm = rememberPermissionState(Manifest.permission.CAMERA)
    val webrtc = remember{ WebRtcManager(ctx, socket) }

    LaunchedEffect(Unit){
        // permissions first — without them WebRTC will fail silently
        if(!micPerm.status.isGranted) micPerm.launchPermissionRequest()
        if(isVideo && !camPerm.status.isGranted) camPerm.launchPermissionRequest()

        // wait a bit for permissions dialog
        kotlinx.coroutines.delay(400)
        webrtc.initCall(peerId, callId, isVideo)

        launch{ socket.callAccepted.collect{ status="Разговор"; accepted=true } }
        launch{ socket.callEnded.collect{ status="Завершён"; webrtc.hangup(); onHangup() } }
        launch{ socket.callAnswer.collect{ ans -> if(ans.callId==callId) webrtc.handleAnswer(ans.sdp) } }
        launch{ socket.callIce.collect{ ice -> if(ice.callId==callId) webrtc.handleIce(ice.candidate, ice.sdpMid, ice.idx) } }
        launch{ socket.callOffer.collect{ offer ->
            if(offer.callId==callId){
                status="Разговор"
                accepted=true
                webrtc.handleOffer(offer.sdp){ /* answer sent inside */ }
            }
        }}

        if(isOutgoing){
            kotlinx.coroutines.delay(700)
            webrtc.createOffer{ }
            // server already emitted call:incoming, peer will see screen
        }
    }
    LaunchedEffect(status){
        if(status=="Разговор") {
            while(true){ kotlinx.coroutines.delay(1000); durationSec++ }
        }
    }

    Box(modifier=Modifier.fillMaxSize().background(Color(0xFF0E1621)), contentAlignment=Alignment.Center){
        Column(horizontalAlignment=Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)){
            Text(peerName, color=Color.White, style=MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            Text(status, color=Color.White.copy(0.8f), style = MaterialTheme.typography.titleMedium)
            if(status=="Разговор") Text(String.format("%02d:%02d", durationSec/60, durationSec%60), color=Color.White, style=MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(24.dp))
            if(isVideo && accepted){
                Box(modifier=Modifier.size(240.dp, 340.dp).clip(MaterialTheme.shapes.medium).background(Color.Black), contentAlignment=Alignment.Center){
                    Text("📹 Видео (WebRTC)", color=Color.White)
                }
            } else if (!isVideo && accepted) {
                Surface(shape=CircleShape, color=MaterialTheme.colorScheme.primary, modifier=Modifier.size(120.dp)){
                    Box(contentAlignment=Alignment.Center){ Icon(Icons.Default.Person, null, tint=Color.White, modifier=Modifier.size(64.dp)) }
                }
            } else if (!accepted) {
                // incoming ringing animation
                Surface(shape=CircleShape, color=Color(0xFF1B2A3A), modifier=Modifier.size(120.dp)){
                    Box(contentAlignment=Alignment.Center){ Icon(Icons.Default.Call, null, tint=Color.White, modifier=Modifier.size(54.dp)) }
                }
            } else {
                Surface(shape=CircleShape, color=MaterialTheme.colorScheme.primary, modifier=Modifier.size(120.dp)){
                    Box(contentAlignment=Alignment.Center){ Icon(Icons.Default.Person, null, tint=Color.White, modifier=Modifier.size(64.dp)) }
                }
            }
            Spacer(Modifier.height(32.dp))
            if (!accepted && !isOutgoing) {
                // incoming accept/reject
                Row(horizontalArrangement=Arrangement.spacedBy(20.dp)){
                    FilledIconButton(onClick={ scope.launch{ try{ api.rejectCall(callId) } catch(e: Exception){}; webrtc.hangup(); onHangup() } }, modifier=Modifier.size(72.dp), colors=IconButtonDefaults.filledIconButtonColors(containerColor=Color(0xFF4A4A4A))){
                        Icon(Icons.Default.CallEnd, null, tint=Color.White)
                    }
                    FilledIconButton(onClick={ scope.launch{ try{ api.acceptCall(callId) } catch(e: Exception){}; status="Разговор"; accepted=true; webrtc.handleOffer(""){} } }, modifier=Modifier.size(72.dp), colors=IconButtonDefaults.filledIconButtonColors(containerColor=Color(0xFF2ECC71))){
                        Icon(Icons.Default.Call, null, tint=Color.White)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text("Нажми зелёную трубку чтобы ответить", color=Color.White.copy(0.6f), style=MaterialTheme.typography.labelSmall)
            } else {
                Row(horizontalArrangement=Arrangement.spacedBy(16.dp)){
                    FilledIconButton(onClick={ micOn=!micOn; webrtc.toggleMute(!micOn) }, modifier=Modifier.size(64.dp), colors=IconButtonDefaults.filledIconButtonColors(containerColor=if(micOn) Color(0xFF2AABEE) else Color.Gray)){
                        Icon(if(micOn) Icons.Default.Mic else Icons.Default.MicOff, null, tint=Color.White)
                    }
                    FilledIconButton(onClick={ scope.launch{ try{ api.hangupCall(callId) } catch(e: Exception){}; webrtc.hangup(); onHangup() } }, modifier=Modifier.size(72.dp), colors=IconButtonDefaults.filledIconButtonColors(containerColor=Color.Red)){
                        Icon(Icons.Default.CallEnd, null, tint=Color.White)
                    }
                    FilledIconButton(onClick={ camOn=!camOn }, modifier=Modifier.size(64.dp)){
                        Icon(if(camOn) Icons.Default.Videocam else Icons.Default.VideocamOff, null)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))
            if (accepted) Text("Caducei • STUN google • сигналинг socket.io", color=Color.White.copy(0.6f), style=MaterialTheme.typography.labelSmall)
        }
    }
}
