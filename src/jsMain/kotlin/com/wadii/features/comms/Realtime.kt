package com.wadii.features.comms

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.wadii.core.network.ApiConfig
import com.wadii.core.network.apiJson
import com.wadii.core.session.Session
import com.wadii.data.comms.CallSignalDto
import com.wadii.data.comms.MessageViewDto
import com.wadii.data.comms.NotificationViewDto
import com.wadii.data.comms.ReadReceiptDto
import com.wadii.data.comms.StompClient
import com.wadii.data.comms.StompErrorDto
import com.wadii.data.comms.StompReadDto
import com.wadii.data.comms.StompState
import com.wadii.data.comms.StompTypingDto
import com.wadii.data.comms.TypingDto
import com.wadii.data.comms.toDomain
import com.wadii.domain.comms.AppNotification
import com.wadii.domain.comms.ChatMessage
import com.wadii.domain.comms.ChatRepository
import com.wadii.domain.comms.Conversation
import com.wadii.domain.comms.NotificationsRepository
import com.wadii.domain.comms.ReadReceipt
import com.wadii.domain.comms.TypingSignal
import com.wadii.features.comms.call.CallController
import com.wadii.features.comms.call.CallLayer
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import org.koin.mp.KoinPlatform

private external fun encodeURIComponent(str: String): String

/** A transient card shown by [CommsLayer] (new notification / message while the user is elsewhere). */
data class CommsToast(
    val id: Int,
    val title: String,
    val body: String,
    val icon: String,
    val notification: AppNotification? = null,
    val conversationId: Long? = null
)

/**
 * Koin-free entry point of the realtime layer (API_REFERENCE §18). The app shell calls [start] after sign-in and
 * [stop] on sign-out, reads [unreadMessages] / [unreadNotifications] for badges and renders [CommsLayer] once.
 *
 * Owns one STOMP connection to `/ws-native` and fans its queues out as flows the comms screens collect.
 */
object Comms {
    var unreadMessages by mutableStateOf(0)
        private set
    var unreadNotifications by mutableStateOf(0)
        private set
    /** Realtime connection state as Compose state (for a status dot / "reconnecting" hint). */
    var connectionState by mutableStateOf(StompState.DISCONNECTED)
        private set

    private val stomp = StompClient(
        urlProvider = { Session.token?.let { "${ApiConfig.STOMP_URL}?token=${encodeURIComponent(it)}" } },
        tokenProvider = { Session.token }
    )
    val connection: StateFlow<StompState> get() = stomp.state
    val isConnected: Boolean get() = stomp.isConnected

    private val _messages = MutableSharedFlow<ChatMessage>(extraBufferCapacity = 64)
    private val _typing = MutableSharedFlow<TypingSignal>(extraBufferCapacity = 64)
    private val _receipts = MutableSharedFlow<ReadReceipt>(extraBufferCapacity = 32)
    private val _notifications = MutableSharedFlow<AppNotification>(extraBufferCapacity = 32)
    val messages: SharedFlow<ChatMessage> = _messages.asSharedFlow()
    val typing: SharedFlow<TypingSignal> = _typing.asSharedFlow()
    val receipts: SharedFlow<ReadReceipt> = _receipts.asSharedFlow()
    val notifications: SharedFlow<AppNotification> = _notifications.asSharedFlow()

    /** Toasts rendered by [CommsLayer]. */
    val toasts = mutableStateListOf<CommsToast>()
    private var toastCounter = 0

    /** Set by the screens while visible, to skip toasts / unread bumps for what the user is looking at. */
    internal var openConversationId: Long? = null
    internal var inboxVisible: Boolean = false

    /** Conversations seen in lists / order buttons, so a conversation screen can show its order without a lookup. */
    internal val conversationCache = HashMap<Long, Conversation>()

    private var scope: CoroutineScope? = null
    private var countsJob: Job? = null

    private val chat: ChatRepository get() = KoinPlatform.getKoin().get()
    private val inbox: NotificationsRepository get() = KoinPlatform.getKoin().get()

    val myId: Long? get() = Session.user?.id

    /** Connects (idempotent). No-op while signed out. */
    fun start() {
        if (Session.token == null) return
        if (scope != null) { stomp.connect(); return }
        val s = MainScope()
        scope = s
        registerSubscriptions()
        s.launch { stomp.state.collect { st ->
            val wasConnected = connectionState == StompState.CONNECTED
            connectionState = st
            // Anything pushed while the socket was down is only on the server: re-read the counters.
            if (st == StompState.CONNECTED && !wasConnected) refreshCounts()
        } }
        // Fallback polling while realtime is down (and a slow safety net while it is up).
        s.launch {
            while (true) {
                delay(if (stomp.isConnected) 120_000 else 45_000)
                if (Session.token == null) { stop(); break }
                refreshCounts()
            }
        }
        stomp.connect()
        refreshCounts()
    }

    /** Disconnects for good and clears every per-user state (sign-out). */
    fun stop() {
        CallController.reset(hangUp = Session.token != null)
        stomp.disconnect()
        scope?.cancel()
        scope = null
        countsJob = null
        unreadMessages = 0
        unreadNotifications = 0
        connectionState = StompState.DISCONNECTED
        toasts.clear()
        conversationCache.clear()
        openConversationId = null
        inboxVisible = false
    }

    /** Re-reads both unread counters from the server (debounced). */
    fun refreshCounts() {
        val s = scope ?: return
        countsJob?.cancel()
        countsJob = s.launch {
            delay(300)
            if (Session.token == null) return@launch
            (chat.unreadCount() as? RequestState.Success)?.let { unreadMessages = it.data.toInt() }
            (inbox.unreadCount() as? RequestState.Success)?.let { unreadNotifications = it.data.toInt() }
        }
    }

    /** `/app/chat.typing`. Silently skipped when offline (typing is best-effort). */
    fun sendTyping(conversationId: Long, typing: Boolean) {
        stomp.send("/app/chat.typing", apiJson.encodeToString(StompTypingDto.serializer(), StompTypingDto(conversationId, typing)))
    }

    /** `/app/chat.read`. Returns false when offline so the caller uses REST. */
    fun sendRead(conversationId: Long): Boolean =
        stomp.send("/app/chat.read", apiJson.encodeToString(StompReadDto.serializer(), StompReadDto(conversationId)))

    fun remember(conversation: Conversation) { conversationCache[conversation.id] = conversation }

    fun dismissToast(id: Int) { toasts.removeAll { it.id == id } }

    internal fun toast(t: (Int) -> CommsToast) {
        val s = scope ?: return
        val toast = t(++toastCounter)
        toasts.add(toast)
        while (toasts.size > 3) toasts.removeAt(0)
        s.launch { delay(7000); dismissToast(toast.id) }
    }

    private fun registerSubscriptions() {
        stomp.onError = { msg -> console.warn("WaDii realtime: $msg") }
        stomp.subscribe("/user/queue/notifications") { body ->
            val n = decode(body, NotificationViewDto.serializer())?.toDomain() ?: return@subscribe
            _notifications.tryEmit(n)
            refreshCounts()
            if (!inboxVisible) toast { CommsToast(it, n.title.ifBlank { n.type.label }, n.body, n.type.icon, notification = n) }
        }
        stomp.subscribe("/user/queue/messages") { body ->
            val m = decode(body, MessageViewDto.serializer())?.toDomain() ?: return@subscribe
            _messages.tryEmit(m)
            conversationCache[m.conversationId]?.let {
                conversationCache[m.conversationId] = it.copy(lastMessageAt = m.createdAt, lastMessagePreview = m.preview)
            }
            if (m.senderId != myId) {
                refreshCounts()
                if (openConversationId != m.conversationId) {
                    val order = conversationCache[m.conversationId]?.orderId
                    toast { CommsToast(it, if (order != null) tr("New message · order #{0}", order) else tr("New message"), m.preview, com.wadii.ui.Icons.CHAT, conversationId = m.conversationId) }
                }
            }
        }
        stomp.subscribe("/user/queue/typing") { body -> decode(body, TypingDto.serializer())?.let { _typing.tryEmit(it.toDomain()) } }
        stomp.subscribe("/user/queue/read-receipts") { body ->
            decode(body, ReadReceiptDto.serializer())?.let { _receipts.tryEmit(it.toDomain()) }
        }
        stomp.subscribe("/user/queue/calls") { body -> decode(body, CallSignalDto.serializer())?.let { CallController.onSignal(it.toDomain()) } }
        stomp.subscribe("/user/queue/errors") { body ->
            val e = decode(body, StompErrorDto.serializer())?.toDomain() ?: return@subscribe
            AppState.toast(e.message, isError = true)
        }
    }

    private fun <T> decode(body: String, serializer: kotlinx.serialization.KSerializer<T>): T? = try {
        apiJson.decodeFromString(serializer, body)
    } catch (e: Throwable) {
        console.warn("WaDii realtime: unreadable payload", e)
        null
    }
}

/**
 * Rendered once at the app root inside the Navigator: incoming-call overlay, active call UI and toasts for new
 * notifications / messages while the user is elsewhere.
 */
@Composable
fun CommsLayer() {
    CallLayer()
    CommsToasts()
}
