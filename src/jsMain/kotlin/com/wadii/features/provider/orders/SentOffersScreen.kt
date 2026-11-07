package com.wadii.features.provider.orders

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.domain.provider.MyOffer
import com.wadii.domain.provider.ProviderOffersRepository
import com.wadii.features.money.components.ListRow
import com.wadii.features.money.components.PagedListEvent
import com.wadii.features.money.components.PagedListViewModel
import com.wadii.features.money.components.dateOrNull
import com.wadii.features.orders.detail.OrderDetailScreen
import com.wadii.ui.Icons
import com.wadii.ui.PageHeader
import com.wadii.ui.PagedList

/** `GET /responses/mine` for a provider: every offer they sent, newest first. */
class SentOffersViewModel(private val repo: ProviderOffersRepository) : PagedListViewModel<MyOffer, Nothing>() {
    init { start() }
    override suspend fun fetch(filter: Nothing?, page: Int) = repo.sent(page)
}

class SentOffersScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<SentOffersViewModel>()
        val s by vm.state.collectAsState()
        PageHeader(tr("Sent offers"), subtitle = tr("Every offer you've sent, and where each one stands."))
        PagedList(
            paged = s.items, emptyIcon = Icons.TAG,
            emptyTitle = tr("No offers sent yet"),
            emptyHint = tr("Open an invited order to send your first offer."),
            onRetry = { vm.onEvent(PagedListEvent.Refresh) }, onLoadMore = { vm.onEvent(PagedListEvent.LoadMore) },
            key = { it.id }
        ) { o ->
            ListRow(
                title = tr("Order #{0}", o.orderId),
                meta = listOf(dateOrNull(o.createdAt), o.branch?.name),
                pillLabel = o.status.label, pillTone = o.status.tone,
                amount = formatMoney(o.price, o.currency)
            ) { navigator.push(OrderDetailScreen(o.orderId)) }
        }
    }
}
