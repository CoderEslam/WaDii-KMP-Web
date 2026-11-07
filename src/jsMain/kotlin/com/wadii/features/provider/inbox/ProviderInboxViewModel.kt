package com.wadii.features.provider.inbox

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.domain.provider.ProviderRequestSummary
import com.wadii.domain.provider.ProviderWorkRepository
import com.wadii.domain.provider.TargetStatus
import com.wadii.utils.RequestState
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** [tab] is a [TargetStatus] name or [ALL]. */
data class ProviderInboxState(
    val tab: String = ALL,
    val requests: Paged<ProviderRequestSummary> = Paged()
) {
    companion object { const val ALL = "ALL" }
}

sealed interface ProviderInboxEvent {
    data object Refresh : ProviderInboxEvent
    data object More : ProviderInboxEvent
    data class Tab(val tab: String) : ProviderInboxEvent
}

class ProviderInboxViewModel(private val repo: ProviderWorkRepository) : BaseViewModel<ProviderInboxState, ProviderInboxEvent>() {
    override val initialState: ProviderInboxState get() = ProviderInboxState()
    override val state: StateFlow<ProviderInboxState> = _state.asStateFlow()

    init { load(ProviderInboxState.ALL, reset = true) }

    override fun onEvent(event: ProviderInboxEvent) {
        when (event) {
            ProviderInboxEvent.Refresh -> load(_state.value.tab, reset = true)
            ProviderInboxEvent.More -> if (!_state.value.requests.loading) load(_state.value.tab, reset = false)
            is ProviderInboxEvent.Tab -> if (event.tab != _state.value.tab) load(event.tab, reset = true)
        }
    }

    private fun load(tab: String, reset: Boolean) = screenModelScope.launch {
        val current = _state.value.requests
        val page = if (reset) 0 else current.nextPage
        _state.value = _state.value.copy(tab = tab, requests = if (reset) Paged<ProviderRequestSummary>().startLoading() else current.startLoading())
        val status = TargetStatus.filters.firstOrNull { it.name == tab }
        val r = repo.requests(status, page)
        if (_state.value.tab != tab) return@launch // the user switched tabs meanwhile
        updateState { s ->
            when (r) {
                is RequestState.Success -> s.copy(requests = s.requests.loaded(r.data, reset = page == 0))
                is RequestState.Error -> s.copy(requests = s.requests.failed(r))
                else -> s
            }
        }
    }
}
