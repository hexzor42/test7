package com.messenger.app.data.remote.dto

data class UserDto(
    val id: Int,
    val username: String,
    val displayName: String,
    val avatarUrl: String?,
    val lastName: String? = null,
    val middleName: String? = null,
    val bio: String? = null,
    val url: String? = null,
    val lastSeen: Long?,
    val publicKey: String? = null,
    val isVerified: Boolean = false,
    val verifiedBadge: String? = "blue",
    val verifiedAt: Long? = null,
    val isAdmin: Boolean = false,
    val online: Boolean = false
)

data class AuthResponse(val token: String, val user: UserDto)

data class ChatDto(
    val id: Int,
    val type: String,
    val title: String?,
    val avatarUrl: String?,
    val isEncrypted: Boolean = false,
    val lastText: String?,
    val lastType: String?,
    val lastAt: Long?,
    val unread: Int,
    val pinnedCount: Int = 0,
    val otherUser: UserDto?
)

data class ChatDetailDto(
    val id: Int,
    val type: String,
    val title: String?,
    val avatarUrl: String?,
    val ownerId: Int,
    val isEncrypted: Boolean = false,
    val createdAt: Long,
    val members: List<MemberDto>,
    val pinnedMessageIds: List<Int> = emptyList(),
    val unread: Int = 0,
    val pinnedMessages: List<MessageDto> = emptyList()
)
data class MemberDto(
    val id: Int, val username: String, val displayName: String,
    val avatarUrl: String?, val lastName: String? = null, val middleName: String? = null, val bio: String? = null, val url: String? = null,
    val lastSeen: Long?, val publicKey: String?, val isVerified: Boolean = false, val verifiedBadge: String? = "blue", val isAdmin: Boolean = false, val online: Boolean, val role: String,
    val lastReadAt: Long? = null
)

data class StoryDto(val id:Int, val userId:Int, val fileUrl:String, val type:String, val caption:String?, val views:Int, val createdAt:Long, val expiresAt:Long, val viewed: Boolean = false)
data class StoryFeedDto(val user: UserDto, val stories: List<StoryDto>)
data class FolderDto(val id:Int, val title:String, val icon:String, val chatIds:List<Int>)
data class BotDto(val id:Int, val username:String, val displayName:String, val description:String?, val token:String?, val webhookUrl:String?)
data class BotCommandDto(val command:String, val description:String)
data class CallDto(val id:Int, val chat_id:Int?, val caller_id:Int, val callee_id:Int, val type:String, val status:String, val started_at:Long, val ended_at:Long?, val duration:Int?)

data class StoryReplyDto(val id:Int, val story_id:Int, val user_id:Int, val text:String, val created_at:Long, val username:String?, val display_name:String?, val avatar_url:String?)
data class InlineButtonDto(val text:String, val callback_data:String?, val url:String? = null)
data class InlineKeyboardDto(val inline_keyboard: List<List<InlineButtonDto>>)
data class SfuRoomDto(val id:Int, val chat_id:Int, val title:String?, val created_by:Int, val status:String, val created_at:Long, val ended_at:Long?, val participants: List<SfuParticipantDto>? = null)
data class SfuParticipantDto(val room_id:Int, val user_id:Int, val is_muted:Int, val is_video_on:Int, val is_screen_share:Int, val role:String, val username:String?, val display_name:String?, val avatar_url:String?)
data class StoryPollDto(val id:Int, val story_id:Int, val question:String, val options: List<StoryPollOptionDto>)
data class StoryPollOptionDto(val id:Int, val text:String, val votes:Int)
data class SfuRecordingDto(val id:Int, val room_id:Int, val started_by:Int, val file_url:String?, val status:String, val duration:Int?, val started_at:Long)
data class CryptoProviderDto(val code:String, val name:String, val currencies:List<String> = emptyList())
data class CryptoInvoiceDto(val id:Int, val provider:String, val amount_rub:Double, val amount_crypto:String?, val currency:String, val pay_url:String?, val status:String)
data class SubscriptionPlanDto(val id:Int, val code:String, val title:String, val description:String, val priceRub:Double, val interval:String, val features:List<String>)
data class SubscriptionDto(val id:Int, val planCode:String, val title:String, val amountRub:Double, val method:String, val provider:String, val status:String, val payUrl:String?, val expiresAt:Long?)

data class ReactionDto(val emoji: String, val count: Int, val mine: Boolean)
data class PollOptionDto(val optionId: Int, val text: String, val votes: Int, val voters: String?)
data class ReportDto(val id:Int, val reporter_id:Int, val target_type:String, val target_user_id:Int?, val target_message_id:Int?, val reason:String, val description:String?, val status:String, val created_at:Long, val reporter_username:String? = null, val target_username:String? = null)
data class VerificationRequestDto(val id:Int, val user_id:Int, val display_name:String, val reason:String, val docs_url:String?, val status:String, val created_at:Long, val username:String? = null, val displayName:String? = null, val avatar_url:String? = null)
data class VerificationMeDto(val isVerified:Boolean, val badge:String?, val verifiedAt:Long?, val requests:List<VerificationRequestDto>)
data class MessageDto(
    val id: Int,
    val chatId: Int,
    val senderId: Int,
    val type: String,
    val text: String?,
    val fileUrl: String?,
    val duration: Int?,
    val replyTo: Int?,
    val forwardFrom: Int? = null,
    val isEncrypted: Boolean = false,
    val editedAt: Long? = null,
    val deleted: Boolean = false,
    val isPinned: Boolean = false,
    val createdAt: Long,
    val reactions: List<ReactionDto> = emptyList(),
    val poll: List<PollOptionDto>? = null,
    val replyMarkup: InlineKeyboardDto? = null
)
