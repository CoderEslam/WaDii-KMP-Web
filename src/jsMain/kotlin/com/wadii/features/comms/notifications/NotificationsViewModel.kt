package com.wadii.features.comms.notifications

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.i18n.tr
import com.wadii.domain.comms.CommsRepository
import com.wadii.domain.comms.Notification
import com.wadii.state.AppState
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class NotificationsState(
    val unreadOnly: Boolean = false,
    val notifications: Paged<Notification> = Paged(),
    val markingAll: Boolean = false
)

sealed interface NotificationsEvent {
    /** The screen (re)appeared: load, or refresh what is shown. */
    data object Appear : NotificationsEvent
    data object Retry : NotificationsEvent
    data object More : NotificationsEvent
    data class UnreadOnly(val value: Boolean) : NotificationsEvent
    /** A row was opened: mark it read (the screen navigates). */
    data class Opened(val notification: Notification) : NotificationsEvent
    data object MarkAllRead : NotificationsEvent
}

/** `GET /notifications` with read / read-all (API_V1 §12); keeps `AppState.unreadNotifications` fresh after reads. */
class NotificationsViewModel(private val repo: CommsRepository) : BaseViewModel<NotificationsState, NotificationsEvent>() {
    override val initialState: NotificationsState get() = NotificationsState()
    override val state: StateFlow<NotificationsState> = _state.asStateFlow()

    override fun onEvent(event: NotificationsEvent) {
        when (event) {
            NotificationsEvent.Appear, NotificationsEvent.Retry -> load(reset = true)
            NotificationsEvent.More -> load(reset = false)
            is NotificationsEvent.UnreadOnly -> { _state.value = _state.value.copy(unreadOnly = event.value, notifications = Paged()); load(reset = true) }
            is NotificationsEvent.Opened -> markRead(event.notification)
            NotificationsEvent.MarkAllRead -> markAllRead()
        }
    }

    private fun load(reset: Boolean) = screenModelScope.launch {
        val current = _state.value.notifications
        if (current.loading && !reset) return@launch
        val page = if (reset) 0 else current.nextPage
        _state.value = _state.value.copy(notifications = current.startLoading())
        val unreadOnly = _state.value.unreadOnly
        val r = repo.notifications(unreadOnly, page)
        if (_state.value.unreadOnly != unreadOnly) return@launch
        when (r) {
            is RequestState.Success -> _state.value = _state.value.copy(notifications = _state.value.notifications.loaded(r.data, reset))
            is RequestState.Error -> _state.value = _state.value.copy(notifications = _state.value.notifications.failed(r))
            else -> {}
        }
    }

    private fun markRead(n: Notification) {
        if (n.read) return
        screenModelScope.launch {
            if (repo.markRead(n.id) is RequestState.Success) {
                _state.value = _state.value.copy(notifications = _state.value.notifications.replace(n.copy(read = true)) { a, b -> a.id == b.id })
            }
            refreshCount()
        }
    }

    private fun markAllRead() = screenModelScope.launch {
        _state.value = _state.value.copy(markingAll = true)
        when (val r = repo.markAllRead()) {
            is RequestState.Success -> AppState.toast(tr("All marked read"))
            is RequestState.Error -> AppState.toast(r.message, isError = true)
            else -> {}
        }
        _state.value = _state.value.copy(markingAll = false, notifications = Paged())
        load(reset = true)
        refreshCount()
    }

    private suspend fun refreshCount() {
        (repo.unreadCount() as? RequestState.Success)?.let { AppState.unreadNotifications = it.data }
    }
}
