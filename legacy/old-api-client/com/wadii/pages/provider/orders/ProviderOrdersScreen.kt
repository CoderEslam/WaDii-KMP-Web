package com.wadii.pages.provider.orders

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.domain.model.order.OrderModel
import com.wadii.pages.provider.respond.RespondToOrderScreen
import com.wadii.screens.orders.StageBadge
import com.wadii.screens.orders.isOpen
import com.wadii.screens.orders.isRepliedBy
import com.wadii.screens.orders.newestFirst
import com.wadii.screens.orders.stage
import com.wadii.state.AppState
import com.wadii.ui.Alert
import com.wadii.ui.AlertVariant
import com.wadii.ui.Badge
import com.wadii.ui.BadgeVariant
import com.wadii.ui.Card
import com.wadii.ui.Chip
import com.wadii.ui.EmptyState
import com.wadii.ui.Icon
import com.wadii.ui.Icons
import com.wadii.ui.InputField
import com.wadii.ui.LoadingSkeletons
import com.wadii.ui.PageHeader
import com.wadii.utils.formatPrice
import org.jetbrains.compose.web.dom.*

private enum class OrderFilter(val label: String) { NeedsReply("Needs reply"), Replied("Replied"), MyJobs("My jobs"), All("All") }

class ProviderOrdersScreen : Screen {
    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = koinScreenModel<ProviderOrdersViewModel>()
        val state by model.state.collectAsState()
        val providerId = AppState.user?.provider?.id

        var query by remember { mutableStateOf("") }
        var filter by remember { mutableStateOf(OrderFilter.NeedsReply) }

        Div(attrs = { classes("space-y-6") }) {
            PageHeader("Incoming orders", subtitle = "Requests that match your services. Reply fast to win the job.")

            when {
                state.isLoading -> LoadingSkeletons(4, "h-28")
                state.error != null -> Alert(variant = AlertVariant.Danger, body = state.error!!)
                state.orders.isEmpty() -> EmptyState(Icons.INBOX, "No requests yet", "Buyers' requests that match the services you offer will appear here.")
                else -> {
                    val replied: (OrderModel) -> Boolean = { o -> providerId != null && o.isRepliedBy(providerId) }
                    val all = state.orders.newestFirst()
                    fun matches(o: OrderModel, f: OrderFilter) = when (f) {
                        OrderFilter.All -> true
                        OrderFilter.NeedsReply -> !replied(o) && o.isOpen
                        OrderFilter.Replied -> replied(o)
                        OrderFilter.MyJobs -> providerId != null && o.acceptedProviderId == providerId
                    }

                    Div(attrs = { classes("flex", "flex-col", "md:flex-row", "md:items-center", "gap-3") }) {
                        Div(attrs = { classes("flex", "flex-wrap", "gap-2", "flex-1") }) {
                            OrderFilter.entries.forEach { f ->
                                Chip(f.label, active = f == filter, count = all.count { matches(it, f) }) { filter = f }
                            }
                        }
                        Div(attrs = { classes("md:w-72") }) {
                            InputField("", query, "Car, part or order number", leadingIcon = Icons.SEARCH) { query = it }
                        }
                    }

                    val visible = all
                        .filter { matches(it, filter) }
                        .filter { o ->
                            val q = query.trim()
                            q.isEmpty() || o.carModelYear.contains(q, true) || o.comment.contains(q, true) ||
                                "#${o.id}".contains(q, true) || o.spareParts.any { it.sparePartName.contains(q, true) }
                        }

                    if (visible.isEmpty()) {
                        EmptyState(
                            Icons.CHECK_CIRCLE,
                            if (filter == OrderFilter.NeedsReply && query.isBlank()) "Nothing waiting on you" else "No orders match",
                            if (filter == OrderFilter.NeedsReply && query.isBlank()) "You've answered every open request." else "Try a different search or tab."
                        )
                    } else {
                        Div(attrs = { classes("space-y-3", "stagger") }) {
                            visible.forEach { order ->
                                val mine = providerId?.let { id -> order.responses.firstOrNull { it.provider.id == id } }
                                Div(attrs = {
                                    style { property("cursor", "pointer") }
                                    onClick { navigator.push(RespondToOrderScreen(order.id)) }
                                }) {
                                    Card(classes = "p-5 hover:shadow-neu-md transition-all") {
                                        Div(attrs = { classes("flex", "items-start", "justify-between", "gap-3") }) {
                                            Div(attrs = { classes("min-w-0") }) {
                                                Div(attrs = { classes("flex", "items-center", "gap-2", "flex-wrap") }) {
                                                    Span(attrs = { classes("font-display", "font-semibold", "text-body-subtle", "tnum") }) { Text("#${order.id}") }
                                                    P(attrs = { classes("font-semibold", "text-heading", "text-base", "truncate") }) { Text(order.carModelYear) }
                                                }
                                                if (order.comment.isNotBlank()) P(attrs = { classes("text-sm", "text-body-subtle", "mt-1", "line-clamp-2") }) { Text(order.comment) }
                                                Div(attrs = { classes("flex", "flex-wrap", "gap-1", "mt-2") }) {
                                                    order.services.forEach { s -> Badge(s.name, variant = BadgeVariant.Brand, pill = true) }
                                                    if (order.spareParts.isNotEmpty()) Badge("${order.spareParts.size} part${if (order.spareParts.size > 1) "s" else ""} to price", variant = BadgeVariant.Alternative, pill = true, icon = Icons.COG)
                                                    if (order.providerId != null) Badge("Sent to you directly", variant = BadgeVariant.Success, pill = true, icon = Icons.ZAP)
                                                }
                                            }
                                            Div(attrs = { classes("text-right", "space-y-1.5", "flex-shrink-0") }) {
                                                when {
                                                    providerId != null && order.acceptedProviderId == providerId -> StageBadge(order.stage())
                                                    mine != null -> Badge("You replied", variant = BadgeVariant.Gray, pill = true, icon = Icons.CHECK)
                                                    order.isOpen -> Badge("Needs reply", variant = BadgeVariant.Warning, pill = true, icon = Icons.HOURGLASS)
                                                    else -> StageBadge(order.stage())
                                                }
                                                P(attrs = { classes("text-xs", "text-body-subtle", "inline-flex", "items-center", "gap-1") }) { Icon(Icons.CALENDAR, 12); Text("Needed by ${order.date.take(10)}") }
                                                if (mine != null && mine.totalPrice > 0) P(attrs = { classes("text-sm", "font-semibold", "text-heading", "tnum") }) { Text(formatPrice(mine.totalPrice)) }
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
