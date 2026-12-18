package com.messenger.app.data.remote

import com.messenger.app.BuildConfig
import com.messenger.app.data.local.SessionManager
import com.messenger.app.data.remote.dto.*
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import retrofit2.http.*

interface ApiService {

    @POST("api/auth/register") suspend fun register(@Body body: Map<String, String>): AuthResponse
    @POST("api/auth/login") suspend fun login(@Body body: Map<String, String>): AuthResponse
    @POST("api/auth/send-code") suspend fun sendCode(@Body body: Map<String, String>): Map<String, Any>
    @POST("api/auth/verify-code") suspend fun verifyCode(@Body body: Map<String, String>): AuthResponse
    @GET("api/auth/me") suspend fun me(): UserDto
    @GET("api/users/search") suspend fun searchUsers(@Query("q") q: String): List<UserDto>
    @GET("api/users/{id}") suspend fun userById(@Path("id") id: Int): UserDto
    @PUT("api/users/me") suspend fun updateMe(@Body body: Map<String, String?>): UserDto
    @GET("api/users/{id}/photos") suspend fun userPhotos(@Path("id") id: Int): List<Map<String, Any>>
    @POST("api/users/me/photos") suspend fun addUserPhoto(@Body body: Map<String, String>): Map<String, Any>
    @DELETE("api/users/me/photos/{photoId}") suspend fun deleteUserPhoto(@Path("photoId") id: Int): Map<String, Any>

    @GET("api/chats") suspend fun chats(): List<ChatDto>
    @GET("api/chats/{id}") suspend fun chatDetail(@Path("id") id: Int): ChatDetailDto
    @POST("api/chats/direct") suspend fun createDirect(@Body body: Map<String, Int>): Map<String, Int>
    @POST("api/chats/group") suspend fun createGroup(@Body body: CreateChatRequest): Map<String, Int>
    @POST("api/chats/channel") suspend fun createChannel(@Body body: CreateChatRequest): Map<String, Int>
    @POST("api/chats/{id}/encrypted") suspend fun setEncrypted(@Path("id") id: Int, @Body body: Map<String, Boolean>): Map<String, Any>

    @POST("api/chats/{id}/members") suspend fun addMember(@Path("id") id: Int, @Body body: Map<String, Int>): Map<String, Any>
    @DELETE("api/chats/{id}/members/{userId}") suspend fun removeMember(@Path("id") id: Int, @Path("userId") userId: Int): Map<String, Any>
    @DELETE("api/chats/{id}") suspend fun deleteChat(@Path("id") id: Int): Map<String, Any>

    @GET("api/chats/{id}/messages") suspend fun messages(@Path("id") chatId: Int, @Query("before") before: Int? = null, @Query("limit") limit: Int = 50): List<MessageDto>
    @GET("api/chats/{id}/search") suspend fun searchMessages(@Path("id") chatId: Int, @Query("q") q: String): List<MessageDto>
    @POST("api/chats/{id}/messages") suspend fun sendMessage(@Path("id") chatId: Int, @Body body: Map<String, Any?>): MessageDto
    @PUT("api/messages/{id}") suspend fun editMessage(@Path("id") id: Int, @Body body: Map<String, String>): MessageDto
    @DELETE("api/messages/{id}") suspend fun deleteMessage(@Path("id") id: Int): MessageDto
    @POST("api/messages/{id}/forward") suspend fun forwardMessage(@Path("id") id: Int, @Body body: Map<String, Int>): MessageDto
    @POST("api/messages/{id}/pin") suspend fun pinMessage(@Path("id") id: Int): Map<String, Boolean>
    @GET("api/messages/{id}/poll") suspend fun poll(@Path("id") id: Int): List<PollOptionDto>
    @POST("api/messages/{id}/poll/vote") suspend fun votePoll(@Path("id") id: Int, @Body body: Map<String, Int>): List<PollOptionDto>

    @POST("api/messages/{id}/reaction") suspend fun react(@Path("id") messageId: Int, @Body body: Map<String, String>): MessageDto
    @POST("api/chats/{id}/read") suspend fun markRead(@Path("id") chatId: Int, @Body body: Map<String, Int>): Map<String, Boolean>

    @Multipart @POST("api/upload") suspend fun upload(@Part file: MultipartBody.Part): Map<String, String>
    @POST("api/push/token") suspend fun registerPush(@Body body: Map<String, String>): Map<String, Boolean>
    @HTTP(method = "DELETE", path = "api/push/token", hasBody = true) suspend fun unregisterPush(@Body body: Map<String, String>): Map<String, Boolean>
    @GET("api/push/tokens") suspend fun pushTokens(): List<Map<String, Any>>
    @DELETE("api/push/tokens") suspend fun logoutAll(): Map<String, Boolean>

    @PUT("api/keys/me") suspend fun uploadPublicKey(@Body body: Map<String, String>): Map<String,Boolean>
    @GET("api/keys/{userId}") suspend fun getPublicKey(@Path("userId") id: Int): Map<String, String?>
    @POST("api/chats/{id}/keys") suspend fun putChatKey(@Path("id") chatId: Int, @Body body: Map<String, Any>): Map<String, Boolean>
    @GET("api/chats/{id}/keys") suspend fun getChatKey(@Path("id") chatId: Int): Map<String, String>

    // stories 24h
    @Multipart @POST("api/stories") suspend fun postStory(@Part file: MultipartBody.Part, @Part("caption") caption: okhttp3.RequestBody?): Map<String, Any>
    @GET("api/stories/feed") suspend fun storiesFeed(): List<StoryFeedDto>
    @GET("api/stories/{userId}") suspend fun storiesByUser(@Path("userId") id:Int): List<StoryDto>
    @POST("api/stories/{id}/view") suspend fun viewStory(@Path("id") id:Int): Map<String, Any>
    @DELETE("api/stories/{id}") suspend fun deleteStory(@Path("id") id:Int): Map<String, Boolean>

    // folders (папки как в Telegram)
    @GET("api/folders") suspend fun folders(): List<FolderDto>
    @POST("api/folders") suspend fun createFolder(@Body body: Map<String,String>): FolderDto
    @PUT("api/folders/{id}") suspend fun updateFolder(@Path("id") id:Int, @Body body: Map<String,String>): Map<String,Boolean>
    @DELETE("api/folders/{id}") suspend fun deleteFolder(@Path("id") id:Int): Map<String, Boolean>
    @POST("api/folders/{id}/chats") suspend fun addChatToFolder(@Path("id") id:Int, @Body body: Map<String,Int>): Map<String,Boolean>
    @DELETE("api/folders/{id}/chats/{chatId}") suspend fun removeChatFromFolder(@Path("id") id:Int, @Path("chatId") chatId:Int): Map<String,Boolean>

    // bots BotFather-style
    @POST("api/bots") suspend fun createBot(@Body body: Map<String,String>): BotDto
    @GET("api/bots") suspend fun bots(): List<BotDto>
    @PUT("api/bots/{id}/webhook") suspend fun setBotWebhook(@Path("id") id:Int, @Body body: Map<String,String>): Map<String,Boolean>
    @POST("api/bots/{id}/commands") suspend fun addBotCommand(@Path("id") id:Int, @Body body: Map<String,String>): Map<String,Boolean>
    @GET("api/bots/{id}/commands") suspend fun botCommands(@Path("id") id:Int): List<BotCommandDto>

    // calls WebRTC
    @POST("api/calls") suspend fun createCall(@Body body: CreateCallRequest): CallDto
    @GET("api/calls") suspend fun calls(): List<CallDto>
    @GET("api/calls/{id}") suspend fun callById(@Path("id") id:Int): CallDto
    @POST("api/calls/{id}/accept") suspend fun acceptCall(@Path("id") id:Int): CallDto
    @POST("api/calls/{id}/reject") suspend fun rejectCall(@Path("id") id:Int): CallDto
    @POST("api/calls/{id}/hangup") suspend fun hangupCall(@Path("id") id:Int): CallDto

    // bot send via token (использует bot token вместо JWT, но для простоты через JWT тоже ок)
    @POST("api/bot/{token}/sendMessage") suspend fun botSendMessage(@Path("token") token:String, @Body body: Map<String,Any>): MessageDto
    @POST("api/bot/{token}/answerCallbackQuery") suspend fun answerCallback(@Path("token") token:String, @Body body: Map<String,Any>): Map<String,Any>

    // 3.0 stories answers + inline reactions
    @POST("api/storyReplies/stories/{id}/reply") suspend fun replyStory(@Path("id") id:Int, @Body body: Map<String,String>): Map<String,Any>
    @GET("api/storyReplies/stories/{id}/replies") suspend fun storyReplies(@Path("id") id:Int): List<StoryReplyDto>
    @POST("api/storyReplies/stories/{id}/react") suspend fun reactStory(@Path("id") id:Int, @Body body: Map<String,String>): List<Map<String,Any>>
    @GET("api/storyReplies/stories/{id}/reactions") suspend fun storyReactions(@Path("id") id:Int): List<Map<String,Any>>
    @POST("api/messages/{id}/callback") suspend fun callbackQuery(@Path("id") id:Int, @Body body: Map<String,String>): Map<String,Any>

    // 3.0 SFU group calls
    @POST("api/sfu/rooms") suspend fun createSfuRoom(@Body body: Map<String,Any>): SfuRoomDto
    @GET("api/sfu/rooms") suspend fun sfuRooms(@Query("chatId") chatId:Int): List<SfuRoomDto>
    @GET("api/sfu/rooms/{id}") suspend fun sfuRoom(@Path("id") id:Int): SfuRoomDto
    @POST("api/sfu/rooms/{id}/join") suspend fun joinSfu(@Path("id") id:Int): Map<String,Any>
    @POST("api/sfu/rooms/{id}/leave") suspend fun leaveSfu(@Path("id") id:Int): Map<String,Any>
    @POST("api/sfu/rooms/{id}/media") suspend fun sfuMedia(@Path("id") id:Int, @Body body: Map<String,Boolean>): Map<String,Any>
    @POST("api/sfu/rooms/{id}/end") suspend fun endSfu(@Path("id") id:Int): Map<String,Any>
    @POST("api/stories/{id}/poll") suspend fun createStoryPoll(@Path("id") id:Int, @Body body: Map<String, Any>): Map<String,Any>
    @GET("api/stories/{id}/poll") suspend fun storyPoll(@Path("id") id:Int): Map<String,Any>
    @POST("api/stories/{id}/poll/vote") suspend fun voteStoryPoll(@Path("id") id:Int, @Body body: Map<String,Int>): Map<String,Any>
    @POST("api/sfu/rooms/{id}/record/start") suspend fun sfuRecordStart(@Path("id") id:Int): Map<String,Any>
    @POST("api/sfu/rooms/{id}/record/stop") suspend fun sfuRecordStop(@Path("id") id:Int, @Body body: Map<String,Any> = emptyMap()): Map<String,Any>
    @GET("api/sfu/rooms/{id}/recordings") suspend fun sfuRecordings(@Path("id") id:Int): List<Map<String,Any>>
    @GET("api/crypto/providers") suspend fun cryptoProviders(): List<Map<String,Any>>
    @POST("api/crypto/invoices") suspend fun createCryptoInvoice(@Body body: Map<String,Any>): Map<String,Any>
    @GET("api/crypto/invoices") suspend fun myCryptoInvoices(): List<Map<String,Any>>
    @GET("api/crypto/invoices/{id}") suspend fun cryptoInvoice(@Path("id") id:Int): Map<String,Any>
    @POST("api/crypto/invoices/{id}/simulate-pay") suspend fun simulateCryptoPay(@Path("id") id:Int): Map<String,Any>
    @GET("api/bots/{id}/crypto/invoices") suspend fun botCryptoInvoices(@Path("id") id:Int): List<Map<String,Any>>
    // Подписка Caducei Premium — как в Telegram, оплата криптой или картой МИР
    @GET("api/subscriptions/plans") suspend fun subscriptionPlans(): List<Map<String,Any>>
    @GET("api/subscriptions/providers") suspend fun subscriptionProviders(): Map<String,Any>
    @GET("api/subscriptions/me") suspend fun mySubscription(): Map<String,Any>
    @POST("api/subscriptions/subscribe") suspend fun subscribe(@Body body: Map<String,Any>): Map<String,Any>
    @POST("api/subscriptions/{id}/simulate-pay") suspend fun simulateSubscriptionPay(@Path("id") id:Int): Map<String,Any>
    @POST("api/subscriptions/{id}/cancel") suspend fun cancelSubscription(@Path("id") id:Int): Map<String,Any>
    @GET("api/subscriptions/{id}") suspend fun subscriptionDetail(@Path("id") id:Int): Map<String,Any>

    // Reports — жалобы на аккаунты и сообщения
    @POST("api/reports") suspend fun createReport(@Body body: Map<String, Any?>): Map<String, Any>
    @GET("api/reports") suspend fun reports(@Query("mine") mine:Int? = null, @Query("pendingOnly") pendingOnly:Int? = null): Map<String,Any>
    @GET("api/reports/count") suspend fun reportsCount(): Map<String,Int>
    @POST("api/reports/{id}/review") suspend fun reviewReport(@Path("id") id:Int, @Body body: Map<String,String>): Map<String,Any>

    // Verification — верификация с галочкой
    @POST("api/verifications/request") suspend fun requestVerification(@Body body: Map<String,String?>): Map<String,Any>
    @GET("api/verifications/me") suspend fun verificationMe(): VerificationMeDto
    @GET("api/verifications/requests") suspend fun verificationRequests(@Query("all") all:Int? = null): Map<String,Any>
    @POST("api/verifications/{id}/approve") suspend fun approveVerification(@Path("id") id:Int, @Body body: Map<String,String> = emptyMap()): Map<String,Any>
    @POST("api/verifications/{id}/reject") suspend fun rejectVerification(@Path("id") id:Int): Map<String,Any>
    @POST("api/users/{id}/verify") suspend fun setUserVerify(@Path("id") id:Int, @Body body: Map<String,Any>): Map<String,Any>
    @POST("api/users/{id}/admin") suspend fun setUserAdmin(@Path("id") id:Int, @Body body: Map<String,Any>): Map<String,Any>

    // TZ 03 — Друзья и приглашения
    @GET("api/friends") suspend fun friends(): List<Map<String,Any>>
    @GET("api/friends/requests") suspend fun friendsRequests(): Map<String,Any>
    @POST("api/friends/requests") suspend fun sendFriendRequestRaw(@Body body: Map<String,Any>): Map<String,Any>
    @POST("api/friends/requests/{id}/accept") suspend fun acceptFriend(@Path("id") id:Int): Map<String,Any>
    @POST("api/friends/requests/{id}/reject") suspend fun rejectFriend(@Path("id") id:Int): Map<String,Any>
    @DELETE("api/friends/{id}") suspend fun removeFriend(@Path("id") id:Int): Map<String,Any>
    @POST("api/friends/{id}/block") suspend fun blockUser(@Path("id") id:Int): Map<String,Any>
    @POST("api/friends/{id}/unblock") suspend fun unblockUser(@Path("id") id:Int): Map<String,Any>
    @POST("api/invites") suspend fun createInvite(): Map<String,Any>
    @GET("api/invites") suspend fun invites(): List<Map<String,Any>>
    @POST("api/invites/{id}/revoke") suspend fun revokeInvite(@Path("id") id:Int): Map<String,Any>
    @GET("api/invites/resolve/{token}") suspend fun resolveInvite(@Path("token") token:String): Map<String,Any>
    @POST("api/invites/redeem") suspend fun redeemInvite(@Body body: Map<String,String>): Map<String,Any>
    @GET("api/upload/limits") suspend fun uploadLimits(): Map<String,Any>
}

suspend fun ApiService.sendFriendRequest(userId: Int): Map<String,Any> = sendFriendRequestRaw(mapOf("targetId" to userId))


data class CreateChatRequest(val title: String, val memberIds: List<Int> = emptyList(), val avatarUrl: String? = null, val description: String? = null)
data class CreateCallRequest(val calleeId: Int, val chatId: Int? = null, val type: String = "voice")

object ApiFactory {
    fun create(session: SessionManager): ApiService {
        val client = OkHttpClient.Builder()
            .addInterceptor { chain ->
                val token = kotlinx.coroutines.runBlocking { session.token() }
                val b = chain.request().newBuilder()
                if (token != null) b.addHeader("Authorization", "Bearer $token")
                chain.proceed(b.build())
            }
            .addInterceptor(HttpLoggingInterceptor().apply { level = HttpLoggingInterceptor.Level.BASIC })
            .build()
        return Retrofit.Builder().baseUrl(BuildConfig.API_BASE_URL).client(client)
            .addConverterFactory(GsonConverterFactory.create()).build().create(ApiService::class.java)
    }
    fun fileUrl(path: String?): String? {
        if (path == null) return null
        return if (path.startsWith("http")) path else BuildConfig.API_BASE_URL.trimEnd('/') + path
    }
}
