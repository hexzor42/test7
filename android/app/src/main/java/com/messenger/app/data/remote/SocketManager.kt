package com.messenger.app.data.remote

import android.util.Log
import com.messenger.app.BuildConfig
import com.messenger.app.data.local.SessionManager
import com.messenger.app.data.remote.dto.MessageDto
import com.google.gson.Gson
import io.socket.client.IO
import io.socket.client.Socket
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow

class SocketManager(private val session: SessionManager) {
    private var socket: Socket? = null
    private val gson = Gson()
    private val _newMessage = MutableSharedFlow<MessageDto>(extraBufferCapacity = 64); val newMessage: SharedFlow<MessageDto> = _newMessage
    private val _updated = MutableSharedFlow<MessageDto>(extraBufferCapacity = 32); val updated: SharedFlow<MessageDto> = _updated
    private val _deleted = MutableSharedFlow<DeletedEvent>(extraBufferCapacity = 32); val deleted: SharedFlow<DeletedEvent> = _deleted
    private val _pinned = MutableSharedFlow<PinnedEvent>(extraBufferCapacity = 32); val pinned: SharedFlow<PinnedEvent> = _pinned
    private val _poll = MutableSharedFlow<PollEvent>(extraBufferCapacity = 32); val poll: SharedFlow<PollEvent> = _poll
    private val _reaction = MutableSharedFlow<MessageDto>(extraBufferCapacity = 32); val reaction: SharedFlow<MessageDto> = _reaction
    private val _typing = MutableSharedFlow<TypingEvent>(extraBufferCapacity = 32); val typing: SharedFlow<TypingEvent> = _typing
    private val _chatUpdated = MutableSharedFlow<Int>(extraBufferCapacity = 32); val chatUpdated: SharedFlow<Int> = _chatUpdated

    data class TypingEvent(val chatId: Int, val userId: Int, val isTyping: Boolean)
    data class DeletedEvent(val id: Int, val chatId: Int)
    data class PinnedEvent(val messageId: Int, val chatId: Int, val pinned: Boolean)
    data class PollEvent(val messageId: Int, val votes: List<com.messenger.app.data.remote.dto.PollOptionDto>)
    data class CallOffer(val callerId: Int, val sdp: String, val callId: Int)
    data class CallAnswer(val calleeId: Int, val sdp: String, val callId: Int)
    data class CallIce(val fromId: Int, val candidate: String, val sdpMid: String?, val idx: Int, val callId: Int)
    private val _callOffer = MutableSharedFlow<CallOffer>(extraBufferCapacity = 8); val callOffer: SharedFlow<CallOffer> = _callOffer
    private val _callAnswer = MutableSharedFlow<CallAnswer>(extraBufferCapacity = 8); val callAnswer: SharedFlow<CallAnswer> = _callAnswer
    private val _callIce = MutableSharedFlow<CallIce>(extraBufferCapacity = 32); val callIce: SharedFlow<CallIce> = _callIce
    private val _callIncoming = MutableSharedFlow<com.messenger.app.data.remote.dto.CallDto>(extraBufferCapacity = 8); val callIncoming: SharedFlow<com.messenger.app.data.remote.dto.CallDto> = _callIncoming
    private val _callAccepted = MutableSharedFlow<com.messenger.app.data.remote.dto.CallDto>(extraBufferCapacity = 8); val callAccepted: SharedFlow<com.messenger.app.data.remote.dto.CallDto> = _callAccepted
    private val _callEnded = MutableSharedFlow<com.messenger.app.data.remote.dto.CallDto>(extraBufferCapacity = 8); val callEnded: SharedFlow<com.messenger.app.data.remote.dto.CallDto> = _callEnded
    private val _storyNew = MutableSharedFlow<Unit>(extraBufferCapacity = 8); val storyNew: SharedFlow<Unit> = _storyNew
    private val _storyReply = MutableSharedFlow<StoryReplyEvent>(extraBufferCapacity = 16); val storyReply: SharedFlow<StoryReplyEvent> = _storyReply
    private val _storyReaction = MutableSharedFlow<StoryReactionEvent>(extraBufferCapacity = 16); val storyReaction: SharedFlow<StoryReactionEvent> = _storyReaction
    private val _botCallback = MutableSharedFlow<BotCallbackEvent>(extraBufferCapacity = 16); val botCallback: SharedFlow<BotCallbackEvent> = _botCallback
    private val _sfuOffer = MutableSharedFlow<SfuEvent>(extraBufferCapacity = 16); val sfuOffer: SharedFlow<SfuEvent> = _sfuOffer
    private val _sfuAnswer = MutableSharedFlow<SfuEvent>(extraBufferCapacity = 16); val sfuAnswer: SharedFlow<SfuEvent> = _sfuAnswer
    private val _sfuIce = MutableSharedFlow<SfuIceEvent>(extraBufferCapacity = 32); val sfuIce: SharedFlow<SfuIceEvent> = _sfuIce
    private val _sfuRoom = MutableSharedFlow<SfuRoomEvent>(extraBufferCapacity = 16); val sfuRoom: SharedFlow<SfuRoomEvent> = _sfuRoom

    data class StoryReplyEvent(val storyId:Int, val reply: Map<String,Any>)
    data class StoryReactionEvent(val storyId:Int, val emoji:String, val userId:Int)
    data class BotCallbackEvent(val botId:Int, val messageId:Int, val userId:Int, val data:String)
    data class SfuEvent(val roomId:Int, val fromId:Int, val sdp:String)
    data class SfuIceEvent(val roomId:Int, val fromId:Int, val candidate:String)
    data class SfuRoomEvent(val roomId:Int, val participants: List<Map<String,Any>>? = null)

    suspend fun connect() {
        disconnect()
        val token = session.token() ?: return
        val opts = IO.Options().apply { query = "token=$token"; transports = arrayOf("websocket") }
        socket = IO.socket(BuildConfig.API_BASE_URL.trimEnd('/'), opts).apply {
            on(Socket.EVENT_CONNECT) { Log.d("Socket", "connected") }
            on("message:new") { a -> try { _newMessage.tryEmit(gson.fromJson(a[0].toString(), MessageDto::class.java)) } catch(e:Exception){Log.e("Socket","new",e)} }
            on("message:updated") { a -> try { _updated.tryEmit(gson.fromJson(a[0].toString(), MessageDto::class.java)) } catch(e: Exception){} }
            on("message:deleted") { a -> try { val o=org.json.JSONObject(a[0].toString()); _deleted.tryEmit(DeletedEvent(o.getInt("id"), o.getInt("chatId"))) } catch(e: Exception){} }
            on("message:pinned") { a -> try { val o=org.json.JSONObject(a[0].toString()); _pinned.tryEmit(PinnedEvent(o.getInt("messageId"), o.getInt("chatId"), o.getBoolean("pinned"))) } catch(e: Exception){} }
            on("poll:updated") { a -> try { val o=org.json.JSONObject(a[0].toString()); val arr=o.getJSONArray("votes"); val list=mutableListOf<com.messenger.app.data.remote.dto.PollOptionDto>(); for(i in 0 until arr.length()){ val x=arr.getJSONObject(i); list.add(com.messenger.app.data.remote.dto.PollOptionDto(x.getInt("optionId"), x.getString("text"), x.getInt("votes"), x.optString("voters"))) }; _poll.tryEmit(PollEvent(o.getInt("messageId"), list)) } catch(e: Exception){} }
            on("reaction:update") { a -> try { _reaction.tryEmit(gson.fromJson(a[0].toString(), MessageDto::class.java)) } catch(e: Exception){} }
            on("typing") { a -> try { val o=org.json.JSONObject(a[0].toString()); _typing.tryEmit(TypingEvent(o.getInt("chatId"), o.getInt("userId"), o.getBoolean("isTyping"))) } catch(e: Exception){} }
            on("chat:updated") { a -> try { _chatUpdated.tryEmit(org.json.JSONObject(a[0].toString()).getInt("chatId")) } catch(e: Exception){} }
            on("chat:encrypted") { a -> try { _chatUpdated.tryEmit(org.json.JSONObject(a[0].toString()).getInt("chatId")) } catch(e: Exception){} }
            on("story:new") { _storyNew.tryEmit(Unit) }
            on("story:reply") { a -> try{ val o=org.json.JSONObject(a[0].toString()); _storyReply.tryEmit(StoryReplyEvent(o.getInt("storyId"), mapOf("text" to o.getJSONObject("reply").optString("text")))) } catch(e: Exception){} }
            on("story:reply:new") { a -> try{ val o=org.json.JSONObject(a[0].toString()); _storyReply.tryEmit(StoryReplyEvent(o.getInt("storyId"), mapOf())) } catch(e: Exception){} }
            on("story:reaction") { a -> try{ val o=org.json.JSONObject(a[0].toString()); _storyReaction.tryEmit(StoryReactionEvent(o.getInt("storyId"), o.getString("emoji"), o.getInt("userId"))) } catch(e: Exception){} }
            on("bot:callback") { a -> try{ val o=org.json.JSONObject(a[0].toString()); _botCallback.tryEmit(BotCallbackEvent(o.getInt("botId"), o.getInt("messageId"), o.getInt("userId"), o.getString("data"))) } catch(e: Exception){} }
            on("bot:answer_callback") { a -> try{ val o=org.json.JSONObject(a[0].toString()); _botCallback.tryEmit(BotCallbackEvent(o.getInt("botId"), -1, -1, o.optString("text"))) } catch(e: Exception){} }
            on("sfu:room_created") { a -> _sfuRoom.tryEmit(SfuRoomEvent(org.json.JSONObject(a[0].toString()).getInt("id"))) }
            on("sfu:room_ended") { a -> _sfuRoom.tryEmit(SfuRoomEvent(org.json.JSONObject(a[0].toString()).getInt("roomId"))) }
            on("sfu:participant_joined") { a -> try{ val o=org.json.JSONObject(a[0].toString()); _sfuRoom.tryEmit(SfuRoomEvent(o.getInt("roomId"))) } catch(e: Exception){} }
            on("sfu:participant_left") { a -> _sfuRoom.tryEmit(SfuRoomEvent(org.json.JSONObject(a[0].toString()).getInt("roomId"))) }
            on("sfu:offer") { a -> try{ val o=org.json.JSONObject(a[0].toString()); _sfuOffer.tryEmit(SfuEvent(o.getInt("roomId"), o.getInt("fromId"), o.getString("offer"))) } catch(e: Exception){} }
            on("sfu:answer") { a -> try{ val o=org.json.JSONObject(a[0].toString()); _sfuAnswer.tryEmit(SfuEvent(o.getInt("roomId"), o.getInt("fromId"), o.getString("answer"))) } catch(e: Exception){} }
            on("sfu:ice") { a -> try{ val o=org.json.JSONObject(a[0].toString()); _sfuIce.tryEmit(SfuIceEvent(o.getInt("roomId"), o.getInt("fromId"), o.getString("candidate"))) } catch(e: Exception){} }
            on("call:offer") { a -> try{ val o=org.json.JSONObject(a[0].toString()); _callOffer.tryEmit(CallOffer(o.getInt("callerId"), o.getString("offer"), o.getInt("callId"))) } catch(e: Exception){} }
            on("call:answer") { a -> try{ val o=org.json.JSONObject(a[0].toString()); _callAnswer.tryEmit(CallAnswer(o.getInt("calleeId"), o.getString("answer"), o.getInt("callId"))) } catch(e: Exception){} }
            on("call:ice") { a -> try{ val o=org.json.JSONObject(a[0].toString()); _callIce.tryEmit(CallIce(o.getInt("fromId"), o.getString("candidate"), o.optString("sdpMid"), o.getInt("sdpMLineIndex"), o.getInt("callId"))) } catch(e: Exception){} }
            on("call:hangup") { a -> try{ val id=org.json.JSONObject(a[0].toString()).getInt("callId"); _callEnded.tryEmit(com.messenger.app.data.remote.dto.CallDto(id,null,0,0,"voice","ended",0,null,null)) } catch(e: Exception){} }
            on("call:incoming") { a -> try{ _callIncoming.tryEmit(gson.fromJson(a[0].toString(), com.messenger.app.data.remote.dto.CallDto::class.java)) } catch(e: Exception){} }
            on("call:accepted") { a -> try{ _callAccepted.tryEmit(gson.fromJson(a[0].toString(), com.messenger.app.data.remote.dto.CallDto::class.java)) } catch(e: Exception){} }
            on("call:ended") { a -> try{ _callEnded.tryEmit(gson.fromJson(a[0].toString(), com.messenger.app.data.remote.dto.CallDto::class.java)) } catch(e: Exception){} }
            on("call:rejected") { a -> try{ _callEnded.tryEmit(gson.fromJson(a[0].toString(), com.messenger.app.data.remote.dto.CallDto::class.java)) } catch(e: Exception){} }
            connect()
        }
    }
    fun joinChat(chatId: Int) { socket?.emit("joinChat", chatId) }
    fun sendMessage(chatId: Int, text: String?, type: String="text", fileUrl: String?=null, duration:Int?=null, replyTo:Int?=null, forwardFrom:Int?=null, isEncrypted:Boolean=false) {
        val p=org.json.JSONObject().apply { put("chatId",chatId); if(text!=null) put("text",text); put("type",type); if(fileUrl!=null) put("fileUrl",fileUrl); if(duration!=null) put("duration",duration); if(replyTo!=null) put("replyTo",replyTo); if(forwardFrom!=null) put("forwardFrom",forwardFrom); put("isEncrypted",isEncrypted) }
        socket?.emit("sendMessage", p)
    }
    fun editMessage(messageId:Int, text:String){ socket?.emit("editMessage", org.json.JSONObject().apply{put("messageId",messageId); put("text",text)}) }
    fun deleteMessage(messageId:Int){ socket?.emit("deleteMessage", org.json.JSONObject().apply{put("messageId",messageId)}) }
    fun pinMessage(messageId:Int){ socket?.emit("pinMessage", org.json.JSONObject().apply{put("messageId",messageId)}) }
    fun sendTyping(chatId:Int, isTyping:Boolean){ socket?.emit("typing", org.json.JSONObject().apply{put("chatId",chatId); put("isTyping",isTyping)}) }
    fun sendReaction(messageId:Int, emoji:String){ socket?.emit("reaction", org.json.JSONObject().apply{put("messageId",messageId); put("emoji",emoji)}) }
    fun callOffer(calleeId:Int, sdp:String, callId:Int){ socket?.emit("call:offer", org.json.JSONObject().apply{ put("calleeId", calleeId); put("offer", sdp); put("callId", callId) }) }
    fun callAnswer(callerId:Int, sdp:String, callId:Int){ socket?.emit("call:answer", org.json.JSONObject().apply{ put("callerId", callerId); put("answer", sdp); put("callId", callId) }) }
    fun callIce(targetId:Int, sdp:String, sdpMid:String?, idx:Int, callId:Int){ socket?.emit("call:ice", org.json.JSONObject().apply{ put("targetId", targetId); put("candidate", sdp); put("sdpMid", sdpMid); put("sdpMLineIndex", idx); put("callId", callId) }) }
    fun callHangup(targetId:Int, callId:Int){ socket?.emit("call:hangup", org.json.JSONObject().apply{ put("targetId", targetId); put("callId", callId) }) }
    fun sfuJoin(roomId:Int){ socket?.emit("sfu:join", org.json.JSONObject().apply{ put("roomId", roomId) }) }
    fun sfuLeave(roomId:Int){ socket?.emit("sfu:leave", org.json.JSONObject().apply{ put("roomId", roomId) }) }
    fun sfuOffer(roomId:Int, targetId:Int?, sdp:String){ socket?.emit("sfu:offer", org.json.JSONObject().apply{ put("roomId", roomId); if(targetId!=null) put("targetId", targetId); put("offer", sdp) }) }
    fun sfuAnswer(roomId:Int, targetId:Int, sdp:String){ socket?.emit("sfu:answer", org.json.JSONObject().apply{ put("roomId", roomId); put("targetId", targetId); put("answer", sdp) }) }
    fun sfuIce(roomId:Int, targetId:Int?, candidate:String){ socket?.emit("sfu:ice", org.json.JSONObject().apply{ put("roomId", roomId); if(targetId!=null) put("targetId", targetId); put("candidate", candidate) }) }
    // 3.1
    private val _pollVote = MutableSharedFlow<Map<String,Any>>(extraBufferCapacity=16); val pollVote: SharedFlow<Map<String,Any>> = _pollVote
    private val _recording = MutableSharedFlow<Map<String,Any>>(extraBufferCapacity=16); val recording: SharedFlow<Map<String,Any>> = _recording
    private val _cryptoPaid = MutableSharedFlow<Map<String,Any>>(extraBufferCapacity=16); val cryptoPaid: SharedFlow<Map<String,Any>> = _cryptoPaid
    fun disconnect(){ socket?.disconnect(); socket?.off(); socket=null }
}
