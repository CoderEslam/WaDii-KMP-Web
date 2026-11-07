package com.wadii.features.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import cafe.adriel.voyager.core.screen.Screen
import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.core.session.AppMode
import com.wadii.core.session.Session
import com.wadii.features.account.profile.ProfileScreen
import com.wadii.features.admin.audit.AdminAuditScreen
import com.wadii.features.admin.catalog.AdminCategoriesScreen
import com.wadii.features.admin.config.AdminConfigScreen
import com.wadii.features.admin.content.AdminListingsScreen
import com.wadii.features.admin.content.AdminRatingsScreen
import com.wadii.features.admin.finance.AdminLedgerScreen
import com.wadii.features.admin.finance.AdminSubscriptionsScreen
import com.wadii.features.admin.operations.AdminOrdersScreen
import com.wadii.features.admin.operations.AdminRequestsScreen
import com.wadii.features.admin.overview.AdminOverviewScreen
import com.wadii.features.admin.providers.AdminApplicationsScreen
import com.wadii.features.admin.providers.AdminProvidersScreen
import com.wadii.features.admin.trust.AdminDisputesScreen
import com.wadii.features.admin.trust.AdminFraudScreen
import com.wadii.features.admin.trust.AdminWarrantyClaimsScreen
import com.wadii.features.admin.users.AdminAccountsScreen
import com.wadii.features.admin.users.AdminUsersScreen
import com.wadii.features.comms.chat.ConversationsScreen
import com.wadii.features.comms.notifications.NotificationsScreen
import com.wadii.features.customer.requests.CreateRequestScreen
import com.wadii.features.customer.requests.RequestsScreen
import com.wadii.features.customer.vehicles.VehiclesScreen
import com.wadii.features.disputes.DisputesScreen
import com.wadii.features.orders.OrdersScreen
import com.wadii.features.provider.application.ProviderApplicationScreen
import com.wadii.features.provider.branches.ProviderBranchesScreen
import com.wadii.features.provider.business.ProviderBusinessScreen
import com.wadii.features.provider.dashboard.ProviderDashboardScreen
import com.wadii.features.provider.finance.ProviderFinanceScreen
import com.wadii.features.provider.inbox.ProviderInboxScreen
import com.wadii.features.provider.offers.ProviderOffersScreen
import com.wadii.features.seller.MarketScreen
import com.wadii.features.seller.MyListingsScreen
import com.wadii.features.seller.SellerAccountScreen
import com.wadii.features.warranty.WarrantiesScreen
import com.wadii.state.AppState
import com.wadii.ui.Icons

/**
 * A top-level destination of a mode. Selecting it replaces the navigation stack with [screen]; detail screens
 * are pushed on top. [tab] puts it in the phone bottom bar (max 4; the 5th slot is "More").
 */
class NavItem(
    val key: String,
    val label: String,
    val icon: String,
    val tab: Boolean = false,
    val group: String? = null,
    val badge: () -> Int = { 0 },
    val screen: () -> Screen
)

/** Which top-level destination is selected (for aria-current); set by the shell when navigating. */
object ShellState {
    var currentKey by mutableStateOf<String?>(null)
}

/** The destinations of [mode]. Admin items are filtered by the admin's sub-roles. */
@Composable
fun destinationsFor(mode: AppMode): List<NavItem> {
    val unreadMessages = { AppState.unreadMessages }
    val unreadNotifications = { AppState.unreadNotifications }
    val common = listOf(
        NavItem("messages", tr("Messages"), Icons.CHAT, badge = unreadMessages) { ConversationsScreen() },
        NavItem("notifications", tr("Notifications"), Icons.BELL, badge = unreadNotifications) { NotificationsScreen() },
        NavItem("profile", tr("Account"), Icons.USER) { ProfileScreen() }
    )
    return when (mode) {
        AppMode.CUSTOMER -> buildList {
            add(NavItem("requests", tr("Requests"), Icons.CLIPBOARD, tab = true) { RequestsScreen() })
            add(NavItem("new-request", tr("New request"), Icons.PLUS, tab = true) { CreateRequestScreen() })
            add(NavItem("orders", tr("Orders"), Icons.WRENCH, tab = true) { OrdersScreen(asProvider = false) })
            add(NavItem("vehicles", tr("My vehicles"), Icons.CAR) { VehiclesScreen() })
            add(NavItem("warranty", tr("Warranty"), Icons.SHIELD_CHECK) { WarrantiesScreen(asProvider = false) })
            add(NavItem("disputes", tr("Disputes"), Icons.SCALE) { DisputesScreen() })
            add(NavItem("messages", tr("Messages"), Icons.CHAT, tab = true, badge = unreadMessages) { ConversationsScreen() })
            addAll(common.drop(1))
            if (Session.user?.canOperateAsProvider != true) add(NavItem("apply", tr("Offer your services"), Icons.STORE) { ProviderApplicationScreen() })
        }
        AppMode.PROVIDER -> buildList {
            add(NavItem("p-dashboard", tr("Dashboard"), Icons.DASHBOARD, tab = true) { ProviderDashboardScreen() })
            add(NavItem("p-inbox", tr("Request inbox"), Icons.INBOX, tab = true) { ProviderInboxScreen() })
            add(NavItem("p-orders", tr("Orders"), Icons.WRENCH, tab = true) { OrdersScreen(asProvider = true) })
            add(NavItem("p-offers", tr("My offers"), Icons.TAG) { ProviderOffersScreen() })
            add(NavItem("p-warranty", tr("Warranty claims"), Icons.SHIELD_CHECK) { WarrantiesScreen(asProvider = true) })
            add(NavItem("p-business", tr("Business profile"), Icons.STORE, group = tr("Workshop")) { ProviderBusinessScreen() })
            add(NavItem("p-branches", tr("Branches and hours"), Icons.MAP_PIN, group = tr("Workshop")) { ProviderBranchesScreen() })
            add(NavItem("p-finance", tr("Subscription and dues"), Icons.RECEIPT, group = tr("Workshop")) { ProviderFinanceScreen() })
            add(NavItem("p-application", tr("Application"), Icons.BADGE_CHECK, group = tr("Workshop")) { ProviderApplicationScreen() })
            add(NavItem("disputes", tr("Disputes"), Icons.SCALE) { DisputesScreen() })
            add(NavItem("messages", tr("Messages"), Icons.CHAT, tab = true, badge = unreadMessages) { ConversationsScreen() })
            addAll(common.drop(1))
        }
        AppMode.SELLER -> buildList {
            add(NavItem("market", tr("Browse used items"), Icons.SEARCH, tab = true) { MarketScreen() })
            add(NavItem("my-listings", tr("My listings"), Icons.TAG, tab = true) { MyListingsScreen() })
            add(NavItem("seller-account", tr("Limits and fees"), Icons.RECEIPT, tab = true) { SellerAccountScreen() })
            add(NavItem("disputes", tr("Disputes"), Icons.SCALE) { DisputesScreen() })
            add(NavItem("messages", tr("Messages"), Icons.CHAT, tab = true, badge = unreadMessages) { ConversationsScreen() })
            addAll(common.drop(1))
        }
        AppMode.ADMIN -> buildList {
            val support = Session.hasAdminRole(AdminRole.SUPPORT_ADMIN)
            val finance = Session.hasAdminRole(AdminRole.FINANCE_ADMIN)
            val content = Session.hasAdminRole(AdminRole.CONTENT_ADMIN)
            val superAdmin = Session.hasAdminRole(AdminRole.SUPER_ADMIN)
            val ops = tr("Operations"); val trust = tr("Trust"); val money = tr("Finance"); val setup = tr("Setup")
            add(NavItem("a-overview", tr("Overview"), Icons.BAR_CHART, tab = true) { AdminOverviewScreen() })
            if (support) add(NavItem("a-applications", tr("Applications"), Icons.BADGE_CHECK, tab = true, group = ops) { AdminApplicationsScreen() })
            if (support) add(NavItem("a-providers", tr("Providers"), Icons.STORE, group = ops) { AdminProvidersScreen() })
            if (support) add(NavItem("a-users", tr("Users"), Icons.USERS, group = ops) { AdminUsersScreen() })
            if (support) add(NavItem("a-requests", tr("Requests"), Icons.CLIPBOARD, group = ops) { AdminRequestsScreen() })
            if (support) add(NavItem("a-orders", tr("Orders"), Icons.WRENCH, tab = true, group = ops) { AdminOrdersScreen() })
            if (support || finance) add(NavItem("a-disputes", tr("Disputes"), Icons.SCALE, tab = !support, group = trust) { AdminDisputesScreen() })
            if (support) add(NavItem("a-claims", tr("Warranty claims"), Icons.SHIELD_CHECK, group = trust) { AdminWarrantyClaimsScreen() })
            if (support) add(NavItem("a-fraud", tr("Fraud flags"), Icons.FLAG, group = trust) { AdminFraudScreen() })
            if (content) add(NavItem("a-listings", tr("Listing moderation"), Icons.TAG, tab = !support, group = trust) { AdminListingsScreen() })
            if (content) add(NavItem("a-ratings", tr("Ratings"), Icons.STAR, group = trust) { AdminRatingsScreen() })
            if (finance) add(NavItem("a-ledger", tr("Ledger"), Icons.RECEIPT, tab = !support, group = money) { AdminLedgerScreen() })
            if (finance) add(NavItem("a-subscriptions", tr("Subscriptions"), Icons.WALLET, group = money) { AdminSubscriptionsScreen() })
            if (superAdmin || finance) add(NavItem("a-config", tr("Configuration"), Icons.COG, group = setup) { AdminConfigScreen() })
            if (superAdmin) add(NavItem("a-categories", tr("Categories"), Icons.LAYERS, group = setup) { AdminCategoriesScreen() })
            if (superAdmin) add(NavItem("a-admins", tr("Admin accounts"), Icons.KEY, group = setup) { AdminAccountsScreen() })
            if (superAdmin) add(NavItem("a-audit", tr("Audit log"), Icons.HISTORY, group = setup) { AdminAuditScreen() })
            addAll(common.drop(1))
        }
    }
}

/** The first screen of [mode]. */
fun homeKeyFor(mode: AppMode): String = when (mode) {
    AppMode.CUSTOMER -> "requests"
    AppMode.PROVIDER -> "p-dashboard"
    AppMode.SELLER -> "market"
    AppMode.ADMIN -> "a-overview"
}

fun homeScreenFor(mode: AppMode): Screen = when (mode) {
    AppMode.CUSTOMER -> RequestsScreen()
    AppMode.PROVIDER -> ProviderDashboardScreen()
    AppMode.SELLER -> MarketScreen()
    AppMode.ADMIN -> AdminOverviewScreen()
}
