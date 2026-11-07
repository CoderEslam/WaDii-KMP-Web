package com.wadii.features.orders

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatDateTime
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.domain.shared.CashStatus
import com.wadii.domain.shared.OrderStatus
import com.wadii.features.customer.requests.RequestsScreen
import com.wadii.features.provider.inbox.ProviderInboxScreen
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.Page
import com.wadii.ui.PagedView
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Tabs
import com.wadii.ui.Tag
import com.wadii.ui.Ticket
import com.wadii.ui.TicketHead
import com.wadii.ui.TicketList
import com.wadii.ui.cls
import org.koin.core.parameter.parametersOf
import org.jetbrains.compose.web.dom.Div

/** Status filter tabs: value is the wire name ("" = all). Interruption states show under "All". */
private val filterStatuses = listOf(
    OrderStatus.ACCEPTED, OrderStatus.IN_PROGRESS, OrderStatus.PROVIDER_MARKED_COMPLETED, OrderStatus.COMPLETED,
    OrderStatus.DISPUTED, OrderStatus.CANCELED
)

/** Orders of either party (API_V1 §8). [asProvider] picks `?as=provider`. */
data class OrdersScreen(val asProvider: Boolean = false) : Screen {
    override val key: ScreenKey get() = "OrdersScreen-$asProvider"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<OrdersViewModel> { parametersOf(asProvider) }
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        Page(
            if (asProvider) tr("Orders") else tr("My orders"),
            subtitle = if (asProvider) tr("Jobs customers booked with you, newest first.") else tr("Services you booked, newest first.")
        ) {
            Tabs(
                listOf("" to tr("All")) + filterStatuses.map { it.name to it.label },
                state.status?.name ?: ""
            ) { v -> vm.onEvent(OrdersEvent.Filter(filterStatuses.firstOrNull { it.name == v })) }

            PagedView(state.orders, onRetry = { vm.onEvent(OrdersEvent.Refresh) }, onMore = { vm.onEvent(OrdersEvent.More) }, empty = {
                when {
                    state.status != null -> EmptyState(tr("No orders with this status"), tr("Try another tab to see the rest of your orders."), Icons.FILTER) {
                        SecondaryButton(tr("Show all orders")) { vm.onEvent(OrdersEvent.Filter(null)) }
                    }
                    asProvider -> EmptyState(tr("No orders yet"), tr("An order appears here when a customer accepts one of your offers. Answer requests in your inbox to get started."), Icons.WRENCH) {
                        SecondaryButton(tr("Open inbox"), icon = Icons.INBOX) { navigator.push(ProviderInboxScreen()) }
                    }
                    else -> EmptyState(tr("No orders yet"), tr("An order appears here when you accept a provider's offer on one of your requests."), Icons.PACKAGE) {
                        SecondaryButton(tr("See my requests"), icon = Icons.CLIPBOARD) { navigator.push(RequestsScreen()) }
                    }
                }
            }) { orders ->
                TicketList {
                    orders.forEach { o ->
                        val title = o.category?.name ?: tr("Order #{0}", o.id)
                        Ticket(o.status.tone, onClick = { navigator.push(OrderDetailScreen(o.id)) }, label = tr("Open order #{0}: {1}", o.id, title)) {
                            TicketHead(
                                title,
                                tag = { Tag(o.status.label, o.status.tone) },
                                meta = listOf(
                                    "#${o.id}",
                                    o.counterpartName,
                                    formatMoney(o.customerTotal),
                                    o.appointmentStart?.let { tr("Appointment {0}", formatDateTime(it)) }.orEmpty()
                                )
                            )
                            if (o.cashStatus != CashStatus.UNKNOWN) Div(attrs = { cls("row-tight") }) {
                                Tag(tr("Cash: {0}", o.cashStatus.label), o.cashStatus.tone)
                            }
                        }
                    }
                }
            }
        }
    }
}
