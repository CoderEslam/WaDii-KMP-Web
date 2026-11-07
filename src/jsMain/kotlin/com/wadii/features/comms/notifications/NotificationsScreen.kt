package com.wadii.features.comms.notifications

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.formatDateTime
import com.wadii.core.rememberNow
import com.wadii.core.timeAgo
import com.wadii.domain.comms.AppNotification
import com.wadii.domain.comms.ChatRepository
import com.wadii.domain.comms.NotificationsRepository
import com.wadii.features.comms.Comms
import com.wadii.state.AppState
import com.wadii.ui.Chip
import com.wadii.ui.GhostButton
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.PageHeader
import com.wadii.ui.PagedList
import com.wadii.ui.StatusPill
import com.wadii.ui.Tone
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
import org.koin.compose.koinInject

data class NotificationsState(
    val list: Paged<AppNotification> = Paged(),
    val unreadOnly: Boolean = false,
    val markingAll: Boolean = false
)

sealed interface NotificationsEvent {
    data object Refresh : NotificationsEvent
    data object More : NotificationsEvent
    data class UnreadOnly(val on: Boolean) : NotificationsEvent
    data class MarkRead(val id: Long) : NotificationsEvent
    data object MarkAllRead : NotificationsEvent
}

/** The caller's inbox (§19): paged, unread filter, mark one / all read; new items arrive over STOMP. */
class NotificationsViewModel(private val repo: NotificationsRepository) : BaseViewModel<NotificationsState, NotificationsEvent>() {
    override val initialState get() = NotificationsState()
    override val state: StateFlow<NotificationsState> = _state.asStateFlow()

    init {
        load(0)
        screenModelScope.launch {
            Comms.notifications.collect { n ->
                _state.update { s ->
                    if (s.list.items.any { it.id == n.id } || !s.list.loadedOnce) s
                    else s.copy(list = s.list.copy(items = listOf(n) + s.list.items, totalItems = s.list.totalItems + 1))
                }
            }
        }
    }

    override fun onEvent(event: NotificationsEvent) {
        when (event) {
            NotificationsEvent.Refresh -> load(0)
            NotificationsEvent.More -> if (!_state.value.list.loading && !_state.value.list.endReached) load(_state.value.list.nextPage)
            is NotificationsEvent.UnreadOnly -> {
                if (event.on == _state.value.unreadOnly) return
                _state.update { NotificationsState(unreadOnly = event.on) }
                load(0)
            }
            is NotificationsEvent.MarkRead -> markRead(event.id)
            NotificationsEvent.MarkAllRead -> markAll()
        }
    }

    private fun load(page: Int) = screenModelScope.launch {
        val unreadOnly = _state.value.unreadOnly
        _state.update { it.copy(list = it.list.startLoading()) }
        val r = repo.list(unreadOnly, page)
        if (_state.value.unreadOnly != unreadOnly) return@launch
        when (r) {
            is RequestState.Success -> _state.update { it.copy(list = it.list.loaded(r.data)) }
            is RequestState.Error -> _state.update { it.copy(list = it.list.failed(r)) }
            else -> {}
        }
    }

    private fun markRead(id: Long) = screenModelScope.launch {
        val n = _state.value.list.items.firstOrNull { it.id == id } ?: return@launch
        if (n.read) return@launch
        when (val r = repo.markRead(id)) {
            is RequestState.Success -> {
                _state.update { it.copy(list = it.list.replace(r.data) { a, b -> a.id == b.id }) }
                Comms.refreshCounts()
            }
            is RequestState.Error -> AppState.toast(r.message, isError = true)
            else -> {}
        }
    }

    private fun markAll() = screenModelScope.launch {
        if (_state.value.markingAll) return@launch
        _state.update { it.copy(markingAll = true) }
        when (val r = repo.markAllRead()) {
            is RequestState.Success -> {
                _state.update { it.copy(markingAll = false) }
                AppState.toast(if (r.data == 1) tr("1 notification marked as read") else tr("All caught up"))
                Comms.refreshCounts()
                load(0)
            }
            is RequestState.Error -> {
                _state.update { it.copy(markingAll = false) }
                AppState.toast(r.message, isError = true)
            }
            else -> {}
        }
    }
}

class NotificationsScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<NotificationsViewModel>()
        val s by vm.state.collectAsState()
        val chat = koinInject<ChatRepository>()
        val scope = rememberCoroutineScope()
        val now = rememberNow(60_000)

        DisposableEffect(Unit) {
            Comms.inboxVisible = true
            onDispose { Comms.inboxVisible = false }
        }

        val unread = Comms.unreadNotifications
        PageHeader(
            tr("Notifications"),
            subtitle = if (unread > 0) tr("{0} unread", unread) else tr("You're all caught up."),
            trailing = {
                if (unread > 0 || s.list.items.any { !it.read }) {
                    GhostButton(tr("Mark all as read"), icon = Icons.CHECK, loading = s.markingAll) { vm.onEvent(NotificationsEvent.MarkAllRead) }
                }
            }
        )
        Div(attrs = { classes("flex", "flex-wrap", "gap-2", "mb-4"); attr("role", "group"); attr("aria-label", tr("Filter")) }) {
            Chip(tr("All"), active = !s.unreadOnly) { vm.onEvent(NotificationsEvent.UnreadOnly(false)) }
            Chip(tr("Unread"), active = s.unreadOnly, count = unread.takeIf { it > 0 }) { vm.onEvent(NotificationsEvent.UnreadOnly(true)) }
        }
        PagedList(
            paged = s.list,
            emptyIcon = Icons.BELL,
            emptyTitle = if (s.unreadOnly) tr("No unread notifications") else tr("No notifications yet"),
            emptyHint = if (s.unreadOnly) tr("Everything here has been read.") else tr("Updates on your orders, offers, payments and disputes will show up here."),
            onRetry = { vm.onEvent(NotificationsEvent.Refresh) },
            onLoadMore = { vm.onEvent(NotificationsEvent.More) },
            containerClasses = "space-y-2",
            key = { it.id }
        ) { n ->
            NotificationRow(n, now,
                onOpen = {
                    if (!n.read) vm.onEvent(NotificationsEvent.MarkRead(n.id))
                    if (hasDestination(n)) scope.launch { openNotificationTarget(n, navigator, chat) }
                },
                onMarkRead = { vm.onEvent(NotificationsEvent.MarkRead(n.id)) })
        }
    }
}

@Composable
private fun NotificationRow(n: AppNotification, now: Double, onOpen: () -> Unit, onMarkRead: () -> Unit) {
    val linked = hasDestination(n)
    Div(attrs = {
        classes(*classNames("flex items-start gap-3 p-3 border rounded-neu-base", if (n.read) "bg-surface border-default" else "bg-brand-softer border-brand-subtle"))
    }) {
        Button(attrs = {
            classes(*classNames("flex-1 min-w-0 flex items-start gap-3 text-start bg-transparent border-0 p-0", if (linked || !n.read) "cursor-pointer" else "cursor-default"))
            attr("type", "button")
            attr("aria-label", buildString {
                append(n.title.ifBlank { n.type.label })
                if (!n.read) append(tr(", unread"))
                if (linked) append(tr(". Open"))
            })
            onClick { onOpen() }
        }) {
            Span(attrs = {
                classes(*classNames("flex items-center justify-center rounded-full flex-shrink-0", toneBg(n.type.tone)))
                style { property("width", "40px"); property("height", "40px") }
            }) { Icon(n.type.icon, 18) }
            Div(attrs = { classes("flex-1", "min-w-0") }) {
                Div(attrs = { classes("flex", "flex-wrap", "items-center", "gap-2") }) {
                    P(attrs = { classes(*classNames("text-heading truncate", if (n.read) "font-medium" else "font-semibold")) }) { Text(n.title.ifBlank { n.type.label }) }
                    StatusPill(n.type.label, n.type.tone)
                }
                if (n.body.isNotBlank()) P(attrs = { classes("text-sm", "text-body", "mt-0.5") }) { Text(n.body) }
                P(attrs = { classes("text-xs", "text-body-subtle", "mt-1") }) {
                    Span(attrs = { attr("title", formatDateTime(n.createdAt)) }) { Text(timeAgo(n.createdAt, now)) }
                    if (n.orderId != null) Text(tr(" · Order #{0}", n.orderId))
                }
            }
            if (linked) Icon(Icons.CHEVRON_RIGHT, 16, "text-body-subtle")
        }
        if (!n.read) {
            Button(attrs = {
                classes("icon-btn", "flex-shrink-0")
                attr("type", "button")
                attr("aria-label", tr("Mark as read"))
                attr("title", tr("Mark as read"))
                onClick { onMarkRead() }
            }) { Icon(Icons.CHECK, 18) }
        }
    }
}

private fun toneBg(tone: Tone): String = when (tone) {
    Tone.Success -> "bg-success-soft text-fg-success-strong"
    Tone.Danger -> "bg-danger-soft text-fg-danger-strong"
    Tone.Warning -> "bg-warning-soft text-fg-warning"
    Tone.Brand -> "bg-brand-softer text-fg-brand-strong"
    Tone.Info -> "bg-secondary-soft text-heading"
    Tone.Neutral -> "bg-surface-secondary text-body"
}
