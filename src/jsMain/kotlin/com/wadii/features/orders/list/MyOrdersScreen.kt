package com.wadii.features.orders.list

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.BaseViewModel
import com.wadii.core.Paged
import com.wadii.core.rememberNow
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.domain.orders.Order
import com.wadii.domain.orders.OrdersRepository
import com.wadii.features.orders.components.OrderRowCard
import com.wadii.features.orders.components.StatusFilter
import com.wadii.features.orders.components.StatusFilterChips
import com.wadii.features.orders.create.CreateOrderScreen
import com.wadii.features.orders.detail.OrderDetailScreen
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import org.koin.core.parameter.parametersOf

data class OrdersListState(val filter: StatusFilter = StatusFilter.all.first(), val orders: Paged<Order> = Paged())

sealed interface OrdersListEvent {
    data class SetFilter(val filter: StatusFilter) : OrdersListEvent
    data object LoadMore : OrdersListEvent
    data object Refresh : OrdersListEvent
}

/** `GET /orders/mine` (customer) or `GET /admin/orders` (SUPPORT_ADMIN, [admin] = true), paged with a status filter. */
class OrdersListViewModel(private val admin: Boolean, private val repo: OrdersRepository) : BaseViewModel<OrdersListState, OrdersListEvent>() {
    override val initialState get() = OrdersListState()
    override val state: StateFlow<OrdersListState> = _state.asStateFlow()
    private var job: Job? = null

    init { load(reset = true) }

    override fun onEvent(event: OrdersListEvent) {
        when (event) {
            is OrdersListEvent.SetFilter -> {
                if (event.filter == _state.value.filter) return
                _state.value = _state.value.copy(filter = event.filter, orders = Paged())
                load(reset = true)
            }
            OrdersListEvent.LoadMore -> if (!_state.value.orders.loading && !_state.value.orders.endReached) load(reset = false)
            OrdersListEvent.Refresh -> load(reset = true)
        }
    }

    private fun load(reset: Boolean) {
        job?.cancel()
        val s = _state.value
        val page = if (reset) 0 else s.orders.nextPage
        _state.value = s.copy(orders = s.orders.startLoading())
        job = screenModelScope.launch {
            val r = if (admin) repo.adminList(s.filter.statuses, page) else repo.mine(s.filter.statuses, page)
            val cur = _state.value
            _state.value = cur.copy(orders = when (r) {
                is RequestState.Success -> cur.orders.loaded(r.data, reset)
                is RequestState.Error -> cur.orders.failed(r)
                else -> cur.orders
            })
        }
    }
}

@Composable
internal fun OrdersListContent(vm: OrdersListViewModel, emptyTitle: String, emptyHint: String) {
    val navigator = LocalNavigator.currentOrThrow
    val state by vm.state.collectAsState()
    val now = rememberNow()
    StatusFilterChips(state.filter) { vm.onEvent(OrdersListEvent.SetFilter(it)) }
    PagedList(
        paged = state.orders,
        emptyIcon = Icons.PACKAGE,
        emptyTitle = if (state.filter.statuses.isEmpty()) emptyTitle else tr("No orders match the “{0}” filter.", tr(state.filter.label)),
        emptyHint = if (state.filter.statuses.isEmpty()) emptyHint else tr("Pick another filter to see the rest."),
        onRetry = { vm.onEvent(OrdersListEvent.Refresh) },
        onLoadMore = { vm.onEvent(OrdersListEvent.LoadMore) },
        key = { it.id }
    ) { order -> OrderRowCard(order, now) { navigator.push(OrderDetailScreen(order.id)) } }
}

/** The customer's own orders (USER and PROVIDER acting as customer). */
class MyOrdersScreen : Screen {
    override val key: ScreenKey = "MyOrders"

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<OrdersListViewModel> { parametersOf(false) }
        val canOrder = PermissionManager.can(Permission.PLACE_ORDERS)
        Reveal {
            PageHeader(
                title = tr("My orders"),
                subtitle = tr("Every repair you asked for, newest first. Open one to see offers, payments and progress."),
                actionLabel = if (canOrder) tr("New order") else null,
                actionIcon = Icons.PLUS,
                onAction = if (canOrder) ({ navigator.push(CreateOrderScreen()) }) else null
            )
        }
        OrdersListContent(
            vm,
            emptyTitle = tr("You haven't placed an order yet."),
            emptyHint = if (canOrder) tr("Describe your car and the work you need; nearby providers send you offers.") else tr("Orders you place appear here.")
        )
    }
}
