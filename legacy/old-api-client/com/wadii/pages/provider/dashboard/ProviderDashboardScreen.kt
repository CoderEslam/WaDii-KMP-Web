package com.wadii.pages.provider.dashboard

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.data.api.to1dp
import com.wadii.pages.provider.offers.ProviderOffersScreen
import com.wadii.pages.provider.orders.ProviderOrdersScreen
import com.wadii.pages.provider.respond.RespondToOrderScreen
import com.wadii.pages.shared.profile.EditProfileScreen
import com.wadii.screens.orders.OrderStage
import com.wadii.screens.orders.StageBadge
import com.wadii.screens.orders.isOpen
import com.wadii.screens.orders.isRepliedBy
import com.wadii.screens.orders.newestFirst
import com.wadii.screens.orders.stage
import com.wadii.ui.Alert
import com.wadii.ui.AlertVariant
import com.wadii.ui.Avatar
import com.wadii.ui.AvatarSize
import com.wadii.ui.Badge
import com.wadii.ui.BadgeVariant
import com.wadii.ui.Card
import com.wadii.ui.EmptyState
import com.wadii.ui.GhostButton
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.LoadingSkeletons
import com.wadii.ui.PageHeader
import com.wadii.ui.SectionTitle
import com.wadii.ui.StatCard
import com.wadii.ui.Toggle
import com.wadii.utils.Constants
import com.wadii.utils.isExpired
import org.jetbrains.compose.web.dom.*

class ProviderDashboardScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = koinScreenModel<ProviderDashboardViewModel>()
        val state by model.state.collectAsState()

        Div(attrs = { classes("space-y-8") }) {
            val provider = state.provider
            PageHeader(
                provider?.name?.ifBlank { null } ?: "Seller dashboard",
                subtitle = "Leads waiting on you, jobs you won and how your shop looks to buyers.",
                trailing = { GhostButton("Edit shop", icon = Icons.PENCIL) { navigator.push(EditProfileScreen()) } }
            )

            when {
                state.isLoading -> LoadingSkeletons(4, "h-28")
                state.error != null -> Alert(variant = AlertVariant.Danger, body = state.error!!)
                else -> {
                    val orders = state.orders.newestFirst()
                    // "Needs reply" = open orders this seller hasn't answered yet, i.e. leads waiting on them.
                    val pending = orders.filter { o -> o.isOpen && (provider == null || !o.isRepliedBy(provider.id)) }
                    val won = orders.count { o -> provider != null && o.acceptedProviderId == provider.id }
                    val active = orders.count { o -> provider != null && o.acceptedProviderId == provider.id && (o.stage() == OrderStage.Accepted || o.stage() == OrderStage.InProgress) }

                    provider?.let { p ->
                        if (!p.active) {
                            Alert(
                                variant = AlertVariant.Danger,
                                heading = "Your shop is suspended",
                                body = "An admin paused your shop, so you won't receive new orders. Contact support to get reactivated."
                            )
                        } else if (!p.acceptingOrders) {
                            Alert(variant = AlertVariant.Warning, heading = "You're not taking new orders", body = "Switch availability back on below when you're ready.")
                        }
                    }

                    Div(attrs = { classes("grid", "grid-cols-2", "lg:grid-cols-4", "gap-4", "stagger") }) {
                        StatCard("Awaiting your reply", "${pending.size}", Icons.INBOX, "bg-warning-soft") { navigator.replaceAll(ProviderOrdersScreen()) }
                        StatCard("Jobs in progress", "$active", Icons.WRENCH, "bg-secondary-soft") { navigator.replaceAll(ProviderOrdersScreen()) }
                        StatCard("Jobs won", "$won", Icons.TROPHY, "bg-success-soft")
                        // New sellers have no ratings yet: say so instead of showing a discouraging 0.0.
                        StatCard("Rating", if ((provider?.rate ?: 0.0) > 0.0) provider!!.rate.to1dp() else "New", Icons.STAR)
                    }

                    provider?.let { p ->
                        Card(classes = "p-5") {
                            Div(attrs = { classes("flex", "items-center", "justify-between", "gap-4") }) {
                                Div(attrs = { classes("flex", "items-start", "gap-3") }) {
                                    Icon(Icons.POWER, 20, if (p.acceptingOrders && p.active) "text-fg-success mt-0.5" else "text-body-subtle mt-0.5")
                                    Div {
                                        P(attrs = { classes("font-semibold", "text-heading") }) { Text("Accepting new orders") }
                                        P(attrs = { classes("text-sm", "text-body-subtle") }) {
                                            Text(if (p.acceptingOrders) "Matching buyer requests reach you." else "Paused. Buyers can't send you new requests.")
                                        }
                                    }
                                }
                                Toggle(
                                    id = "accepting-orders", checked = p.acceptingOrders,
                                    onCheckedChange = { model.onEvent(ProviderDashboardEvent.SetAccepting(it)) },
                                    disabled = state.savingAvailability || !p.active
                                )
                            }
                        }
                    }

                    // ── Leads first: these are the orders that make money ───────
                    Div {
                        SectionTitle(if (pending.isEmpty()) "Needs your reply" else "Needs your reply (${pending.size})", Icons.INBOX) {
                            GhostButton("All incoming", icon = Icons.ARROW_RIGHT) { navigator.replaceAll(ProviderOrdersScreen()) }
                        }
                        if (pending.isEmpty()) {
                            EmptyState(Icons.CHECK_CIRCLE, "You're all caught up", "New buyer requests that match your services will show up here.")
                        } else {
                            Div(attrs = { classes("space-y-3", "stagger") }) {
                                pending.take(5).forEach { order ->
                                    Div(attrs = { style { property("cursor", "pointer") }; onClick { navigator.push(RespondToOrderScreen(order.id)) } }) {
                                        Card(classes = "p-4 hover:shadow-neu-md transition-all") {
                                            Div(attrs = { classes("flex", "items-center", "justify-between", "gap-3") }) {
                                                Div(attrs = { classes("min-w-0") }) {
                                                    P(attrs = { classes("font-semibold", "text-heading", "truncate") }) { Text(order.carModelYear) }
                                                    P(attrs = { classes("text-sm", "text-body-subtle", "truncate") }) {
                                                        Text(order.services.joinToString(" · ") { it.name }.ifBlank { order.comment.take(60) })
                                                    }
                                                }
                                                Div(attrs = { classes("flex", "items-center", "gap-3", "flex-shrink-0") }) {
                                                    Span(attrs = { classes("text-xs", "text-body-subtle", "hidden", "sm:inline") }) { Text("Needed by ${order.date.take(10)}") }
                                                    Badge("Reply", variant = BadgeVariant.Warning, pill = true, icon = Icons.ARROW_RIGHT)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    // ── Shop snapshot ───────────────────────────────────────────
                    Div(attrs = { classes("grid", "grid-cols-1", "lg:grid-cols-2", "gap-4") }) {
                        Card(classes = "p-5") {
                            SectionTitle("Services you cover", Icons.LAYERS) {
                                GhostButton("Edit", icon = Icons.PENCIL) { navigator.push(EditProfileScreen()) }
                            }
                            val svcs = provider?.services.orEmpty()
                            if (svcs.isEmpty()) {
                                P(attrs = { classes("text-sm", "text-body-subtle") }) { Text("Add the services you offer so matching requests reach you.") }
                            } else {
                                Div(attrs = { classes("flex", "flex-wrap", "gap-1.5") }) { svcs.forEach { s -> Badge(s.name, variant = BadgeVariant.Brand, pill = true) } }
                            }
                            val live = provider?.offers.orEmpty().count { !isExpired(it.endDate) }
                            Div(attrs = { classes("flex", "items-center", "justify-between", "mt-4", "pt-3", "border-t", "border-default", "text-sm") }) {
                                Span(attrs = { classes("text-body-subtle", "inline-flex", "items-center", "gap-1.5") }) { Icon(Icons.TAG, 14); Text(if (live == 1) "1 live deal" else "$live live deals") }
                                GhostButton("Manage deals", icon = Icons.ARROW_RIGHT) { navigator.replaceAll(ProviderOffersScreen()) }
                            }
                        }
                        Card(classes = "p-5") {
                            SectionTitle("Followers", Icons.USERS)
                            if (state.followers.isEmpty()) {
                                P(attrs = { classes("text-sm", "text-body-subtle") }) { Text("Buyers who follow you see your deals first. None yet.") }
                            } else {
                                Div(attrs = { classes("space-y-2") }) {
                                    state.followers.take(6).forEach { f ->
                                        Div(attrs = { classes("flex", "items-center", "gap-3") }) {
                                            Avatar(
                                                imageUrl = f.user.image?.takeIf { it.isNotBlank() }?.let { "${Constants.BASE_URL_USER_IMAGES}/$it" },
                                                initials = f.user.firstName.take(1).uppercase(), size = AvatarSize.SM
                                            )
                                            Span(attrs = { classes("text-sm", "text-heading") }) { Text("${f.user.firstName} ${f.user.lastName}".trim()) }
                                        }
                                    }
                                    if (state.followers.size > 6) P(attrs = { classes("text-xs", "text-body-subtle") }) { Text("and ${state.followers.size - 6} more") }
                                }
                            }
                        }
                    }

                    // ── Recent activity ─────────────────────────────────────────
                    val recent = orders.filter { o -> provider != null && o.isRepliedBy(provider.id) }.take(5)
                    if (recent.isNotEmpty()) {
                        Div {
                            SectionTitle("Your recent proposals", Icons.RECEIPT)
                            Div(attrs = { classes("space-y-2", "stagger") }) {
                                recent.forEach { order ->
                                    Div(attrs = { style { property("cursor", "pointer") }; onClick { navigator.push(RespondToOrderScreen(order.id)) } }) {
                                        Card(classes = "p-4 hover:shadow-neu-md transition-all") {
                                            Div(attrs = { classes("flex", "items-center", "justify-between", "gap-3") }) {
                                                Div(attrs = { classes("min-w-0") }) {
                                                    P(attrs = { classes("font-medium", "text-heading", "truncate") }) { Text("#${order.id} · ${order.carModelYear}") }
                                                    P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(order.date.take(10)) }
                                                }
                                                when {
                                                    provider != null && order.acceptedProviderId == provider.id -> StageBadge(order.stage())
                                                    order.isOpen -> Badge("Waiting for buyer", variant = BadgeVariant.Gray, pill = true, icon = Icons.HOURGLASS)
                                                    else -> StageBadge(order.stage())
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
