package com.messenger.app

import androidx.compose.runtime.*
import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.messenger.app.data.local.CryptoManager
import com.messenger.app.data.local.PushManager
import com.messenger.app.data.local.SessionManager
import com.messenger.app.data.remote.ApiFactory
import com.messenger.app.data.remote.SocketManager
import com.messenger.app.data.remote.CreateCallRequest
import com.messenger.app.ui.auth.AuthScreen
import com.messenger.app.ui.bots.BotsScreen
import com.messenger.app.ui.calls.CallScreen
import com.messenger.app.ui.calls.CallsListScreen
import com.messenger.app.ui.calls.SfuCallScreen
import com.messenger.app.ui.chat.ChatInfoScreen
import com.messenger.app.ui.chat.ChatScreen
import com.messenger.app.ui.chats.ChatsScreen
import com.messenger.app.ui.contacts.ContactsScreen
import com.messenger.app.ui.folders.FoldersScreen
import com.messenger.app.ui.groups.GroupCreateScreen
import com.messenger.app.ui.reports.ReportsScreen
import com.messenger.app.ui.settings.SessionsScreen
import com.messenger.app.ui.settings.SettingsScreen
import com.messenger.app.ui.splash.SplashScreen
import com.messenger.app.ui.subscription.SubscriptionScreen
import com.messenger.app.ui.profile.ProfileScreen
import com.messenger.app.ui.profile.UserProfileScreen
import com.messenger.app.ui.verification.VerificationScreen
import kotlinx.coroutines.launch
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

@Composable
fun AppNavHost() {
    val nav = rememberNavController()
    val ctx = LocalContext.current
    val session = remember { SessionManager(ctx) }
    val crypto = remember { CryptoManager(ctx) }
    val api = remember { ApiFactory.create(session) }
    val socket = remember { SocketManager(session) }
    val scope = rememberCoroutineScope()

    var showSplash by remember { mutableStateOf(true) }
    var start by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        start = if (session.isLoggedIn()) "chats" else "auth"
        if (start == "chats") {
            socket.connect()
            try { PushManager.register(api, ctx) } catch (_: Exception) {}
        }
    }
    if (start == null) return
    if (showSplash) {
        SplashScreen(onFinished = { showSplash = false })
        return
    }

    LaunchedEffect(Unit){
        launch { socket.callIncoming.collect { call -> nav.navigate("call/${call.id}/0/${call.type=="video"}/${call.caller_id}") } }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isTablet = maxWidth >= 840.dp
        if (isTablet && start == "chats") {
            // §3/§6 планшет dual-pane
            var selectedChatId by remember { mutableStateOf<Int?>(null) }
            Row(modifier = Modifier.fillMaxSize()) {
                Box(modifier = Modifier.width(380.dp).fillMaxHeight()) {
                    ChatsScreen(api=api, socket=socket, session=session,
                        onOpenChat={ id-> selectedChatId=id },
                        onOpenFolders={ nav.navigate("calls") },
                        onOpenBots={ nav.navigate("contacts") },
                        onOpenPremium={ nav.navigate("premium") },
                        onOpenReports={ nav.navigate("reports") },
                        onOpenVerification={ nav.navigate("verification") },
                        onOpenProfile={ nav.navigate("settings") },
                        onOpenGroupCreate={ nav.navigate("group_create") },
                        onOpenChannelCreate={ nav.navigate("channel_create") },
                        onLogout={ scope.launch{ session.clear(); socket.disconnect(); nav.navigate("auth"){popUpTo("chats"){inclusive=true}} } })
                }
                VerticalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Box(modifier = Modifier.weight(1f).fillMaxHeight().background(MaterialTheme.colorScheme.background)) {
                    if (selectedChatId != null) {
                        ChatScreen(chatId=selectedChatId!!, api=api, socket=socket, crypto=crypto, session=session,
                            onBack={ selectedChatId=null },
                            onOpenUser={ uid -> nav.navigate("user/$uid") },
                            onOpenInfo={ cid -> nav.navigate("chat_info/$cid") },
                            onCall={ chatId, peerId, isVideo -> scope.launch{ try{ val call=api.createCall(CreateCallRequest(peerId, chatId, if(isVideo) "video" else "voice")); nav.navigate("call/${call.id}/1/$isVideo/$peerId")}catch(_:Exception){} } })
                    } else {
                        Column(modifier=Modifier.fillMaxSize().padding(32.dp), verticalArrangement=Arrangement.Center, horizontalAlignment=Alignment.CenterHorizontally) {
                            Surface(shape=RoundedCornerShape(20.dp), color=MaterialTheme.colorScheme.surfaceVariant, modifier=Modifier.fillMaxWidth()) {
                                Column(Modifier.padding(24.dp), horizontalAlignment=Alignment.CenterHorizontally){
                                    Text("Выберите чат", fontWeight=FontWeight.Bold, fontSize=18.sp)
                                    Spacer(Modifier.height(8.dp))
                                    Text("Список слева — переписка справа. На телефоне откроется отдельным экраном.", fontSize=12.sp, color=MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
        } else {
            NavHost(navController = nav, startDestination = start!!) {
                composable("auth") {
                    AuthScreen(api = api, onLoggedIn = { token, userId ->
                        scope.launch {
                            session.save(token, userId)
                            socket.connect()
                            try { PushManager.register(api, ctx) } catch (_:Exception){}
                            try { val pub=crypto.publicKey(); api.uploadPublicKey(mapOf("publicKey" to pub)) } catch(e: Exception){}
                            nav.navigate("chats") { popUpTo("auth"){inclusive=true} }
                        }
                    })
                }
                composable("chats") {
                    ChatsScreen(api=api, socket=socket, session=session,
                        onOpenChat={ id-> nav.navigate("chat/$id") },
                        onOpenFolders={ nav.navigate("calls") },
                        onOpenBots={ nav.navigate("contacts") },
                        onOpenPremium={ nav.navigate("premium") },
                        onOpenReports={ nav.navigate("reports") },
                        onOpenVerification={ nav.navigate("verification") },
                        onOpenProfile={ nav.navigate("settings") },
                        onOpenGroupCreate={ nav.navigate("group_create") },
                        onOpenChannelCreate={ nav.navigate("channel_create") },
                        onLogout={ scope.launch{ session.clear(); socket.disconnect(); nav.navigate("auth"){popUpTo("chats"){inclusive=true}} } })
                }
                composable("calls") {
                    CallsListScreen(api=api, onBack={ nav.popBackStack() }, onCall={ id -> nav.navigate("call/$id/0/false/0") })
                }
                composable("contacts") {
                    ContactsScreen(api=api, onOpenChat={ id-> nav.navigate("chat/$id") }, onBack={ nav.popBackStack() })
                }
                composable("settings") {
                    SettingsScreen(api=api, onBack={ nav.popBackStack() }, onProfile={ nav.navigate("profile") }, onSessions={ nav.navigate("sessions") }, onLogout={ scope.launch{ session.clear(); socket.disconnect(); nav.navigate("auth"){popUpTo("chats"){inclusive=true}} } }, onAuth={ nav.navigate("auth") })
                }
                composable("chat/{chatId}", arguments=listOf(navArgument("chatId"){type=NavType.IntType})){ bs->
                    val id=bs.arguments!!.getInt("chatId")
                    ChatScreen(chatId=id, api=api, socket=socket, crypto=crypto, session=session,
                        onBack={ nav.navigate("chats"){ popUpTo("chats"){ inclusive=false }; launchSingleTop=true } },
                        onOpenUser={ uid -> nav.navigate("user/$uid") },
                        onOpenInfo={ cid -> nav.navigate("chat_info/$cid") },
                        onCall={ chatId, peerId, isVideo ->
                            scope.launch{
                                try{
                                    val call = api.createCall(CreateCallRequest(peerId, chatId, if(isVideo) "video" else "voice"))
                                    nav.navigate("call/${call.id}/1/$isVideo/$peerId")
                                } catch(e: Exception){}
                            }
                        })
                }
                composable("folders"){ FoldersScreen(api=api, onBack={ nav.popBackStack() }) }
                composable("bots"){ BotsScreen(api=api, onBack={ nav.popBackStack() }) }
                composable("call/{callId}/{outgoing}/{video}/{peerId}", arguments=listOf(navArgument("callId"){type=NavType.IntType}, navArgument("outgoing"){type=NavType.IntType}, navArgument("video"){type=NavType.BoolType}, navArgument("peerId"){type=NavType.IntType})){ bs->
                    val cid=bs.arguments!!.getInt("callId")
                    val out=bs.arguments!!.getInt("outgoing")==1
                    val vid=bs.arguments!!.getBoolean("video")
                    val pid=bs.arguments!!.getInt("peerId")
                    CallScreen(callId=cid, peerId=pid, isOutgoing=out, isVideo=vid, peerName="Звонок #$cid", api=api, socket=socket, onHangup={ nav.popBackStack() })
                }
                composable("premium"){ SubscriptionScreen(api=api, onBack={ nav.popBackStack() }) }
                composable("reports"){ ReportsScreen(api=api, onBack={ nav.popBackStack() }) }
                composable("verification"){ VerificationScreen(api=api, onBack={ nav.popBackStack() }) }
                composable("profile"){ ProfileScreen(api=api, onBack={ nav.popBackStack() }) }
                composable("user/{userId}", arguments=listOf(navArgument("userId"){type=NavType.IntType})){ bs->
                    val uid=bs.arguments!!.getInt("userId")
                    UserProfileScreen(api=api, userId=uid, onBack={ nav.popBackStack() }, onOpenChat={ cid-> nav.navigate("chat/$cid") }, onCall={ peerId -> scope.launch{ try{ val call=api.createCall(CreateCallRequest(peerId, null, "voice")); nav.navigate("call/${call.id}/1/false/$peerId")}catch(_:Exception){} } })
                }
                composable("group_create"){ GroupCreateScreen(api=api, isChannel=false, onBack={ nav.popBackStack() }, onCreated={ id-> nav.navigate("chat/$id"){ popUpTo("chats") } }) }
                composable("channel_create"){ GroupCreateScreen(api=api, isChannel=true, onBack={ nav.popBackStack() }, onCreated={ id-> nav.navigate("chat/$id"){ popUpTo("chats") } }) }
                composable("chat_info/{chatId}", arguments=listOf(navArgument("chatId"){type=NavType.IntType})){ bs->
                    val id=bs.arguments!!.getInt("chatId")
                    ChatInfoScreen(chatId=id, api=api, onBack={ nav.popBackStack() }, onOpenUser={ uid-> nav.navigate("user/$uid") }, onOpenChat={ cid-> nav.navigate("chat/$cid") })
                }
                composable("sessions"){ SessionsScreen(api=api, onBack={ nav.popBackStack() }) }
                composable("sfu/{roomId}", arguments=listOf(navArgument("roomId"){type=NavType.IntType})){ bs->
                    val rid=bs.arguments!!.getInt("roomId")
                    SfuCallScreen(roomId=rid, chatId=rid, api=api, socket=socket, onLeave={ nav.popBackStack() })
                }
            }
        }
    }
}
