package com.wadii.features.money.disputes

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.domain.money.Dispute
import com.wadii.domain.money.DisputesRepository
import com.wadii.features.money.components.*
import com.wadii.ui.Icons
import com.wadii.ui.PageHeader
import com.wadii.ui.PagedList

/** `GET /disputes/mine`: disputes on the caller's orders (as customer, or as provider). */
class MyDisputesViewModel(private val repo: DisputesRepository) : PagedListViewModel<Dispute, Nothing>() {
    init { start() }
    override suspend fun fetch(filter: Nothing?, page: Int) = repo.mine(page)
}

@Composable
fun DisputeRow(d: Dispute, onClick: () -> Unit) {
    ListRow(
        title = tr("{0} dispute · {1}", d.type.label, d.reason),
        meta = listOf("#${d.id}", tr("Order #{0}", d.orderId), dateOrNull(d.createdAt), d.outcome?.label),
        pillLabel = d.status.label, pillTone = d.status.tone, onClick = onClick
    )
}

class MyDisputesScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<MyDisputesViewModel>()
        val s by vm.state.collectAsState()
        PageHeader(tr("Disputes"), subtitle = tr("Problems WaDii support is reviewing on your orders. Open a new one from the order page."))
        PagedList(
            paged = s.items, emptyIcon = Icons.SCALE, emptyTitle = tr("No disputes"),
            emptyHint = tr("If something goes wrong on an order and you can't solve it in the chat, open a dispute from the order."),
            onRetry = { vm.onEvent(PagedListEvent.Refresh) }, onLoadMore = { vm.onEvent(PagedListEvent.LoadMore) },
            key = { it.id }
        ) { d -> DisputeRow(d) { navigator.push(DisputeDetailScreen(d.id)) } }
    }
}
