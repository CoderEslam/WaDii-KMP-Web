package com.wadii.data.comms

import com.wadii.core.i18n.tr
import com.wadii.domain.comms.AppNotification
import com.wadii.domain.comms.Call
import com.wadii.domain.comms.CallSession
import com.wadii.domain.comms.CallSignal
import com.wadii.domain.comms.CallSignalKind
import com.wadii.domain.comms.CallStatus
import com.wadii.domain.comms.CallType
import com.wadii.domain.comms.ChatMessage
import com.wadii.domain.comms.Conversation
import com.wadii.domain.comms.MessageType
import com.wadii.domain.comms.NotificationType
import com.wadii.domain.comms.ReadReceipt
import com.wadii.domain.comms.RealtimeError
import com.wadii.domain.comms.RtcToken
import com.wadii.domain.comms.TypingSignal
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// Field names mirror the backend records exactly (chat/ChatService, chat/CallService, chat/RtcTokenService,
// chat/ws/ChatStompController, notification/NotificationView).

@Serializable
data class ConversationViewDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("orderId") val orderId: Long = 0,
    @SerialName("customerId") val customerId: Long = 0,
    @SerialName("providerId") val providerId: Long? = null,
    @SerialName("providerUserId") val providerUserId: Long = 0,
    @SerialName("lastMessageAt") val lastMessageAt: String? = null,
    @SerialName("lastMessagePreview") val lastMessagePreview: String? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

@Serializable
data class MessageViewDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("conversationId") val conversationId: Long = 0,
    @SerialName("senderId") val senderId: Long? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("text") val text: String? = null,
    @SerialName("hasFile") val hasFile: Boolean = false,
    @SerialName("contentType") val contentType: String? = null,
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("readAt") val readAt: String? = null
)

/** `ChatController.TextRequest`. */
@Serializable
data class TextRequestDto(@SerialName("text") val text: String)

/** `{count}` of the unread-count endpoints. */
@Serializable
data class CountDto(@SerialName("count") val count: Long = 0)

/** `{updated}` of read / read-all. */
@Serializable
data class UpdatedDto(@SerialName("updated") val updated: Int = 0)

@Serializable
data class CallViewDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("conversationId") val conversationId: Long = 0,
    @SerialName("callerId") val callerId: Long = 0,
    @SerialName("calleeId") val calleeId: Long = 0,
    @SerialName("callType") val callType: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("channelName") val channelName: String? = null,
    @SerialName("startedAt") val startedAt: String? = null,
    @SerialName("answeredAt") val answeredAt: String? = null,
    @SerialName("endedAt") val endedAt: String? = null,
    @SerialName("durationSeconds") val durationSeconds: Long? = null
)

@Serializable
data class RtcTokenDto(
    @SerialName("vendor") val vendor: String? = null,
    @SerialName("token") val token: String = "",
    @SerialName("channelName") val channelName: String? = null,
    @SerialName("uid") val uid: Long = 0,
    @SerialName("appId") val appId: String? = null,
    @SerialName("url") val url: String? = null
)

@Serializable
data class CallSessionDto(
    @SerialName("call") val call: CallViewDto = CallViewDto(),
    @SerialName("token") val token: RtcTokenDto? = null
)

@Serializable
data class NotificationViewDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("type") val type: String? = null,
    @SerialName("title") val title: String? = null,
    @SerialName("body") val body: String? = null,
    @SerialName("orderId") val orderId: Long? = null,
    @SerialName("data") val data: String? = null,
    @SerialName("read") val read: Boolean = false,
    @SerialName("readAt") val readAt: String? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

// ── STOMP payloads ─────────────────────────────────────────────────────────────────────────────────

@Serializable
data class TypingDto(
    @SerialName("conversationId") val conversationId: Long = 0,
    @SerialName("userId") val userId: Long = 0,
    @SerialName("typing") val typing: Boolean = false
)

@Serializable
data class ReadReceiptDto(
    @SerialName("conversationId") val conversationId: Long = 0,
    @SerialName("readBy") val readBy: Long = 0
)

@Serializable
data class CallSignalDto(
    @SerialName("event") val event: String? = null,
    @SerialName("call") val call: CallViewDto = CallViewDto()
)

@Serializable
data class StompErrorDto(
    @SerialName("code") val code: String? = null,
    @SerialName("message") val message: String? = null
)

/** `/app/chat.send`. */
@Serializable
data class StompSendDto(@SerialName("conversationId") val conversationId: Long, @SerialName("text") val text: String)

/** `/app/chat.typing`. */
@Serializable
data class StompTypingDto(@SerialName("conversationId") val conversationId: Long, @SerialName("typing") val typing: Boolean)

/** `/app/chat.read`. */
@Serializable
data class StompReadDto(@SerialName("conversationId") val conversationId: Long)

// ── Mappers ────────────────────────────────────────────────────────────────────────────────────────

fun ConversationViewDto.toDomain() = Conversation(id, orderId, customerId, providerId, providerUserId, lastMessageAt, lastMessagePreview, createdAt)

fun MessageViewDto.toDomain() = ChatMessage(id, conversationId, senderId, MessageType.of(type), text, hasFile, contentType, createdAt, readAt)

fun CallViewDto.toDomain() = Call(
    id, conversationId, callerId, calleeId, CallType.of(callType), CallStatus.of(status), channelName,
    startedAt, answeredAt, endedAt, durationSeconds
)

fun RtcTokenDto.toDomain() = RtcToken(vendor, token, channelName, uid, appId, url)

fun CallSessionDto.toDomain() = CallSession(call.toDomain(), token?.takeIf { it.token.isNotBlank() }?.toDomain())

fun NotificationViewDto.toDomain() = AppNotification(
    id, NotificationType.of(type), title.orEmpty(), body.orEmpty(), orderId, data, read || readAt != null, readAt, createdAt
)

fun TypingDto.toDomain() = TypingSignal(conversationId, userId, typing)
fun ReadReceiptDto.toDomain() = ReadReceipt(conversationId, readBy)
fun CallSignalDto.toDomain() = CallSignal(CallSignalKind.of(event), call.toDomain())
fun StompErrorDto.toDomain() = RealtimeError(code, message ?: tr("Something went wrong."))
