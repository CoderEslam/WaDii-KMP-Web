package com.wadii.features.money.payments

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatMoney
import com.wadii.core.i18n.trCount
import com.wadii.core.session.Session
import com.wadii.domain.money.Payment
import com.wadii.domain.money.PaymentsRepository
import com.wadii.features.money.components.*
import com.wadii.ui.Icons
import com.wadii.ui.PageHeader
import com.wadii.ui.PagedList

/** `GET /payments/mine`: a provider sees payments received, a customer their own. Newest first. */
class MyPaymentsViewModel(private val repo: PaymentsRepository) : PagedListViewModel<Payment, Nothing>() {
    init { start() }
    override suspend fun fetch(filter: Nothing?, page: Int) = repo.mine(page)
}

/** One payment row: "Order #12 · Vodafone Cash", amount, status. */
@Composable
fun PaymentRow(p: Payment, onClick: () -> Unit) {
    ListRow(
        title = tr("Order #{0} · {1}", p.orderId, p.method?.label ?: tr("No method yet")),
        meta = listOf(tr("Payment #{0}", p.id), dateOrNull(p.createdAt), if (p.proofs.isNotEmpty()) trCount(p.proofs.size, "{0} proof", "{0} proofs") else null),
        pillLabel = p.status.label, pillTone = p.status.tone, amount = formatMoney(p.amount, p.currency), onClick = onClick
    )
}

class MyPaymentsScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<MyPaymentsViewModel>()
        val s by vm.state.collectAsState()
        val provider = Session.providerId != null
        PageHeader(
            tr("Payments"),
            subtitle = if (provider) tr("Payments customers sent you. Confirm only what arrived in your account.") else tr("What you paid or still owe on your orders.")
        )
        PagedList(
            paged = s.items, emptyIcon = Icons.WALLET,
            emptyTitle = tr("No payments yet"),
            emptyHint = if (provider) tr("Payments appear here once a customer accepts your offer.") else tr("A payment request appears when you accept an offer."),
            onRetry = { vm.onEvent(PagedListEvent.Refresh) }, onLoadMore = { vm.onEvent(PagedListEvent.LoadMore) },
            key = { it.id }
        ) { p -> PaymentRow(p) { navigator.push(PaymentDetailScreen(p.id)) } }
    }
}
