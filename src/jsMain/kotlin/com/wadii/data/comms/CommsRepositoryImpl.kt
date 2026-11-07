package com.wadii.data.comms

import com.wadii.core.network.ApiClient
import com.wadii.core.network.Page
import com.wadii.core.network.PageDto
import com.wadii.core.network.map
import com.wadii.core.wireEnum
import com.wadii.data.shared.CountDto
import com.wadii.domain.comms.ChatKind
import com.wadii.domain.comms.CommsRepository
import com.wadii.domain.comms.Conversation
import com.wadii.domain.comms.Message
import com.wadii.domain.comms.Notification
import com.wadii.domain.comms.NotificationRef
import com.wadii.utils.RequestState
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class ConversationDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("kind") val kind: String? = null,
    @SerialName("refId") val refId: Long? = null,
    @SerialName("title") val title: String = "",
    @SerialName("counterpartName") val counterpartName: String = "",
    @SerialName("lastMessage") val lastMessage: String? = null,
    @SerialName("lastMessageAt") val lastMessageAt: String? = null,
    @SerialName("unread") val unread: Int = 0
)

@Serializable
data class MessageDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("senderId") val senderId: Long? = null,
    @SerialName("mine") val mine: Boolean = false,
    @SerialName("body") val body: String? = null,
    @SerialName("fileKey") val fileKey: String? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

@Serializable
data class NotificationDto(
    @SerialName("id") val id: Long = 0,
    @SerialName("type") val type: String = "",
    @SerialName("title") val title: String = "",
    @SerialName("body") val body: String = "",
    @SerialName("refType") val refType: String? = null,
    @SerialName("refId") val refId: Long? = null,
    @SerialName("read") val read: Boolean = false,
    @SerialName("createdAt") val createdAt: String? = null
)

/** Body of `POST /conversations` (get-or-create). */
@Serializable
data class StartConversationBody(
    @SerialName("kind") val kind: String,
    @SerialName("refId") val refId: Long,
    @SerialName("providerId") val providerId: Long? = null
)

/** Body of `POST /conversations/{id}/messages`; at least one of the two is set. */
@Serializable
data class SendMessageBody(
    @SerialName("body") val body: String? = null,
    @SerialName("fileKey") val fileKey: String? = null
)

fun ConversationDto.toDomain() = Conversation(id, wireEnum(kind, ChatKind.UNKNOWN), refId, title, counterpartName, lastMessage, lastMessageAt, unread)
fun MessageDto.toDomain() = Message(id, senderId, mine, body, fileKey, createdAt)
fun NotificationDto.toDomain() = Notification(id, type, title, body, refType?.let { wireEnum(it, NotificationRef.UNKNOWN) }, refId, read, createdAt)

class CommsRepositoryImpl(private val api: ApiClient) : CommsRepository {
    override suspend fun conversations(page: Int): RequestState<Page<Conversation>> =
        api.get<PageDto<ConversationDto>>("/conversations", mapOf("page" to page, "size" to 20)).map { p -> p.map { it.toDomain() } }

    override suspend fun start(kind: ChatKind, refId: Long, providerId: Long?): RequestState<Conversation> =
        api.post<StartConversationBody, ConversationDto>("/conversations", StartConversationBody(kind.name, refId, providerId)).map { it.toDomain() }

    override suspend fun messages(conversationId: Long, afterId: Long?, limit: Int): RequestState<List<Message>> =
        api.get<List<MessageDto>>("/conversations/$conversationId/messages", mapOf("afterId" to afterId, "limit" to limit))
            .map { list -> list.map { it.toDomain() } }

    override suspend fun send(conversationId: Long, body: String?, fileKey: String?): RequestState<Message> =
        api.post<SendMessageBody, MessageDto>("/conversations/$conversationId/messages", SendMessageBody(body, fileKey)).map { it.toDomain() }

    override suspend fun notifications(unreadOnly: Boolean, page: Int): RequestState<Page<Notification>> =
        api.get<PageDto<NotificationDto>>("/notifications", mapOf("unreadOnly" to (if (unreadOnly) true else null), "page" to page, "size" to 20))
            .map { p -> p.map { it.toDomain() } }

    override suspend fun unreadCount(): RequestState<Int> = api.get<CountDto>("/notifications/unread-count").map { it.count }
    override suspend fun unreadMessages(): RequestState<Int> = api.get<CountDto>("/conversations/unread-count").map { it.count }

    override suspend fun markRead(id: Long): RequestState<Unit> = api.post("/notifications/$id/read")

    override suspend fun markAllRead(): RequestState<Unit> = api.post("/notifications/read-all")
}
