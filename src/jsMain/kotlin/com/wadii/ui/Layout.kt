package com.wadii.ui

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.i18n.AppLanguage
import com.wadii.core.i18n.I18n
import com.wadii.core.i18n.tr
import com.wadii.core.network.ApiConfig
import com.wadii.core.session.Permission
import com.wadii.core.session.PermissionManager
import com.wadii.core.session.Session
import com.wadii.features.account.profile.ProfileScreen
import com.wadii.features.account.profile.roleLabel
import com.wadii.features.admin.ads.AdminAdsScreen
import com.wadii.features.admin.audit.AuditLogScreen
import com.wadii.features.admin.catalog.AdminCatalogScreen
import com.wadii.features.admin.dashboard.AdminDashboardScreen
import com.wadii.features.admin.fraud.FraudFlagsScreen
import com.wadii.features.admin.users.AdminUsersScreen
import com.wadii.features.comms.Comms
import com.wadii.features.comms.chat.ConversationsScreen
import com.wadii.features.comms.notifications.NotificationsScreen
import com.wadii.features.marketplace.following.FollowingScreen
import com.wadii.features.marketplace.home.HomeScreen
import com.wadii.features.marketplace.offers.PromotionsScreen
import com.wadii.features.marketplace.offers.SavedOffersScreen
import com.wadii.features.marketplace.providers.ProvidersScreen
import com.wadii.features.money.admin.AdminDisputesScreen
import com.wadii.features.money.admin.AdminPaymentsScreen
import com.wadii.features.money.admin.AdminRefundsScreen
import com.wadii.features.money.disputes.MyDisputesScreen
import com.wadii.features.money.payments.MyPaymentsScreen
import com.wadii.features.orders.admin.AdminOrdersScreen
import com.wadii.features.orders.list.MyOrdersScreen
import com.wadii.features.provider.admin.AdminProvidersScreen
import com.wadii.features.provider.orders.ProviderOrdersScreen
import com.wadii.features.provider.policies.ProviderPoliciesScreen
import com.wadii.features.provider.profile.ProviderBusinessScreen
import com.wadii.features.provider.promotions.ProviderPromotionsScreen
import com.wadii.features.provider.workspace.ProviderHomeScreen
import com.wadii.state.AppState
import org.jetbrains.compose.web.attributes.InputType
import org.jetbrains.compose.web.dom.*

/** [label] and group titles are English keys (the bottom bar picks tabs by them); they are translated when drawn. */
private data class NavLink(val label: String, val icon: String, val screen: Screen, val badge: Int = 0)
private data class NavGroup(val title: String?, val links: List<NavLink>)

/**
 * The first screen after sign-in, by capability (never by comparing role strings in screens).
 * Providers land in their workspace, admins on the dashboard, customers on the home.
 */
fun startScreenFor(): Screen = when {
    PermissionManager.can(Permission.MANAGE_PROVIDER_PROFILE) -> ProviderHomeScreen()
    PermissionManager.can(Permission.VIEW_ADMIN_DASHBOARD) -> AdminDashboardScreen()
    else -> HomeScreen()
}

/**
 * Navigation built from permissions (core/session/Permissions.kt): a customer sees the marketplace and their
 * orders, a provider adds the workspace, each admin sees only what their admin roles allow.
 */
private fun navGroups(unreadMessages: Int, unreadNotifications: Int): List<NavGroup> {
    val can = PermissionManager.current
    val groups = mutableListOf<NavGroup>()
    val messages = NavLink("Messages", Icons.CHAT, ConversationsScreen(), unreadMessages)
    val notifications = NavLink("Notifications", Icons.BELL, NotificationsScreen(), unreadNotifications)

    if (Permission.MANAGE_PROVIDER_PROFILE in can) {
        groups += NavGroup("Workspace", listOf(
            NavLink("Overview", Icons.DASHBOARD, ProviderHomeScreen()),
            NavLink("Invited orders", Icons.INBOX, ProviderOrdersScreen()),
            NavLink("Sent offers", Icons.TAG, com.wadii.features.provider.orders.SentOffersScreen()),
            NavLink("Business profile", Icons.STORE, ProviderBusinessScreen()),
            NavLink("Policies", Icons.SHIELD_CHECK, ProviderPoliciesScreen()),
            NavLink("Promotions", Icons.PERCENT, ProviderPromotionsScreen())
        ))
    }
    if (Permission.VIEW_ADMIN_DASHBOARD in can) {
        groups += NavGroup("Overview", listOf(NavLink("Dashboard", Icons.DASHBOARD, AdminDashboardScreen())))
        val ops = buildList {
            if (Permission.VIEW_ALL_ORDERS in can) add(NavLink("Orders", Icons.PACKAGE, AdminOrdersScreen()))
            if (Permission.MANAGE_PROVIDERS in can) add(NavLink("Providers", Icons.STORE, AdminProvidersScreen()))
            if (Permission.MANAGE_USERS in can || Permission.MANAGE_ADMINS in can) add(NavLink("Users", Icons.USERS, AdminUsersScreen()))
        }
        if (ops.isNotEmpty()) groups += NavGroup("Operations", ops)
        val money = buildList {
            if (Permission.VIEW_PAYMENTS in can) add(NavLink("Payments", Icons.WALLET, AdminPaymentsScreen()))
            if (Permission.MANAGE_REFUNDS in can) add(NavLink("Refunds", Icons.UNDO, AdminRefundsScreen()))
            if (Permission.HANDLE_SUPPORT_DISPUTES in can || Permission.HANDLE_FINANCE_DISPUTES in can) add(NavLink("Disputes", Icons.SCALE, AdminDisputesScreen()))
        }
        if (money.isNotEmpty()) groups += NavGroup("Money and disputes", money)
        val content = buildList {
            if (Permission.MANAGE_CATALOG in can) add(NavLink("Catalog", Icons.LAYERS, AdminCatalogScreen()))
            if (Permission.MANAGE_ADS in can) add(NavLink("Advertisements", Icons.MEGAPHONE, AdminAdsScreen()))
        }
        if (content.isNotEmpty()) groups += NavGroup("Content", content)
        val oversight = buildList {
            if (Permission.VIEW_AUDIT_LOGS in can) add(NavLink("Audit log", Icons.HISTORY, AuditLogScreen()))
            if (Permission.REVIEW_FRAUD_FLAGS in can) add(NavLink("Fraud flags", Icons.FLAG, FraudFlagsScreen()))
        }
        if (oversight.isNotEmpty()) groups += NavGroup("Oversight", oversight)
        if (Permission.MODERATE_RATINGS in can) groups += NavGroup("Moderation", listOf(NavLink("Provider reviews", Icons.STAR, ProvidersScreen())))
        groups += NavGroup("Inbox", listOf(notifications))
    }
    if (Permission.PLACE_ORDERS in can) {
        // Providers keep the full customer toolset (they may order for their own car).
        groups += NavGroup(if (Permission.MANAGE_PROVIDER_PROFILE in can) "As a customer" else "Marketplace", listOf(
            NavLink("Home", Icons.HOME, HomeScreen()),
            NavLink("Providers", Icons.SEARCH, ProvidersScreen()),
            NavLink("Offers", Icons.TAG, PromotionsScreen()),
            NavLink("Saved offers", Icons.BOOKMARK, SavedOffersScreen()),
            NavLink("Following", Icons.HEART, FollowingScreen())
        ))
        groups += NavGroup("Activity", buildList {
            add(NavLink("My orders", Icons.PACKAGE, MyOrdersScreen()))
            if (Permission.VIEW_RECEIVED_OFFERS in can) add(NavLink("Offers received", Icons.TAG, com.wadii.features.orders.list.ReceivedOffersScreen()))
            add(NavLink("Payments", Icons.WALLET, MyPaymentsScreen()))
            add(NavLink("Disputes", Icons.SCALE, MyDisputesScreen()))
            add(messages)
            add(notifications)
        })
    }
    return groups
}

/**
 * App shell: a grouped sidebar on desktop, a top bar with search and inbox counters on every size,
 * and a bottom bar plus a drawer on phones.
 */
@Composable
fun Layout(content: @Composable () -> Unit) {
    val user = Session.user ?: return
    val navigator = LocalNavigator.currentOrThrow
    val darkMode = AppState.darkMode
    var menuOpen by remember { mutableStateOf(false) }

    // Counts arrive over STOMP; a refresh on navigation keeps them right if a push was missed.
    val unreadMessages = Comms.unreadMessages
    val unreadNotifications = Comms.unreadNotifications
    LaunchedEffect(navigator.lastItem.key) { Comms.refreshCounts() }

    val groups = navGroups(unreadMessages, unreadNotifications)
    val links = groups.flatMap { it.links }
    val profile = NavLink("Profile", Icons.USER, ProfileScreen())
    val canOrder = PermissionManager.can(Permission.PLACE_ORDERS)

    // Phone bottom bar: the four most used destinations; the rest lives in the drawer.
    val priority = listOf("Overview", "Dashboard", "Home", "Invited orders", "My orders", "Orders", "Providers", "Messages", "Disputes", "Notifications")
    val bottomTabs = priority.mapNotNull { label -> links.firstOrNull { it.label == label } }.distinctBy { it.label }.take(4)

    fun isActive(link: NavLink) =
        navigator.lastItem::class == link.screen::class && navigator.lastItem.key == link.screen.key

    fun go(link: NavLink) { navigator.replaceAll(link.screen); menuOpen = false }

    val initials = user.initials.ifBlank { "W" }
    val avatarUrl = ApiConfig.publicFile(user.image)
    val roleText = roleLabel(Session.role)

    Div(attrs = { classes("flex", "min-h-screen") }) {
        // ── Desktop sidebar ─────────────────────────────────────────────────────
        Aside(attrs = {
            classes("hidden", "md:flex", "flex-col", "w-64", "fixed", "inset-y-0", "start-0", "z-30", "space-sidebar")
            attr("aria-label", tr("Main navigation"))
        }) {
            Div(attrs = { classes("px-5", "h-16", "flex", "items-center", "border-b", "border-default") }) {
                Wordmark { navigator.replaceAll(links.first().screen) }
            }

            Nav(attrs = { classes("flex-1", "px-3", "pb-4", "overflow-y-auto") }) {
                groups.forEach { group ->
                    if (group.title != null) P(attrs = { classes("nav-group") }) { Text(tr(group.title)) }
                    Div(attrs = { classes("space-y-0.5") }) {
                        group.links.forEach { link -> SideNavItem(link, isActive(link)) { go(link) } }
                    }
                }
            }

            Div(attrs = { classes("px-3", "py-3", "border-t", "border-default", "space-y-0.5") }) {
                Button(attrs = {
                    classes(*classNames("nav-item", if (isActive(profile)) "active" else null))
                    attr("type", "button")
                    attr("aria-label", tr("Profile"))
                    if (isActive(profile)) attr("aria-current", "page")
                    onClick { go(profile) }
                }) {
                    Avatar(imageUrl = avatarUrl, initials = initials, size = AvatarSize.SM)
                    Div(attrs = { classes("min-w-0", "flex-1") }) {
                        P(attrs = { classes("text-sm", "font-semibold", "text-heading", "truncate", "leading-tight") }) { Text(user.fullName.ifBlank { user.email }) }
                        P(attrs = { classes("text-xs", "text-body-subtle", "leading-tight") }) { Text(roleText) }
                    }
                    Icon(Icons.CHEVRON_RIGHT, 16, "text-body-subtle")
                }
                Button(attrs = { classes("dark-toggle"); attr("type", "button"); onClick { AppState.toggleDarkMode() } }) {
                    Icon(if (darkMode) Icons.SUN else Icons.MOON, 18)
                    Span { Text(if (darkMode) tr("Light mode") else tr("Dark mode")) }
                }
                LanguageToggle()
                Button(attrs = { classes("dark-toggle", "text-fg-danger"); attr("type", "button"); onClick { Session.end() } }) {
                    Icon(Icons.LOGOUT, 18)
                    Span { Text(tr("Sign out")) }
                }
            }
        }

        // ── Main column ─────────────────────────────────────────────────────────
        Div(attrs = { classes("flex-1", "md:ms-64", "min-h-screen", "flex", "flex-col", "min-w-0") }) {
            // Top bar
            Header(attrs = {
                classes("sticky", "top-0", "z-30", "space-header", "h-16", "flex", "items-center", "gap-2", "px-4", "md:px-6")
            }) {
                // Phone: wordmark + menu
                Div(attrs = { classes("md:hidden", "flex", "items-center", "gap-1") }) {
                    IconButton(if (menuOpen) Icons.X else Icons.MENU, if (menuOpen) tr("Close menu") else tr("Open menu")) { menuOpen = !menuOpen }
                    Wordmark { navigator.replaceAll(links.first().screen) }
                }
                // Desktop: provider search (customers)
                Div(attrs = { classes("hidden", "md:block", "flex-1", "max-w-lg") }) {
                    if (canOrder) GlobalSearch(navigator)
                }
                Div(attrs = { classes("flex-1", "md:hidden") }) {}
                Div(attrs = { classes("flex", "items-center", "gap-1") }) {
                    if (canOrder) Div(attrs = { classes("md:hidden") }) {
                        IconButton(Icons.SEARCH, tr("Search providers")) { navigator.replaceAll(ProvidersScreen()) }
                    }
                    IconButton(if (darkMode) Icons.SUN else Icons.MOON, if (darkMode) tr("Switch to light mode") else tr("Switch to dark mode")) { AppState.toggleDarkMode() }
                    IconButton(Icons.LANGUAGES, otherLanguage().nativeName) { I18n.toggle() }
                    if (canOrder) {
                        IconButton(Icons.CHAT, tr("Messages"), badge = unreadMessages) { navigator.replaceAll(ConversationsScreen()) }
                    }
                    IconButton(Icons.BELL, tr("Notifications"), badge = unreadNotifications) { navigator.replaceAll(NotificationsScreen()) }
                    Button(attrs = {
                        classes("hidden", "md:inline-flex", "items-center", "gap-2", "ms-1", "ps-1", "pe-2", "py-1", "rounded-full", "border", "border-default", "hover:border-default-strong", "bg-surface", "transition-colors")
                        attr("type", "button")
                        attr("aria-label", tr("Open profile"))
                        onClick { go(profile) }
                    }) {
                        Avatar(imageUrl = avatarUrl, initials = initials, size = AvatarSize.Base)
                        Span(attrs = { classes("text-sm", "font-medium", "text-heading", "max-w-32", "truncate") }) { Text(user.firstName.ifBlank { tr("Me") }) }
                    }
                }
            }

            // Phone drawer
            if (menuOpen) {
                Div(attrs = {
                    classes("md:hidden", "fixed", "inset-0", "z-20", "bg-black/50")
                    onClick { menuOpen = false }
                }) {
                    Nav(attrs = {
                        classes("absolute", "start-0", "top-16", "bottom-0", "w-72", "space-sidebar", "px-3", "py-2", "overflow-y-auto", "shadow-neu-xl")
                        attr("aria-label", tr("Menu"))
                        onClick { it.stopPropagation() }
                    }) {
                        groups.forEach { group ->
                            if (group.title != null) P(attrs = { classes("nav-group") }) { Text(tr(group.title)) }
                            Div(attrs = { classes("space-y-0.5") }) {
                                group.links.forEach { link -> SideNavItem(link, isActive(link)) { go(link) } }
                            }
                        }
                        P(attrs = { classes("nav-group") }) { Text(tr("Account")) }
                        SideNavItem(profile, isActive(profile)) { go(profile) }
                        LanguageToggle()
                        Button(attrs = { classes("dark-toggle", "text-fg-danger"); attr("type", "button"); onClick { Session.end(); menuOpen = false } }) {
                            Icon(Icons.LOGOUT, 18)
                            Span { Text(tr("Sign out")) }
                        }
                    }
                }
            }

            // Content
            Main(attrs = { classes("flex-1", "pb-20", "md:pb-0") }) {
                key(navigator.lastItem.key) {
                    Div(attrs = { classes("max-w-6xl", "mx-auto", "p-4", "md:p-8", "page-enter") }) {
                        content()
                    }
                }
            }
            Footer(attrs = { classes("hidden", "md:block", "max-w-6xl", "w-full", "mx-auto", "px-8", "pb-6", "pt-2", "text-xs", "text-body-subtle") }) {
                Text(tr("WaDii: car work, priced by workshops near you"))
            }

            // Phone bottom bar
            Nav(attrs = {
                classes("md:hidden", "fixed", "bottom-0", "start-0", "end-0", "z-30", "space-bottomnav", "flex")
                attr("aria-label", tr("Primary"))
            }) {
                bottomTabs.forEach { tab ->
                    BottomTab(tab.label, tab.icon, isActive(tab), tab.badge) { go(tab) }
                }
                BottomTab("Profile", Icons.USER, isActive(profile), 0) { go(profile) }
            }
        }
    }
}

@Composable
private fun Wordmark(onClick: () -> Unit) {
    Button(attrs = {
        classes("wordmark", "bg-transparent", "border-0", "cursor-pointer", "p-0", "text-xl")
        attr("type", "button")
        attr("aria-label", tr("WaDii home"))
        onClick { onClick() }
    }) {
        Span(attrs = { classes("wordmark-plate") }) { Text("WA") }
        Span { Text("DII") }
    }
}

@Composable
private fun SideNavItem(link: NavLink, active: Boolean, onClick: () -> Unit) {
    Button(attrs = {
        classes(*classNames("nav-item", if (active) "active" else null))
        attr("type", "button")
        if (active) attr("aria-current", "page")
        onClick { onClick() }
    }) {
        Icon(link.icon, 18, "text-body-subtle")
        Span(attrs = { classes("flex-1", "truncate") }) { Text(tr(link.label)) }
        if (link.badge > 0) {
            Span(attrs = {
                classes("min-w-5", "h-5", "px-1.5", "rounded-full", "bg-brand", "text-on-brand", "text-xs", "font-bold", "inline-flex", "items-center", "justify-center", "tnum")
                attr("aria-label", tr("{0} unread", link.badge))
            }) { Text(if (link.badge > 99) "99+" else link.badge.toString()) }
        }
    }
}

@Composable
private fun BottomTab(label: String, icon: String, active: Boolean, badge: Int, onClick: () -> Unit) {
    Button(attrs = {
        classes(*classNames("bottom-tab", if (active) "active" else null))
        attr("type", "button")
        if (active) attr("aria-current", "page")
        onClick { onClick() }
    }) {
        Span(attrs = { classes("relative", "inline-flex") }) {
            Icon(icon, 22)
            if (badge > 0) Span(attrs = { classes("count-badge"); style { property("top", "-6px"); property("inset-inline-end", "-10px") } }) {
                Text(if (badge > 99) "99+" else badge.toString())
            }
        }
        Span { Text(tr(label)) }
    }
}

private fun otherLanguage(): AppLanguage = if (I18n.language == AppLanguage.AR) AppLanguage.EN else AppLanguage.AR

/** Switches between English and Arabic; the label is the other language, written in that language. */
@Composable
fun LanguageToggle() {
    Button(attrs = {
        classes("dark-toggle")
        attr("type", "button")
        attr("lang", otherLanguage().code)
        onClick { I18n.toggle() }
    }) {
        Icon(Icons.LANGUAGES, 18)
        Span { Text(otherLanguage().nativeName) }
    }
}

/** Top-bar search box: pressing Enter opens the providers list filtered by the query. */
@Composable
private fun GlobalSearch(navigator: Navigator) {
    var query by remember { mutableStateOf("") }
    Div(attrs = { classes("relative") }) {
        Span(attrs = { classes("absolute", "start-3", "top-1/2", "-translate-y-1/2", "text-body-subtle", "pointer-events-none", "inline-flex") }) { Icon(Icons.SEARCH, 16) }
        Input(type = InputType.Text, attrs = {
            classes("w-full", "ps-9", "pe-3", "h-10", "rounded-full", "border", "border-default-medium", "bg-surface-secondary", "text-sm", "text-heading",
                "placeholder:text-fg-disabled", "focus:outline-none", "focus:ring-2", "focus:ring-brand", "focus:border-brand", "focus:bg-surface")
            attr("placeholder", tr("Search providers"))
            attr("aria-label", tr("Search"))
            value(query)
            onInput { query = it.value }
            onKeyDown { e ->
                if (e.key == "Enter" && query.isNotBlank()) {
                    navigator.replaceAll(ProvidersScreen(initialQuery = query.trim()))
                    query = ""
                }
            }
        })
    }
}
