package com.wadii.features.orders.list

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.domain.orders.Offer
import com.wadii.domain.orders.OrdersRepository
import com.wadii.features.money.components.ListRow
import com.wadii.features.money.components.PagedListEvent
import com.wadii.features.money.components.PagedListViewModel
import com.wadii.features.money.components.dateOrNull
import com.wadii.features.orders.detail.OrderDetailScreen
import com.wadii.ui.Icons
import com.wadii.ui.PageHeader
import com.wadii.ui.PagedList

/**
 * `GET /responses/mine` for a customer: offers received across all their orders. The backend answers anyone with a
 * provider profile with the offers they sent instead, so this screen is only offered to plain customers.
 */
class ReceivedOffersViewModel(private val repo: OrdersRepository) : PagedListViewModel<Offer, Nothing>() {
    init { start() }
    override suspend fun fetch(filter: Nothing?, page: Int) = repo.receivedOffers(page)
}

class ReceivedOffersScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<ReceivedOffersViewModel>()
        val s by vm.state.collectAsState()
        PageHeader(tr("Offers received"), subtitle = tr("Offers from providers across all your orders."))
        PagedList(
            paged = s.items, emptyIcon = Icons.TAG,
            emptyTitle = tr("No offers yet"),
            emptyHint = tr("Offers appear here once providers respond to your orders."),
            onRetry = { vm.onEvent(PagedListEvent.Refresh) }, onLoadMore = { vm.onEvent(PagedListEvent.LoadMore) },
            key = { it.id }
        ) { o ->
            ListRow(
                title = o.provider.name,
                meta = listOf(o.orderId?.let { tr("Order #{0}", it) }, dateOrNull(o.createdAt)),
                pillLabel = o.status.label, pillTone = o.status.tone,
                amount = formatMoney(o.price, o.currency)
            ) { o.orderId?.let { navigator.push(OrderDetailScreen(it)) } }
        }
    }
}
