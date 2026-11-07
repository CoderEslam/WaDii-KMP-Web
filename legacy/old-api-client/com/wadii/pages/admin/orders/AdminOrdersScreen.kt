package com.wadii.pages.admin.orders

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.model.screenModelScope
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.BaseViewModel
import com.wadii.domain.model.order.OrderModel
import com.wadii.domain.usecase.OrderUseCase
import com.wadii.screens.orders.OrderStage
import com.wadii.screens.orders.StageBadge
import com.wadii.screens.orders.acceptedResponse
import com.wadii.screens.orders.detail.OrderDetailScreen
import com.wadii.screens.orders.newestFirst
import com.wadii.screens.orders.stage
import com.wadii.ui.Alert
import com.wadii.ui.AlertVariant
import com.wadii.ui.Badge
import com.wadii.ui.BadgeVariant
import com.wadii.ui.Card
import com.wadii.ui.Chip
import com.wadii.ui.EmptyState
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.InputField
import com.wadii.ui.LoadingSkeletons
import com.wadii.ui.PageHeader
import com.wadii.ui.StatCard
import com.wadii.utils.formatPrice
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*

data class AdminOrdersState(
    val orders: List<OrderModel> = emptyList(),
    val isLoading: Boolean = false,
    val error: String? = null
)

sealed class AdminOrdersEvent {
    object Load : AdminOrdersEvent()
}

/** Admin oversight of every order on the platform (GET /orders/show-all). Read-only: admins never act on orders. */
class AdminOrdersViewModel(private val orderUseCase: OrderUseCase) : BaseViewModel<AdminOrdersState, AdminOrdersEvent>() {
    override val initialState: AdminOrdersState get() = AdminOrdersState()

    override val state: StateFlow<AdminOrdersState> = _state
        .onStart { load() }
        .stateIn(screenModelScope, SharingStarted.WhileSubscribed(5000), initialState)

    override fun onEvent(event: AdminOrdersEvent) {
        when (event) {
            AdminOrdersEvent.Load -> load()
        }
    }

    private fun load() = screenModelScope.launch {
        orderUseCase.showAll { r ->
            r.handelState(
                onLoading = { updateState { it.copy(isLoading = it.orders.isEmpty()) } },
                onSuccess = { data -> updateState { it.copy(orders = data.data ?: emptyList(), isLoading = false, error = null) } },
                onError = { e, _ -> updateState { it.copy(error = e, isLoading = false) } }
            )
        }
    }
}

private enum class OrderFilter(val label: String, val stages: Set<OrderStage>?) {
    All("All", null),
    Open("Open", setOf(OrderStage.Waiting, OrderStage.HasProposals)),
    Active("Deals in progress", setOf(OrderStage.Accepted, OrderStage.InProgress)),
    Done("Completed", setOf(OrderStage.Completed)),
    Cancelled("Cancelled", setOf(OrderStage.Cancelled))
}

class AdminOrdersScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = koinScreenModel<AdminOrdersViewModel>()
        val state by model.state.collectAsState()
        var filter by remember { mutableStateOf(OrderFilter.All) }
        var query by remember { mutableStateOf("") }

        Div(attrs = { classes("space-y-6") }) {
            PageHeader("Orders", subtitle = "Every request on the platform, who answered it and where it stands.")

            when {
                state.isLoading -> LoadingSkeletons(5, "h-24")
                state.error != null -> Alert(variant = AlertVariant.Danger, body = state.error!!)
                state.orders.isEmpty() -> EmptyState(Icons.PACKAGE, "No orders yet", "Orders appear here as soon as buyers post requests.")
                else -> {
                    val all = state.orders
                    val responses = all.sumOf { it.responses.size }
                    val deals = all.count { it.stage() == OrderStage.Accepted || it.stage() == OrderStage.InProgress || it.stage() == OrderStage.Completed }
                    val conversion = if (all.isEmpty()) 0 else (deals * 100) / all.size

                    Div(attrs = { classes("grid", "grid-cols-2", "lg:grid-cols-4", "gap-4", "stagger") }) {
                        StatCard("Orders", all.size.toString(), Icons.PACKAGE)
                        StatCard("Proposals sent", responses.toString(), Icons.RECEIPT, "bg-secondary-soft")
                        StatCard("Deals closed", deals.toString(), Icons.HANDSHAKE, "bg-success-soft")
                        StatCard("Conversion", "$conversion%", Icons.ACTIVITY, "bg-warning-soft")
                    }

                    Div(attrs = { classes("flex", "flex-col", "md:flex-row", "md:items-center", "gap-3") }) {
                        Div(attrs = { classes("flex", "flex-wrap", "gap-2", "flex-1") }) {
                            OrderFilter.entries.forEach { f ->
                                val n = if (f.stages == null) all.size else all.count { it.stage() in f.stages }
                                Chip(f.label, active = f == filter, count = n) { filter = f }
                            }
                        }
                        Div(attrs = { classes("md:w-72") }) {
                            InputField("", query, "Search by car, buyer or order number", leadingIcon = Icons.SEARCH) { query = it }
                        }
                    }

                    val stages = filter.stages
                    val visible = all.newestFirst().filter { o ->
                        (stages == null || o.stage() in stages) && run {
                            val q = query.trim()
                            q.isEmpty() || o.carModelYear.contains(q, true) || "#${o.id}".contains(q, true) ||
                                "${o.user.firstName} ${o.user.lastName}".contains(q, true) || o.user.email.contains(q, true)
                        }
                    }

                    if (visible.isEmpty()) {
                        EmptyState(Icons.SEARCH, "No orders match", "Try another filter or search term.")
                    } else {
                        Div(attrs = { classes("space-y-3", "stagger") }) {
                            visible.forEach { o -> AdminOrderRow(o) { navigator.push(OrderDetailScreen(o.id)) } }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AdminOrderRow(o: OrderModel, onOpen: () -> Unit) {
    val winner = o.acceptedResponse
    Div(attrs = { style { property("cursor", "pointer") }; onClick { onOpen() } }) {
        Card(classes = "p-4 md:p-5 hover:shadow-neu-md transition-all") {
            Div(attrs = { classes("flex", "flex-col", "md:flex-row", "md:items-center", "gap-3") }) {
                Div(attrs = { classes("flex-1", "min-w-0") }) {
                    Div(attrs = { classes("flex", "items-center", "gap-2", "flex-wrap") }) {
                        Span(attrs = { classes("font-display", "font-semibold", "text-heading", "tnum") }) { Text("#${o.id}") }
                        P(attrs = { classes("font-semibold", "text-heading", "truncate") }) { Text(o.carModelYear) }
                        StageBadge(o.stage())
                    }
                    P(attrs = { classes("text-sm", "text-body-subtle", "mt-1", "truncate") }) {
                        Text("${o.user.firstName} ${o.user.lastName}".trim().ifBlank { o.user.email } + " · " + o.date.take(10))
                    }
                    if (o.services.isNotEmpty()) {
                        Div(attrs = { classes("flex", "flex-wrap", "gap-1", "mt-2") }) {
                            o.services.take(4).forEach { s -> Badge(s.name, variant = BadgeVariant.Alternative, pill = true) }
                        }
                    }
                }
                Div(attrs = { classes("flex", "items-center", "gap-4", "md:text-right", "flex-shrink-0") }) {
                    Div {
                        P(attrs = { classes("text-xs", "text-body-subtle") }) { Text("Proposals") }
                        P(attrs = { classes("font-display", "font-semibold", "text-heading", "text-lg", "tnum") }) { Text(o.responses.size.toString()) }
                    }
                    if (winner != null) {
                        Div {
                            P(attrs = { classes("text-xs", "text-body-subtle") }) { Text("Won by") }
                            P(attrs = { classes("font-medium", "text-heading", "text-sm") }) { Text(winner.provider.name.ifBlank { "Seller" }) }
                            if (winner.totalPrice > 0) P(attrs = { classes("text-xs", "text-body-subtle", "tnum") }) { Text(formatPrice(winner.totalPrice)) }
                        }
                    }
                    Icon(Icons.CHEVRON_RIGHT, 18, "text-body-subtle")
                }
            }
        }
    }
}
