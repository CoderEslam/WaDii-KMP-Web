package com.wadii.features.customer.requests

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.domain.requests.RequestsRepository
import com.wadii.domain.shared.RequestStatus
import com.wadii.domain.shared.RequestSummary
import com.wadii.utils.RequestState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class RequestsState(
    /** null = all statuses. */
    val status: RequestStatus? = null,
    val requests: Paged<RequestSummary> = Paged()
)

sealed interface RequestsEvent {
    data object Refresh : RequestsEvent
    data object LoadMore : RequestsEvent
    /** The screen became visible again (back from a detail); re-read the first page. */
    data object Appeared : RequestsEvent
    data class Filter(val status: RequestStatus?) : RequestsEvent
}

class RequestsViewModel(private val repo: RequestsRepository) : BaseViewModel<RequestsState, RequestsEvent>() {
    override val initialState: RequestsState get() = RequestsState()
    override val state: StateFlow<RequestsState> = _state.asStateFlow()

    private var job: Job? = null

    init { load(reset = true) }

    override fun onEvent(event: RequestsEvent) {
        when (event) {
            RequestsEvent.Refresh -> load(reset = true)
            RequestsEvent.LoadMore -> load(reset = false)
            RequestsEvent.Appeared -> if (_state.value.requests.loadedOnce) load(reset = true)
            is RequestsEvent.Filter -> {
                if (event.status == _state.value.status) return
                updateState { it.copy(status = event.status, requests = Paged()) }
                load(reset = true)
            }
        }
    }

    private fun load(reset: Boolean) {
        val current = _state.value
        if (!reset && (current.requests.loading || current.requests.endReached)) return
        job?.cancel()
        job = screenModelScope.launch {
            val page = if (reset) 0 else current.requests.nextPage
            updateState { it.copy(requests = it.requests.startLoading()) }
            when (val r = repo.list(current.status, page)) {
                is RequestState.Success -> updateState { it.copy(requests = it.requests.loaded(r.data, reset = page == 0)) }
                is RequestState.Error -> updateState { it.copy(requests = it.requests.failed(r)) }
                else -> {}
            }
        }
    }
}
