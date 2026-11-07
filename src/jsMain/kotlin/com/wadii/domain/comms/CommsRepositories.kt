package com.wadii.domain.comms

import com.wadii.core.UploadFile
import com.wadii.core.network.Page
import com.wadii.utils.RequestState

/** Order chat (§17). Every call is checked by the server against the JWT (participants; SUPPORT may read). */
interface ChatRepository {
    suspend fun conversations(page: Int, size: Int = 20): RequestState<Page<Conversation>>
    /** 404 `CONVERSATION_NOT_FOUND` until an offer is accepted; 403 when the caller may not read it. */
    suspend fun forOrder(orderId: Long): RequestState<Conversation>
    /** Newest first. */
    suspend fun messages(conversationId: Long, page: Int, size: Int = 30): RequestState<Page<ChatMessage>>
    suspend fun sendText(conversationId: Long, text: String): RequestState<ChatMessage>
    suspend fun sendMedia(conversationId: Long, file: UploadFile, caption: String?): RequestState<ChatMessage>
    /** Returns how many messages were marked read. */
    suspend fun markRead(conversationId: Long): RequestState<Int>
    suspend fun unreadCount(): RequestState<Long>
}

/** Calls inside an order conversation (§17). Tokens only come from the server. */
interface CallsRepository {
    suspend fun start(conversationId: Long, type: CallType, vendor: RtcVendor): RequestState<CallSession>
    suspend fun accept(callId: Long, vendor: RtcVendor): RequestState<CallSession>
    suspend fun reject(callId: Long): RequestState<Call>
    suspend fun end(callId: Long): RequestState<Call>
    suspend fun token(callId: Long, vendor: RtcVendor): RequestState<RtcToken>
}

/** The caller's own inbox (§19). */
interface NotificationsRepository {
    suspend fun list(unreadOnly: Boolean, page: Int, size: Int = 20): RequestState<Page<AppNotification>>
    suspend fun unreadCount(): RequestState<Long>
    suspend fun markRead(id: Long): RequestState<AppNotification>
    suspend fun markAllRead(): RequestState<Int>
}
