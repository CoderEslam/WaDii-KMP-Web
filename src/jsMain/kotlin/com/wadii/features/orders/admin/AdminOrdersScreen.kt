package com.wadii.features.orders.admin

import com.wadii.core.i18n.tr
import androidx.compose.runtime.Composable
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.features.orders.list.OrdersListContent
import com.wadii.features.orders.list.OrdersListViewModel
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.PageHeader
import com.wadii.ui.Reveal
import org.koin.core.parameter.parametersOf

/** `GET /admin/orders` (SUPPORT_ADMIN): every order on the platform, filtered by status. */
class AdminOrdersScreen : Screen {
    override val key: ScreenKey = "AdminOrders"

    @Composable
    override fun Content() {
        Reveal {
            PageHeader(
                title = tr("All orders"),
                subtitle = tr("Read-only view of every order. Open one to see its offers, timeline and payments, or to cancel it with a reason.")
            )
        }
        if (!PermissionManager.can(Permission.VIEW_ALL_ORDERS)) {
            EmptyState(Icons.LOCK, tr("Only support admins can see all orders."), tr("Ask a super admin for the support role if you need this."))
            return
        }
        val vm = koinScreenModel<OrdersListViewModel> { parametersOf(true) }
        OrdersListContent(vm, emptyTitle = tr("No orders yet."), emptyHint = tr("Orders appear here as soon as customers place them."))
    }
}
