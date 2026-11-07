package com.wadii.data.comms

import com.wadii.core.UploadFile
import com.wadii.core.network.ApiClient
import com.wadii.core.network.Page
import com.wadii.core.network.PageDto
import com.wadii.core.network.map
import com.wadii.domain.comms.AppNotification
import com.wadii.domain.comms.Call
import com.wadii.domain.comms.CallSession
import com.wadii.domain.comms.CallType
import com.wadii.domain.comms.CallsRepository
import com.wadii.domain.comms.ChatMessage
import com.wadii.domain.comms.ChatRepository
import com.wadii.domain.comms.Conversation
import com.wadii.domain.comms.NotificationsRepository
import com.wadii.domain.comms.RtcToken
import com.wadii.domain.comms.RtcVendor
import com.wadii.utils.RequestState

class ChatRepositoryImpl(private val api: ApiClient) : ChatRepository {
    override suspend fun conversations(page: Int, size: Int): RequestState<Page<Conversation>> =
        api.get<PageDto<ConversationViewDto>>("/conversations", mapOf("page" to page, "size" to size)).map { p -> p.map { it.toDomain() } }

    override suspend fun forOrder(orderId: Long): RequestState<Conversation> =
        api.get<ConversationViewDto>("/orders/$orderId/conversation").map { it.toDomain() }

    override suspend fun messages(conversationId: Long, page: Int, size: Int): RequestState<Page<ChatMessage>> =
        api.get<PageDto<MessageViewDto>>("/conversations/$conversationId/messages", mapOf("page" to page, "size" to size))
            .map { p -> p.map { it.toDomain() } }

    override suspend fun sendText(conversationId: Long, text: String): RequestState<ChatMessage> =
        api.post<TextRequestDto, MessageViewDto>("/conversations/$conversationId/messages", TextRequestDto(text)).map { it.toDomain() }

    override suspend fun sendMedia(conversationId: Long, file: UploadFile, caption: String?): RequestState<ChatMessage> =
        api.upload<MessageViewDto>("/conversations/$conversationId/media", file, mapOf("caption" to caption?.takeIf { it.isNotBlank() }))
            .map { it.toDomain() }

    override suspend fun markRead(conversationId: Long): RequestState<Int> =
        api.post<UpdatedDto>("/conversations/$conversationId/read").map { it.updated }

    override suspend fun unreadCount(): RequestState<Long> =
        api.get<CountDto>("/conversations/unread-count").map { it.count }
}

class CallsRepositoryImpl(private val api: ApiClient) : CallsRepository {
    override suspend fun start(conversationId: Long, type: CallType, vendor: RtcVendor): RequestState<CallSession> =
        api.post<CallSessionDto>("/conversations/$conversationId/calls", mapOf("type" to type.name, "vendor" to vendor.name)).map { it.toDomain() }

    override suspend fun accept(callId: Long, vendor: RtcVendor): RequestState<CallSession> =
        api.post<CallSessionDto>("/calls/$callId/accept", mapOf("vendor" to vendor.name)).map { it.toDomain() }

    override suspend fun reject(callId: Long): RequestState<Call> =
        api.post<CallViewDto>("/calls/$callId/reject").map { it.toDomain() }

    override suspend fun end(callId: Long): RequestState<Call> =
        api.post<CallViewDto>("/calls/$callId/end").map { it.toDomain() }

    override suspend fun token(callId: Long, vendor: RtcVendor): RequestState<RtcToken> =
        api.post<RtcTokenDto>("/calls/$callId/token", mapOf("vendor" to vendor.name)).map { it.toDomain() }
}

class NotificationsRepositoryImpl(private val api: ApiClient) : NotificationsRepository {
    override suspend fun list(unreadOnly: Boolean, page: Int, size: Int): RequestState<Page<AppNotification>> =
        api.get<PageDto<NotificationViewDto>>("/notifications", mapOf("unreadOnly" to unreadOnly, "page" to page, "size" to size))
            .map { p -> p.map { it.toDomain() } }

    override suspend fun unreadCount(): RequestState<Long> =
        api.get<CountDto>("/notifications/unread-count").map { it.count }

    override suspend fun markRead(id: Long): RequestState<AppNotification> =
        api.post<NotificationViewDto>("/notifications/$id/read").map { it.toDomain() }

    override suspend fun markAllRead(): RequestState<Int> =
        api.post<UpdatedDto>("/notifications/read-all").map { it.updated }
}
