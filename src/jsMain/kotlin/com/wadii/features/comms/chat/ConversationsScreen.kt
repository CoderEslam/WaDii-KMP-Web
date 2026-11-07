package com.wadii.features.comms.chat

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.rememberNow
import com.wadii.core.session.Role
import com.wadii.core.session.Session
import com.wadii.core.timeAgo
import com.wadii.domain.comms.ChatRepository
import com.wadii.domain.comms.Conversation
import com.wadii.features.comms.Comms
import com.wadii.ui.Avatar
import com.wadii.ui.AvatarSize
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.PageHeader
import com.wadii.ui.PagedList
import com.wadii.ui.classNames
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.Button
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text

data class ConversationsState(
    val list: Paged<Conversation> = Paged(),
    /** Conversations that received a message from the other side since this screen opened. */
    val fresh: Set<Long> = emptySet()
)

sealed interface ConversationsEvent {
    data object Refresh : ConversationsEvent
    data object More : ConversationsEvent
}

/** `GET /conversations` (participant only, newest activity first), kept fresh from `/user/queue/messages`. */
class ConversationsViewModel(private val chat: ChatRepository) : BaseViewModel<ConversationsState, ConversationsEvent>() {
    override val initialState get() = ConversationsState()
    override val state: StateFlow<ConversationsState> = _state.asStateFlow()

    init {
        load(0)
        screenModelScope.launch {
            Comms.messages.collect { m ->
                val list = _state.value.list
                val c = list.items.firstOrNull { it.id == m.conversationId }
                if (c == null) { load(0); return@collect }
                val updated = c.copy(lastMessageAt = m.createdAt, lastMessagePreview = m.preview)
                _state.update { s ->
                    s.copy(
                        list = s.list.copy(items = listOf(updated) + s.list.items.filter { it.id != c.id }),
                        fresh = if (m.senderId != Session.user?.id) s.fresh + c.id else s.fresh
                    )
                }
            }
        }
    }

    override fun onEvent(event: ConversationsEvent) {
        when (event) {
            ConversationsEvent.Refresh -> load(0)
            ConversationsEvent.More -> if (!_state.value.list.loading && !_state.value.list.endReached) load(_state.value.list.nextPage)
        }
    }

    private fun load(page: Int) = screenModelScope.launch {
        _state.update { it.copy(list = it.list.startLoading()) }
        when (val r = chat.conversations(page)) {
            is RequestState.Success -> {
                r.data.items.forEach { Comms.remember(it) }
                _state.update { it.copy(list = it.list.loaded(r.data), fresh = if (page == 0) emptySet() else it.fresh) }
            }
            is RequestState.Error -> _state.update { it.copy(list = it.list.failed(r)) }
            else -> {}
        }
    }
}

class ConversationsScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<ConversationsViewModel>()
        val s by vm.state.collectAsState()
        val now = rememberNow(60_000)
        val me = Session.user?.id

        PageHeader(
            tr("Messages"),
            subtitle = tr("One chat per order, with the provider you accepted or the customer you work for."),
            trailing = {
                com.wadii.ui.IconButton(Icons.REFRESH, tr("Refresh conversations")) { vm.onEvent(ConversationsEvent.Refresh) }
            }
        )
        PagedList(
            paged = s.list,
            emptyIcon = Icons.CHAT,
            emptyTitle = tr("No conversations yet"),
            emptyHint = if (Session.role == Role.ADMIN) tr("Support opens order chats from the order page; they don't appear here.")
            else tr("A chat opens on an order as soon as an offer is accepted."),
            onRetry = { vm.onEvent(ConversationsEvent.Refresh) },
            onLoadMore = { vm.onEvent(ConversationsEvent.More) },
            containerClasses = "space-y-2",
            key = { it.id }
        ) { c ->
            val fresh = c.id in s.fresh
            Button(attrs = {
                classes(*classNames("w-full text-start bg-surface border border-default rounded-neu-base p-3 flex items-center gap-3 cursor-pointer transition-colors hover:bg-surface-secondary"))
                attr("type", "button")
                attr("aria-label", if (fresh) tr("Open chat for order #{0}, new messages", c.orderId) else tr("Open chat for order #{0}", c.orderId))
                onClick { navigator.push(ConversationScreen(c.id)) }
            }) {
                Avatar(initials = c.counterpartLabel(me).take(1), size = AvatarSize.LG)
                Div(attrs = { classes("flex-1", "min-w-0") }) {
                    Div(attrs = { classes("flex", "items-baseline", "justify-between", "gap-2") }) {
                        P(attrs = { classes("font-semibold", "text-heading", "truncate") }) { Text(tr("Order #{0}", c.orderId)) }
                        Span(attrs = { classes("text-xs", "text-body-subtle", "flex-shrink-0") }) { Text(timeAgo(c.lastMessageAt ?: c.createdAt, now)) }
                    }
                    Div(attrs = { classes("flex", "items-center", "gap-2") }) {
                        P(attrs = { classes(*classNames("text-sm truncate flex-1", if (fresh) "text-heading font-medium" else "text-body")) }) {
                            Text(c.lastMessagePreview?.takeIf { it.isNotBlank() }?.let { if (it == "Photo" || it == "Voice message") tr(it) else it } ?: tr("No messages yet"))
                        }
                        if (fresh) Span(attrs = {
                            classes("rounded-full", "bg-brand", "flex-shrink-0")
                            style { property("width", "10px"); property("height", "10px") }
                            attr("aria-hidden", "true")
                        })
                    }
                    P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(c.counterpartLabel(me)) }
                }
                Icon(Icons.CHEVRON_RIGHT, 16, "text-body-subtle")
            }
        }
    }
}
