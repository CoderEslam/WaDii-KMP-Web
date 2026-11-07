package com.wadii.features.money.admin

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.domain.money.Payment
import com.wadii.domain.money.PaymentStatus
import com.wadii.domain.money.PaymentsRepository
import com.wadii.features.money.components.*
import com.wadii.features.money.payments.PaymentDetailScreen
import com.wadii.features.money.payments.PaymentRow
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.PageHeader
import com.wadii.ui.PagedList

/** `GET /admin/payments?status=` (FINANCE_ADMIN). */
class AdminPaymentsViewModel(private val repo: PaymentsRepository) : PagedListViewModel<Payment, PaymentStatus>() {
    init { start() }
    override suspend fun fetch(filter: PaymentStatus?, page: Int) = repo.adminPayments(filter, page)
}

class AdminPaymentsScreen : Screen {
    @Composable
    override fun Content() {
        if (!PermissionManager.can(Permission.VIEW_PAYMENTS)) {
            EmptyState(Icons.LOCK, tr("Finance admins only"), tr("Payments are visible to finance admins."))
            return
        }
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<AdminPaymentsViewModel>()
        val s by vm.state.collectAsState()
        PageHeader(tr("Payments"), subtitle = tr("Every payment on the platform. Payments are confirmed by the provider, or by a dispute decision."))
        FilterChips(PaymentStatus.filters, s.filter, { it.label }) { vm.onEvent(PagedListEvent.SetFilter(it)) }
        PagedList(
            paged = s.items, emptyIcon = Icons.WALLET, emptyTitle = tr("No payments"),
            emptyHint = if (s.filter != null) tr("No payment has this status. Try another filter.") else tr("Payments appear once customers accept offers."),
            onRetry = { vm.onEvent(PagedListEvent.Refresh) }, onLoadMore = { vm.onEvent(PagedListEvent.LoadMore) },
            key = { it.id }
        ) { p -> PaymentRow(p) { navigator.push(PaymentDetailScreen(p.id)) } }
    }
}
