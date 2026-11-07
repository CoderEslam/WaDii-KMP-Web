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
import com.wadii.domain.money.Dispute
import com.wadii.domain.money.DisputeStatus
import com.wadii.domain.money.DisputesRepository
import com.wadii.features.money.components.*
import com.wadii.features.money.disputes.DisputeDetailScreen
import com.wadii.features.money.disputes.DisputeRow
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.PageHeader
import com.wadii.ui.PagedList

/** `GET /admin/disputes?status=` (SUPPORT or FINANCE). No filter = the open ones, oldest first (server default). */
class AdminDisputesViewModel(private val repo: DisputesRepository) : PagedListViewModel<Dispute, DisputeStatus>() {
    init { start() }
    override suspend fun fetch(filter: DisputeStatus?, page: Int) = repo.adminList(setOfNotNull(filter), page)
}

class AdminDisputesScreen : Screen {
    @Composable
    override fun Content() {
        val support = PermissionManager.can(Permission.HANDLE_SUPPORT_DISPUTES)
        val finance = PermissionManager.can(Permission.HANDLE_FINANCE_DISPUTES)
        if (!support && !finance) {
            EmptyState(Icons.LOCK, tr("Support and finance admins only"), tr("Disputes are handled by support and finance admins."))
            return
        }
        val navigator = LocalNavigator.currentOrThrow
        val vm = koinScreenModel<AdminDisputesViewModel>()
        val s by vm.state.collectAsState()
        PageHeader(
            tr("Disputes"),
            subtitle = when {
                support && finance -> tr("Payment and refund disputes are finance's; the rest are support's.")
                finance -> tr("You handle payment and refund disputes. Others are read-only for you.")
                else -> tr("You handle order, service, product and warranty disputes. Payment and refund disputes are read-only for you.")
            }
        )
        FilterChips(DisputeStatus.filters, s.filter, { it.label }, allLabel = tr("All open")) { vm.onEvent(PagedListEvent.SetFilter(it)) }
        PagedList(
            paged = s.items, emptyIcon = Icons.SCALE, emptyTitle = if (s.filter == null) tr("No open disputes") else tr("No disputes with this status"),
            emptyHint = tr("New disputes appear here oldest first, so the longest-waiting comes first."),
            onRetry = { vm.onEvent(PagedListEvent.Refresh) }, onLoadMore = { vm.onEvent(PagedListEvent.LoadMore) },
            key = { it.id }
        ) { d -> DisputeRow(d) { navigator.push(DisputeDetailScreen(d.id)) } }
    }
}
