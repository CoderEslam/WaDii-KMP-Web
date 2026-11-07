package com.wadii.features.comms.chat

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.i18n.tr
import com.wadii.domain.comms.CommsRepository
import com.wadii.domain.comms.Conversation
import com.wadii.domain.comms.Message
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

// ── Conversations list ──────────────────────────────────────────────────────────────────────────────

data class ConversationsState(val conversations: Paged<Conversation> = Paged())

sealed interface ConversationsEvent {
    /** Fired by the screen on appear and every 15 s while it is shown: first load, then a quiet refresh. */
    data object Poll : ConversationsEvent
    data object Retry : ConversationsEvent
    data object More : ConversationsEvent
}

/** `GET /conversations` (API_V1 §12). Keeps `AppState.unreadMessages` = sum of `unread` of the loaded rows. */
class ConversationsViewModel(private val repo: CommsRepository) : BaseViewModel<ConversationsState, ConversationsEvent>() {
    override val initialState: ConversationsState get() = ConversationsState()
    override val state: StateFlow<ConversationsState> = _state.asStateFlow()

    override fun onEvent(event: ConversationsEvent) {
        when (event) {
            ConversationsEvent.Poll -> poll()
            ConversationsEvent.Retry -> load(reset = true)
            ConversationsEvent.More -> load(reset = false)
        }
    }

    private fun poll() {
        val p = _state.value.conversations
        if (p.loading) return
        // Only page 0 is refreshed quietly; once the user loaded more pages a refresh would drop them.
        if (!p.loadedOnce || p.page == 0) load(reset = true)
    }

    private fun load(reset: Boolean) = screenModelScope.launch {
        val current = _state.value.conversations
        if (current.loading) return@launch
        val page = if (reset) 0 else current.nextPage
        _state.value = _state.value.copy(conversations = current.startLoading())
        when (val r = repo.conversations(page)) {
            is RequestState.Success -> {
                val next = _state.value.conversations.loaded(r.data, reset)
                _state.value = _state.value.copy(conversations = next)
                AppState.unreadMessages = next.items.sumOf { it.unread }
            }
            is RequestState.Error -> {
                // A failed quiet refresh keeps what is on screen.
                val keep = reset && current.loadedOnce
                _state.value = _state.value.copy(conversations = if (keep) _state.value.conversations.copy(loading = false) else _state.value.conversations.failed(r))
            }
            else -> {}
        }
    }
}

// ── One conversation ────────────────────────────────────────────────────────────────────────────────

data class ConversationState(
    val messages: RequestState<List<Message>> = RequestState.Idle,
    val draft: String = "",
    /** An uploaded image waiting to be sent with the next message. */
    val attachmentKey: String? = null,
    val sending: Boolean = false,
    val sendError: String? = null
)

sealed interface ConversationEvent {
    /** Fired on appear and every 4 s while the screen is shown: initial load, then `afterId` = last id. */
    data object Poll : ConversationEvent
    data object Retry : ConversationEvent
    data class Draft(val text: String) : ConversationEvent
    data class Attach(val key: String?) : ConversationEvent
    data object Send : ConversationEvent
}

/** `GET/POST /conversations/{id}/messages` (API_V1 §12). Reading marks the messages read on the server. */
class ConversationViewModel(private val conversationId: Long, private val repo: CommsRepository) :
    BaseViewModel<ConversationState, ConversationEvent>() {
    override val initialState: ConversationState get() = ConversationState()
    override val state: StateFlow<ConversationState> = _state.asStateFlow()

    private var fetching = false

    override fun onEvent(event: ConversationEvent) {
        when (event) {
            ConversationEvent.Poll -> if (_state.value.messages is RequestState.Success) fetchNew() else if (_state.value.messages !is RequestState.Error) loadAll()
            ConversationEvent.Retry -> loadAll()
            is ConversationEvent.Draft -> updateState { it.copy(draft = event.text, sendError = null) }
            is ConversationEvent.Attach -> updateState { it.copy(attachmentKey = event.key, sendError = null) }
            ConversationEvent.Send -> send()
        }
    }

    /**
     * The contract doesn't say which 50 come back without `afterId`, so keep asking with the last id until a short
     * page arrives: that reaches the newest message either way.
     */
    private fun loadAll() {
        if (fetching) return
        fetching = true
        screenModelScope.launch {
            try {
                _state.value = _state.value.copy(messages = RequestState.Loading)
                val all = mutableListOf<Message>()
                var afterId: Long? = null
                for (round in 0 until 40) {
                    when (val r = repo.messages(conversationId, afterId)) {
                        is RequestState.Success -> {
                            all += r.data
                            if (r.data.size < CommsRepository.MESSAGE_PAGE || r.data.isEmpty()) break
                            afterId = r.data.last().id
                        }
                        is RequestState.Error -> { _state.value = _state.value.copy(messages = r); return@launch }
                        else -> break
                    }
                }
                _state.value = _state.value.copy(messages = RequestState.Success(merge(emptyList(), all)))
            } finally {
                fetching = false
            }
        }
    }

    private fun fetchNew() {
        if (fetching) return
        fetching = true
        screenModelScope.launch {
            try {
                val have = _state.value.messages.getSuccessDataOrNull() ?: return@launch
                // Errors while polling are ignored; the next tick tries again.
                val r = repo.messages(conversationId, have.lastOrNull()?.id)
                if (r is RequestState.Success && r.data.isNotEmpty()) {
                    val now = _state.value.messages.getSuccessDataOrNull() ?: have
                    _state.value = _state.value.copy(messages = RequestState.Success(merge(now, r.data)))
                }
            } finally {
                fetching = false
            }
        }
    }

    private fun send() {
        val s = _state.value
        val body = s.draft.trim().ifBlank { null }
        val key = s.attachmentKey
        if (s.sending || (body == null && key == null)) return
        screenModelScope.launch {
            _state.value = _state.value.copy(sending = true, sendError = null)
            when (val r = repo.send(conversationId, body, key)) {
                is RequestState.Success -> {
                    val now = _state.value.messages.getSuccessDataOrNull().orEmpty()
                    _state.value = _state.value.copy(
                        sending = false, draft = "", attachmentKey = null,
                        messages = RequestState.Success(merge(now, listOf(r.data)))
                    )
                }
                is RequestState.Error -> {
                    _state.value = _state.value.copy(sending = false, sendError = r.details["body"] ?: r.message)
                    AppState.toast(tr("Message not sent: {0}", r.message), isError = true)
                }
                else -> _state.value = _state.value.copy(sending = false)
            }
        }
    }

    /** Appends without duplicates (a poll can return a message we just sent), ascending by id. */
    private fun merge(have: List<Message>, incoming: List<Message>): List<Message> {
        val ids = have.mapTo(HashSet()) { it.id }
        return (have + incoming.filter { ids.add(it.id) }).sortedBy { it.id }
    }
}
