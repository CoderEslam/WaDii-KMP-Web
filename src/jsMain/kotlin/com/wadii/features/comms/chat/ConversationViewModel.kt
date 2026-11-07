package com.wadii.features.comms.chat

import com.wadii.core.i18n.tr
import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.UploadFile
import com.wadii.core.session.Role
import com.wadii.core.session.Session
import com.wadii.data.comms.StompState
import com.wadii.domain.comms.ChatMessage
import com.wadii.domain.comms.ChatRepository
import com.wadii.domain.comms.Conversation
import com.wadii.features.comms.Comms
import com.wadii.ui.UploadStatus
import com.wadii.utils.RequestState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.js.Date

const val MAX_TEXT = 4000
const val MAX_MEDIA_BYTES = 10 * 1024 * 1024

data class ConversationState(
    /** Order / participants, when known (cache or the caller's conversation list). Null for support admins. */
    val conversation: Conversation? = null,
    /** Oldest first. */
    val messages: List<ChatMessage> = emptyList(),
    val page: Int = -1,
    val totalPages: Int = 0,
    val loading: Boolean = false,
    val loadError: RequestState.Error? = null,
    val draft: String = "",
    val attachment: UploadFile? = null,
    val upload: UploadStatus = UploadStatus.Idle,
    val sending: Boolean = false,
    val sendError: String? = null,
    val otherTyping: Boolean = false,
    /** Bumped when the newest end changed (new message), so the screen scrolls to the bottom. */
    val tailVersion: Int = 0
) {
    val loadedOnce: Boolean get() = page >= 0
    val hasOlder: Boolean get() = loadedOnce && page + 1 < totalPages
    val me: Long? get() = Session.user?.id
    /** Admins (SUPPORT) only read; a known conversation tells participants apart exactly. */
    val readOnly: Boolean get() = Session.role == Role.ADMIN || (conversation != null && !conversation.isParticipant(me))
    val canSend: Boolean get() = !readOnly && !sending && (draft.isNotBlank() || attachment != null) && draft.length <= MAX_TEXT
}

sealed interface ConversationEvent {
    data object Retry : ConversationEvent
    data object LoadOlder : ConversationEvent
    data class Draft(val text: String) : ConversationEvent
    data class Attach(val file: UploadFile) : ConversationEvent
    data object RemoveAttachment : ConversationEvent
    data object Send : ConversationEvent
    /** The screen is visible (tab focused): mark what the other side sent as read. */
    data object Seen : ConversationEvent
}

/**
 * One order conversation (§17): messages newest-first from the server, shown oldest-first; live updates from
 * STOMP (`/user/queue/messages`, typing, read receipts). Sending goes through REST so the server's message
 * (real id, timestamps) is what's shown; the STOMP echo of the same id is merged, never duplicated.
 */
class ConversationViewModel(
    private val conversationId: Long,
    private val chat: ChatRepository
) : BaseViewModel<ConversationState, ConversationEvent>() {
    // Getter runs in the base constructor, before [conversationId] is assigned: keep it parameter-free.
    override val initialState get() = ConversationState()
    override val state: StateFlow<ConversationState> = _state.asStateFlow()

    private var typingOffJob: Job? = null
    private var typingSentAt = 0.0
    private var typingClearJob: Job? = null
    private var visible = false

    init {
        Comms.conversationCache[conversationId]?.let { c -> _state.update { it.copy(conversation = c) } }
        loadPage(0)
        resolveConversation()
        listen()
    }

    override fun onEvent(event: ConversationEvent) {
        when (event) {
            ConversationEvent.Retry -> loadPage(if (_state.value.loadedOnce) _state.value.page + 1 else 0)
            ConversationEvent.LoadOlder -> if (_state.value.hasOlder && !_state.value.loading) loadPage(_state.value.page + 1)
            is ConversationEvent.Draft -> onDraft(event.text)
            is ConversationEvent.Attach -> attach(event.file)
            ConversationEvent.RemoveAttachment -> _state.update { it.copy(attachment = null, upload = UploadStatus.Idle, sendError = null) }
            ConversationEvent.Send -> send()
            ConversationEvent.Seen -> { visible = true; markReadIfNeeded() }
        }
    }

    fun setVisible(v: Boolean) {
        visible = v
        if (v) markReadIfNeeded()
    }

    private fun loadPage(page: Int) = screenModelScope.launch {
        _state.update { it.copy(loading = true, loadError = null) }
        when (val r = chat.messages(conversationId, page)) {
            is RequestState.Success -> {
                val p = r.data
                _state.update { s ->
                    s.copy(
                        messages = merge(s.messages, p.items),
                        page = maxOf(s.page, p.page), totalPages = p.totalPages,
                        loading = false,
                        tailVersion = if (page == 0) s.tailVersion + 1 else s.tailVersion
                    )
                }
                if (page == 0) markReadIfNeeded()
            }
            is RequestState.Error -> _state.update { it.copy(loading = false, loadError = r) }
            else -> {}
        }
    }

    /** Re-reads the newest page (after a reconnect), keeping what's loaded. */
    private fun refreshTail() = screenModelScope.launch {
        val r = chat.messages(conversationId, 0) as? RequestState.Success ?: return@launch
        _state.update { s -> s.copy(messages = merge(s.messages, r.data.items), tailVersion = s.tailVersion + 1) }
        markReadIfNeeded()
    }

    /** No `GET /conversations/{id}` exists: find the conversation in the caller's list (participants only). */
    private fun resolveConversation() {
        if (_state.value.conversation != null || Session.role == Role.ADMIN) return
        screenModelScope.launch {
            var page = 0
            while (page < 5) {
                val r = chat.conversations(page, 100) as? RequestState.Success ?: return@launch
                r.data.items.forEach { Comms.remember(it) }
                r.data.items.firstOrNull { it.id == conversationId }?.let { c -> _state.update { it.copy(conversation = c) }; return@launch }
                if (r.data.isLast) return@launch
                page++
            }
        }
    }

    private fun listen() {
        screenModelScope.launch {
            Comms.messages.collect { m ->
                if (m.conversationId != conversationId) return@collect
                _state.update { s -> s.copy(messages = merge(s.messages, listOf(m)), tailVersion = s.tailVersion + 1,
                    otherTyping = if (m.senderId != s.me) false else s.otherTyping) }
                if (m.senderId != _state.value.me) markReadIfNeeded()
            }
        }
        screenModelScope.launch {
            Comms.typing.collect { t ->
                if (t.conversationId != conversationId || t.userId == _state.value.me) return@collect
                _state.update { it.copy(otherTyping = t.typing) }
                typingClearJob?.cancel()
                if (t.typing) typingClearJob = screenModelScope.launch { delay(6000); _state.update { it.copy(otherTyping = false) } }
            }
        }
        screenModelScope.launch {
            Comms.receipts.collect { r ->
                if (r.conversationId != conversationId || r.readBy == _state.value.me) return@collect
                // The server set readAt on our messages; reload the newest page for the exact values.
                refreshTail()
            }
        }
        screenModelScope.launch {
            var first = true
            Comms.connection.collect { st ->
                if (st == StompState.CONNECTED && !first) refreshTail()
                first = false
            }
        }
    }

    private fun markReadIfNeeded() {
        val s = _state.value
        if (!visible || s.readOnly) return
        val me = s.me ?: return
        if (s.messages.none { it.senderId != me && it.readAt == null }) return
        // Optimistic only for our own badge; the receipt the other side sees comes from the server.
        val now = Date().toISOString()
        _state.update { st -> st.copy(messages = st.messages.map { if (it.senderId != me && it.readAt == null) it.copy(readAt = now) else it }) }
        screenModelScope.launch {
            if (!Comms.sendRead(conversationId)) chat.markRead(conversationId) else delay(800)
            Comms.refreshCounts()
        }
    }

    private fun onDraft(text: String) {
        _state.update { it.copy(draft = text, sendError = null) }
        if (_state.value.readOnly) return
        val now = Date.now()
        if (text.isNotBlank() && now - typingSentAt > 3000) {
            typingSentAt = now
            Comms.sendTyping(conversationId, true)
        }
        typingOffJob?.cancel()
        typingOffJob = screenModelScope.launch { delay(4000); stopTyping() }
    }

    private fun stopTyping() {
        if (typingSentAt > 0) Comms.sendTyping(conversationId, false)
        typingSentAt = 0.0
    }

    private fun attach(file: UploadFile) {
        val error = when {
            file.bytes.size > MAX_MEDIA_BYTES -> tr("That file is over 10 MB.")
            !(file.type.startsWith("image/") || file.type.startsWith("audio/")) -> tr("Send a photo (JPG, PNG, WebP) or audio (MP3, OGG, M4A).")
            else -> null
        }
        _state.update { if (error != null) it.copy(sendError = error) else it.copy(attachment = file, upload = UploadStatus.Idle, sendError = null) }
    }

    private fun send() = screenModelScope.launch {
        val s = _state.value
        if (!s.canSend) return@launch
        typingOffJob?.cancel()
        stopTyping()
        val text = s.draft.trim()
        val file = s.attachment
        _state.update { it.copy(sending = true, sendError = null, upload = if (file != null) UploadStatus.Uploading else it.upload) }
        val r = if (file != null) chat.sendMedia(conversationId, file, text.ifBlank { null }) else chat.sendText(conversationId, text)
        when (r) {
            is RequestState.Success -> _state.update { st ->
                st.copy(
                    messages = merge(st.messages, listOf(r.data)), sending = false, draft = "", attachment = null,
                    upload = UploadStatus.Idle, tailVersion = st.tailVersion + 1
                )
            }
            is RequestState.Error -> _state.update {
                it.copy(sending = false, sendError = r.message, upload = if (file != null) UploadStatus.Failed(r.message) else it.upload)
            }
            else -> {}
        }
    }

    override fun onDispose() {
        if (typingSentAt > 0) Comms.sendTyping(conversationId, false)
        super.onDispose()
    }

    private fun merge(current: List<ChatMessage>, incoming: List<ChatMessage>): List<ChatMessage> {
        if (incoming.isEmpty()) return current
        val byId = LinkedHashMap<Long, ChatMessage>()
        current.forEach { byId[it.id] = it }
        incoming.forEach { m ->
            val old = byId[m.id]
            // Keep a known readAt if a stale copy arrives without it.
            byId[m.id] = if (old != null && m.readAt == null && old.readAt != null) m.copy(readAt = old.readAt) else m
        }
        return byId.values.sortedBy { it.id }
    }
}
