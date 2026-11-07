package com.wadii.domain.comms

import com.wadii.core.i18n.tr
import com.wadii.core.network.Page
import com.wadii.ui.Tone
import com.wadii.utils.RequestState

/** `Conversation.kind` (API_V1 §12). The UI contract enum `features.comms.chat.ConversationKind` maps onto it. */
enum class ChatKind(private val en: String) {
    ORDER("Order"), REQUEST("Request"), LISTING("Listing"), UNKNOWN("Chat");
    val label: String get() = tr(en)
}

data class Conversation(
    val id: Long,
    val kind: ChatKind,
    val refId: Long?,
    val title: String,
    val counterpartName: String,
    val lastMessage: String?,
    val lastMessageAt: String?,
    val unread: Int
)

data class Message(
    val id: Long,
    val senderId: Long?,
    val mine: Boolean,
    val body: String?,
    val fileKey: String?,
    val createdAt: String?
)

/** What a notification points at (`Notification.refType`). */
enum class NotificationRef(val tone: Tone) {
    REQUEST(Tone.INFO), OFFER(Tone.INFO), ORDER(Tone.INFO), DISPUTE(Tone.WARN), WARRANTY_CLAIM(Tone.WARN),
    LISTING(Tone.INFO), SUBSCRIPTION(Tone.WARN), APPLICATION(Tone.INFO), UNKNOWN(Tone.MUTED)
}

data class Notification(
    val id: Long,
    val type: String,
    val title: String,
    val body: String,
    val refType: NotificationRef?,
    val refId: Long?,
    val read: Boolean,
    val createdAt: String?
)

interface CommsRepository {
    suspend fun conversations(page: Int): RequestState<Page<Conversation>>
    /** Get-or-create (`POST /conversations`). REQUEST chats started by the customer need [providerId]. */
    suspend fun start(kind: ChatKind, refId: Long, providerId: Long?): RequestState<Conversation>
    /** Ascending; the server marks them read. [afterId] null = from the start. */
    suspend fun messages(conversationId: Long, afterId: Long?, limit: Int = MESSAGE_PAGE): RequestState<List<Message>>
    suspend fun send(conversationId: Long, body: String?, fileKey: String?): RequestState<Message>

    suspend fun notifications(unreadOnly: Boolean, page: Int): RequestState<Page<Notification>>
    suspend fun unreadCount(): RequestState<Int>
    /** Unread chat messages across all conversations. */
    suspend fun unreadMessages(): RequestState<Int>
    suspend fun markRead(id: Long): RequestState<Unit>
    suspend fun markAllRead(): RequestState<Unit>

    companion object { const val MESSAGE_PAGE = 50 }
}
