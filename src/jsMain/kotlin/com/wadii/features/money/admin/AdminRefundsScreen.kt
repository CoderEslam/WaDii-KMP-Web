package com.wadii.features.money.admin

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatMoney
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.domain.money.PaymentsRepository
import com.wadii.domain.money.Refund
import com.wadii.domain.money.RefundStatus
import com.wadii.features.money.components.*
import com.wadii.features.money.refunds.RefundDetailScreen
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.PageHeader
import com.wadii.ui.PagedList

/** `GET /admin/refunds?status=` (FINANCE_ADMIN). Decisions happen on the refund screen. */
class AdminRefundsViewModel(private val repo: PaymentsRepository) : PagedListViewModel<Refund, RefundStatus>() {
    init { start() }
    override suspend fun fetch(filter: RefundStatus?, page: Int) = repo.adminRefunds(filter, page)
}

class AdminRefundsScreen : Screen {
    @Composable
    override fun Content() {
        if (!PermissionManager.can(Permission.MANAGE_REFUNDS)) {
            EmptyState(Icons.LOCK, tr("Finance admins only"), tr("Refunds are handled by finance admins."))
            return
        }
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<AdminRefundsViewModel>()
        val s by vm.state.collectAsState()
        PageHeader(tr("Refunds"), subtitle = tr("Approve or reject requested refunds, and mark approved ones as sent once the money went back."))
        FilterChips(RefundStatus.filters, s.filter, { it.label }) { vm.onEvent(PagedListEvent.SetFilter(it)) }
        PagedList(
            paged = s.items, emptyIcon = Icons.UNDO, emptyTitle = tr("No refunds"),
            emptyHint = if (s.filter != null) tr("No refund has this status. Try another filter.") else tr("Refund requests and system refunds appear here."),
            onRetry = { vm.onEvent(PagedListEvent.Refresh) }, onLoadMore = { vm.onEvent(PagedListEvent.LoadMore) },
            key = { it.id }
        ) { r ->
            ListRow(
                title = tr("Order #{0} · {1}", r.orderId, r.source.label),
                meta = listOf(tr("Refund #{0}", r.id), dateOrNull(r.createdAt), r.reason.take(80)),
                pillLabel = r.status.label, pillTone = r.status.tone, amount = formatMoney(r.amount, r.currency)
            ) { navigator.push(RefundDetailScreen(r.id)) }
        }
    }
}
