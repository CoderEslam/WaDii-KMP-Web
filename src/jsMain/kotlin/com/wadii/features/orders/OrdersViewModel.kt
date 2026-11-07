package com.wadii.features.orders

import cafe.adriel.voyager.core.model.screenModelScope
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.domain.orders.OrdersRepository
import com.wadii.domain.shared.OrderStatus
import com.wadii.domain.shared.OrderSummary
import com.wadii.utils.RequestState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class OrdersState(
    /** null = every status. */
    val status: OrderStatus? = null,
    val orders: Paged<OrderSummary> = Paged()
)

sealed interface OrdersEvent {
    data object Refresh : OrdersEvent
    data object More : OrdersEvent
    data class Filter(val status: OrderStatus?) : OrdersEvent
}

/** `GET /orders?as=customer|provider&status=&page=` (API_V1 §8). */
class OrdersViewModel(private val asProvider: Boolean, private val repo: OrdersRepository) : BaseViewModel<OrdersState, OrdersEvent>() {
    override val initialState: OrdersState get() = OrdersState()
    override val state: StateFlow<OrdersState> = _state.asStateFlow()

    private var job: Job? = null

    init { load(0, null) }

    override fun onEvent(event: OrdersEvent) {
        when (event) {
            OrdersEvent.Refresh -> load(0, _state.value.status)
            OrdersEvent.More -> if (!_state.value.orders.loading && !_state.value.orders.endReached) load(_state.value.orders.nextPage, _state.value.status)
            is OrdersEvent.Filter -> {
                updateState { it.copy(status = event.status, orders = Paged()) }
                load(0, event.status)
            }
        }
    }

    private fun load(page: Int, status: OrderStatus?) {
        job?.cancel()
        job = screenModelScope.launch {
            updateState { it.copy(orders = it.orders.startLoading()) }
            when (val r = repo.list(asProvider, status, page)) {
                is RequestState.Success -> updateState { it.copy(orders = it.orders.loaded(r.data, reset = page == 0)) }
                is RequestState.Error -> updateState { it.copy(orders = it.orders.failed(r)) }
                else -> {}
            }
        }
    }
}
