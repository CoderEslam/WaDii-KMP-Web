package com.wadii.features.money.components

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.network.Page
import com.wadii.utils.RequestState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PagedListState<T, F>(val filter: F? = null, val items: Paged<T> = Paged())

sealed interface PagedListEvent<out F> {
    data object Refresh : PagedListEvent<Nothing>
    data object LoadMore : PagedListEvent<Nothing>
    data class SetFilter<F>(val filter: F?) : PagedListEvent<F>
}

/** A paginated list with an optional status filter (`?status=&page=&size=`). */
abstract class PagedListViewModel<T, F> : BaseViewModel<PagedListState<T, F>, PagedListEvent<F>>() {
    // A getter: the base class reads it in its constructor. Lists start unfiltered.
    override val initialState get() = PagedListState<T, F>()
    override val state: StateFlow<PagedListState<T, F>> = _state.asStateFlow()
    private var job: Job? = null

    protected abstract suspend fun fetch(filter: F?, page: Int): RequestState<Page<T>>

    /** Call from the subclass `init` (after its own fields are set). */
    protected fun start() = load(reset = true)

    override fun onEvent(event: PagedListEvent<F>) {
        when (event) {
            PagedListEvent.Refresh -> load(reset = true)
            PagedListEvent.LoadMore -> if (!_state.value.items.loading && !_state.value.items.endReached) load(reset = false)
            is PagedListEvent.SetFilter -> {
                _state.update { it.copy(filter = event.filter, items = Paged()) }
                load(reset = true)
            }
        }
    }

    private fun load(reset: Boolean) {
        job?.cancel()
        job = screenModelScope.launch {
            val current = _state.value
            val base = if (reset) Paged<T>() else current.items
            _state.update { it.copy(items = base.startLoading()) }
            when (val r = fetch(current.filter, base.nextPage)) {
                is RequestState.Success -> _state.update { it.copy(items = it.items.loaded(r.data, reset)) }
                is RequestState.Error -> _state.update { it.copy(items = it.items.failed(r)) }
                else -> {}
            }
        }
    }
}
