package com.wadii.pages.admin.dashboard

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinNavigatorScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.pages.admin.ads.AdsScreen
import com.wadii.pages.admin.orders.AdminOrdersScreen
import com.wadii.pages.admin.provider.AllProvidersScreen
import com.wadii.pages.admin.provider.ProviderRequestsScreen
import com.wadii.pages.admin.users.UsersScreen
import com.wadii.screens.orders.OrderStage
import com.wadii.screens.orders.stage
import com.wadii.ui.*
import com.wadii.utils.formatPrice
import org.jetbrains.compose.web.dom.*
import kotlin.math.roundToInt

/**
 * The admin's overview of everything that happens on the platform (APP_GUIDE §4): a live 3D pulse of
 * system events, what needs attention, the order flow over time and by stage, marketplace health,
 * accounts, demand, sellers, ratings, ads and the latest events.
 */
class AdminDashboardScreen : Screen {

    @Composable
    override fun Content() {
        val navigator = LocalNavigator.currentOrThrow
        val model = navigator.koinNavigatorScreenModel<AdminDashboardScreenModel>()
        val state by model.state.collectAsState()
        val firstLoad = state.isLoading && state.orders.isEmpty() && state.users.isEmpty() && state.notifications.isEmpty()

        Div(attrs = { classes("space-y-8") }) {
            PageHeader(
                "Admin dashboard",
                subtitle = "Everything happening on WaDii: orders, sellers, customers, ratings and ads.",
                trailing = {
                    SecondaryButton(if (state.isLoading) "Refreshing" else "Refresh", loading = state.isLoading, icon = Icons.REFRESH) {
                        model.onEvent(AdminDashboardEvent.Refresh)
                    }
                }
            )

            if (state.failed.isNotEmpty() && !state.isLoading) {
                Alert(
                    variant = AlertVariant.Warning,
                    heading = "Some data couldn't be loaded",
                    body = "Missing: ${state.failed.sorted().joinToString(", ")}. The related charts show what did load. Refresh to try again."
                )
            }

            if (firstLoad) {
                Div(attrs = { classes("skeleton", "rounded-[22px]", "h-72") })
                LoadingSkeletons(3, "h-40")
            } else {
                key(state.generation) {
                    PulseDeck(state)
                    Attention(state, navigator)
                    FlowSection(state, navigator)
                    HealthAndAccounts(state, navigator)
                    DemandSection(state)
                    AdsAndActivity(state, navigator)
                    Applications(state, navigator)
                }
            }
        }
    }
}

// ── 1. System pulse: the one bold moment ───────────────────────────────────────────────────────
@Composable
private fun PulseDeck(state: AdminState) {
    val pulse = remember(state) { AdminAnalytics.pulse(state, 14) }
    val days = remember { AdminAnalytics.lastDays(14) }
    val total = pulse.sum()
    val busiest = pulse.indices.maxByOrNull { pulse[it] } ?: 0

    Section(attrs = { classes("deck"); attr("aria-labelledby", "pulse-title") }) {
        Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-5", "items-stretch") }) {
            Reveal(classes = "md:col-span-2 p-6 md:p-8 flex flex-col justify-between gap-6 relative z-10", stagger = 0.1) {
                Div {
                    Div(attrs = { classes("flex", "items-center", "gap-2", "text-sm", "muted") }) {
                        Span(attrs = { classes("live-dot") })
                        Span(attrs = { id("pulse-title") }) { Text("System pulse, last 14 days") }
                    }
                    P(attrs = { classes("font-display", "font-bold", "leading-none", "mt-3", "deck-num", "tnum"); style { property("font-size", "clamp(56px, 9vw, 88px)") } }) {
                        CountUp(total)
                    }
                    P(attrs = { classes("text-base", "mt-1") }) { Text("orders, proposals, decisions and approvals") }
                }
                Div(attrs = { classes("grid", "grid-cols-2", "gap-4") }) {
                    DeckFigure("Today", pulse.lastOrNull() ?: 0, "events")
                    DeckFigure("Busiest day", pulse.getOrElse(busiest) { 0 }, AdminAnalytics.shortDay(days[busiest]))
                    DeckFigureText("Work closed", formatPrice(AdminAnalytics.closedValue(state)))
                    DeckFigureText("Average rating", if (state.rates.isEmpty()) "No ratings" else "${(AdminAnalytics.averageRating(state) * 10).roundToInt() / 10.0} of 5")
                }
            }
            Div(attrs = { classes("md:col-span-3", "relative", "h-56", "md:h-auto", "md:min-h-[320px]") }) {
                ActivityTerrain(pulse, "absolute inset-0")
                P(attrs = { classes("absolute", "bottom-3", "left-4", "md:left-0", "text-xs", "muted") }) {
                    Text("Each column is one day. Today is yellow.")
                }
            }
        }
    }
}

@Composable
private fun DeckFigure(label: String, value: Int, unit: String) {
    Div {
        P(attrs = { classes("text-xs", "muted") }) { Text(label) }
        P(attrs = { classes("font-display", "text-2xl", "font-bold", "tnum", "leading-tight") }) {
            CountUp(value)
            Span(attrs = { classes("text-sm", "font-normal", "muted", "ml-1.5") }) { Text(unit) }
        }
    }
}

@Composable
private fun DeckFigureText(label: String, value: String) {
    Div {
        P(attrs = { classes("text-xs", "muted") }) { Text(label) }
        P(attrs = { classes("font-display", "text-2xl", "font-bold", "tnum", "leading-tight") }) { Text(value) }
    }
}

// ── 2. What needs the admin now ────────────────────────────────────────────────────────────────
@Composable
private fun Attention(state: AdminState, navigator: Navigator) {
    val open = state.orders.count { it.stage() == OrderStage.Waiting || it.stage() == OrderStage.HasProposals }
    val waitingStart = state.orders.count { it.stage() == OrderStage.Accepted }
    val suspended = state.providers.count { !it.active }
    Section {
        SectionTitle("Needs attention", Icons.ALERT)
        Reveal(classes = "grid grid-cols-2 lg:grid-cols-4 gap-4") {
            StatCard("Seller applications", state.requests.size.toString(), Icons.CLIPBOARD, if (state.requests.isNotEmpty()) "bg-warning-soft" else "bg-success-soft") { navigator.replaceAll(ProviderRequestsScreen()) }
            StatCard("Open orders", open.toString(), Icons.PACKAGE) { navigator.replaceAll(AdminOrdersScreen()) }
            StatCard("Accepted, not started", waitingStart.toString(), Icons.HOURGLASS, "bg-secondary-soft") { navigator.replaceAll(AdminOrdersScreen()) }
            StatCard("Suspended sellers", suspended.toString(), Icons.POWER, if (suspended > 0) "bg-danger-soft" else "bg-success-soft") { navigator.replaceAll(AllProvidersScreen()) }
        }
    }
}

// ── 3. Order flow over time and by stage ───────────────────────────────────────────────────────
@Composable
private fun FlowSection(state: AdminState, navigator: Navigator) {
    val trend = remember(state) { AdminAnalytics.trend(state, 30) }
    val stages = remember(state) { AdminAnalytics.orderStages(state) }
    Reveal(classes = "grid grid-cols-1 lg:grid-cols-3 gap-6", onScroll = true) {
        Div(attrs = { classes("lg:col-span-2") }) {
            SectionTitle("Order flow, last 30 days", Icons.ACTIVITY)
            Card(classes = "p-5") {
                if (trend.total == 0) {
                    EmptyState(Icons.ACTIVITY, "No activity in the last 30 days", "New orders, proposals and completed jobs will be charted here.")
                } else {
                    TrendChart(
                        days = trend.days,
                        dayLabels = trend.days.map { AdminAnalytics.shortDay(it) },
                        series = listOf(
                            ChartSeries("New orders", ChartColor.C1, trend.newOrders),
                            ChartSeries("Proposals sent", ChartColor.C2, trend.proposals),
                            ChartSeries("Proposals accepted", ChartColor.C3, trend.accepted),
                            ChartSeries("Jobs completed", ChartColor.C4, trend.completed)
                        ),
                        caption = "Daily order flow for the last 30 days"
                    )
                }
            }
        }
        Div {
            SectionTitle("Orders by stage", Icons.PACKAGE) {
                GhostButton("All orders", icon = Icons.ARROW_RIGHT) { navigator.replaceAll(AdminOrdersScreen()) }
            }
            Card(classes = "p-5") {
                if (state.orders.isEmpty()) {
                    EmptyState(Icons.PACKAGE, "No orders yet", "Orders appear here once customers ask for quotes.")
                } else {
                    // Stage colours follow the fixed slot order; cancelled sits in the neutral track colour.
                    val colors = listOf(ChartColor.C1, ChartColor.C2, ChartColor.C3, ChartColor.C4, ChartColor.C5, "var(--surface-quaternary)")
                    DonutChart(
                        slices = stages.mapIndexed { i, s -> ChartSlice(s.label, s.count, colors[i]) },
                        centerLabel = "orders",
                        caption = "Orders by stage"
                    )
                }
            }
        }
    }
}

// ── 4. Marketplace health and accounts ─────────────────────────────────────────────────────────
@Composable
private fun HealthAndAccounts(state: AdminState, navigator: Navigator) {
    val health = remember(state) { AdminAnalytics.health(state) }
    val (customers, sellers, admins) = remember(state) { AdminAnalytics.roles(state) }
    val cities = remember(state) { AdminAnalytics.topCities(state) }
    Reveal(classes = "grid grid-cols-1 lg:grid-cols-2 gap-6", onScroll = true) {
        Div {
            SectionTitle("Marketplace health", Icons.CHECK_CIRCLE)
            Card(classes = "p-5 space-y-5") {
                RateMeter("Orders that got a proposal", health.coverage, health.coverageDetail, ChartColor.C1)
                RateMeter("Proposals turned into deals", health.acceptance, health.acceptanceDetail, ChartColor.C3)
                RateMeter("Accepted jobs completed", health.completion, health.completionDetail, ChartColor.C4)
                RateMeter("Orders cancelled", health.cancellation, health.cancellationDetail, ChartColor.C5)
                Div(attrs = { classes("grid", "grid-cols-2", "gap-4", "pt-4", "border-t", "border-default") }) {
                    MiniFigure("Average quote", formatPrice(AdminAnalytics.averageQuote(state)))
                    MiniFigure("Proposals per order", if (state.orders.isEmpty()) "0" else "${((state.responses.size * 10.0 / state.orders.size).roundToInt()) / 10.0}")
                }
            }
        }
        Div {
            SectionTitle("Accounts", Icons.USERS) {
                GhostButton("Users", icon = Icons.ARROW_RIGHT) { navigator.replaceAll(UsersScreen()) }
            }
            Card(classes = "p-5") {
                P(attrs = { classes("font-display", "text-4xl", "font-bold", "text-heading", "tnum", "leading-none") }) { CountUp(state.users.size) }
                P(attrs = { classes("text-sm", "text-body-subtle", "mt-1", "mb-4") }) {
                    Text("accounts · ${state.providers.size} seller profiles · ${state.services.size} service categories")
                }
                SegmentBar(
                    listOf(
                        ChartSlice("Customers", customers, ChartColor.C1),
                        ChartSlice("Sellers", sellers, ChartColor.C2),
                        ChartSlice("Admins", admins, ChartColor.C4)
                    ),
                    caption = "Accounts by role"
                )
                H3(attrs = { classes("text-sm", "font-semibold", "text-heading", "mt-6", "mb-3") }) { Text("Where customers are") }
                BarList(
                    cities.map { ChartBar(it.label, it.value, it.value.toInt().toString()) },
                    color = ChartColor.C1,
                    caption = "Accounts per city",
                    emptyText = "No cities on accounts yet."
                )
            }
        }
    }
}

@Composable
private fun MiniFigure(label: String, value: String) {
    Div {
        P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(label) }
        P(attrs = { classes("font-display", "text-xl", "font-bold", "text-heading", "tnum") }) { Text(value) }
    }
}

// ── 5. Demand, sellers, ratings ────────────────────────────────────────────────────────────────
@Composable
private fun DemandSection(state: AdminState) {
    val services = remember(state) { AdminAnalytics.topServices(state) }
    val sellers = remember(state) { AdminAnalytics.topSellers(state) }
    val spread = remember(state) { AdminAnalytics.ratingSpread(state) }
    Reveal(classes = "grid grid-cols-1 md:grid-cols-2 xl:grid-cols-3 gap-6", onScroll = true) {
        Div {
            SectionTitle("Most requested services", Icons.WRENCH)
            Card(classes = "p-5") {
                BarList(services.map { ChartBar(it.label, it.value, "${it.value.toInt()} orders") }, ChartColor.C1, "Orders per service", "No orders with services yet.")
            }
        }
        Div {
            SectionTitle("Top sellers", Icons.STORE)
            Card(classes = "p-5") {
                BarList(sellers.map { ChartBar(it.label, it.value, "${it.value.toInt()} won", it.note) }, ChartColor.C3, "Deals won per seller", "No accepted proposals yet.")
            }
        }
        Div {
            SectionTitle("Ratings", Icons.STAR)
            Card(classes = "p-5") {
                if (state.rates.isEmpty()) {
                    P(attrs = { classes("text-sm", "text-body-subtle", "py-6", "text-center") }) { Text("Customers rate sellers after a completed job. None yet.") }
                } else {
                    Div(attrs = { classes("flex", "items-baseline", "gap-2", "mb-4") }) {
                        Span(attrs = { classes("font-display", "text-4xl", "font-bold", "text-heading", "tnum", "leading-none") }) {
                            CountUp(AdminAnalytics.averageRating(state), decimals = 1)
                        }
                        Span(attrs = { classes("text-sm", "text-body-subtle") }) { Text("average from ${state.rates.size} ratings") }
                    }
                    ColumnChart(
                        spread.mapIndexed { i, n -> ChartBar("${i + 1} star", n.toDouble(), n.toString()) },
                        color = ChartColor.C2,
                        caption = "Ratings by stars"
                    )
                }
            }
        }
    }
}

// ── 6. Ads and the live event feed ─────────────────────────────────────────────────────────────
@Composable
private fun AdsAndActivity(state: AdminState, navigator: Navigator) {
    val ads = remember(state) { AdminAnalytics.adPerformance(state) }
    val (impressions, clicks) = remember(state) { AdminAnalytics.adTotals(state) }
    val feed = remember(state) { AdminAnalytics.recentActivity(state) }
    Reveal(classes = "grid grid-cols-1 lg:grid-cols-5 gap-6", onScroll = true) {
        Div(attrs = { classes("lg:col-span-2") }) {
            SectionTitle("Ad performance", Icons.MEGAPHONE) {
                GhostButton("Ads", icon = Icons.ARROW_RIGHT) { navigator.replaceAll(AdsScreen()) }
            }
            Card(classes = "p-5") {
                Div(attrs = { classes("grid", "grid-cols-3", "gap-3", "mb-5") }) {
                    MiniFigure("Impressions", impressions.toString())
                    MiniFigure("Clicks", clicks.toString())
                    MiniFigure("Click rate", if (impressions == 0) "0%" else "${((clicks * 1000.0 / impressions).roundToInt()) / 10.0}%")
                }
                BarList(
                    ads.map { ChartBar(it.title, it.impressions.toDouble(), "${it.impressions} seen", "${it.clicks} clicks · ${it.status.lowercase()}") },
                    ChartColor.C2,
                    "Impressions per ad",
                    "No ads yet."
                )
            }
        }
        Div(attrs = { classes("lg:col-span-3") }) {
            SectionTitle("Latest activity", Icons.BELL)
            Card(classes = "p-2") {
                if (feed.isEmpty()) {
                    EmptyState(Icons.BELL, "Nothing has happened yet", "Orders, proposals and approvals are logged here as they happen.")
                } else {
                    Ul(attrs = { classes("divide-y", "divide-default") }) {
                        feed.forEach { n ->
                            Li(attrs = { classes("flex", "items-start", "gap-3", "px-3", "py-3") }) {
                                Span(attrs = { classes("inline-flex", "items-center", "justify-center", "rounded-neu-default", "bg-surface-secondary", "text-body", "flex-shrink-0"); style { property("width", "34px"); property("height", "34px") } }) {
                                    Icon(activityIcon(n.type), 16)
                                }
                                Div(attrs = { classes("min-w-0", "flex-1") }) {
                                    P(attrs = { classes("text-sm", "font-medium", "text-heading") }) { Text(AdminAnalytics.describe(n.type)) }
                                    P(attrs = { classes("text-sm", "text-body-subtle", "truncate") }) {
                                        Text(listOfNotNull(n.user?.fullName?.takeIf { it.isNotBlank() }?.let { "To $it" }, n.orderId?.let { "Order #$it" }, n.body.takeIf { it.isNotBlank() && n.orderId == null }).joinToString(", "))
                                    }
                                }
                                Span(attrs = { classes("text-xs", "text-body-subtle", "whitespace-nowrap", "pt-0.5") }) { Text(AdminAnalytics.ago(n.createdAt)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun activityIcon(type: String?) = when (type) {
    "NEW_ORDER" -> Icons.PACKAGE
    "NEW_RESPONSE" -> Icons.CHAT
    "RESPONSE_ACCEPTED", "ORDER_COMPLETED", "PROVIDER_ACCEPTED" -> Icons.CHECK_CIRCLE
    "RESPONSE_DECLINED", "RESPONSE_REJECTED", "ORDER_CANCELED", "PROVIDER_REJECTED" -> Icons.X_CIRCLE
    "ORDER_STARTED" -> Icons.WRENCH
    else -> Icons.BELL
}

// ── 7. Pending seller applications ─────────────────────────────────────────────────────────────
@Composable
private fun Applications(state: AdminState, navigator: Navigator) {
    Section {
        SectionTitle("Seller applications", Icons.CLIPBOARD) {
            GhostButton("Review all", icon = Icons.ARROW_RIGHT) { navigator.replaceAll(ProviderRequestsScreen()) }
        }
        if (state.requests.isEmpty()) {
            EmptyState(Icons.CHECK_CIRCLE, "You're all caught up", "New seller applications will show up here.")
        } else {
            Reveal(classes = "grid grid-cols-1 md:grid-cols-2 gap-3", onScroll = true) {
                state.requests.take(6).forEach { req ->
                    Div(attrs = { style { property("cursor", "pointer") }; onClick { navigator.replaceAll(ProviderRequestsScreen()) } }) {
                        Card(classes = "p-4 hover:shadow-neu-md transition-all") {
                            Div(attrs = { classes("flex", "items-center", "justify-between", "gap-3") }) {
                                Div(attrs = { classes("min-w-0") }) {
                                    P(attrs = { classes("font-semibold", "text-heading", "truncate") }) { Text(req.name) }
                                    P(attrs = { classes("text-sm", "text-body-subtle", "truncate") }) {
                                        Text(listOf("${req.user.firstName} ${req.user.lastName}".trim(), req.address, AdminAnalytics.ago(req.requestedAt)).filter { it.isNotBlank() }.joinToString(", "))
                                    }
                                }
                                Div(attrs = { classes("flex", "items-center", "gap-2", "flex-shrink-0") }) {
                                    if (req.services.isNotEmpty()) Badge(if (req.services.size == 1) "1 service" else "${req.services.size} services", variant = BadgeVariant.Alternative, pill = true)
                                    Icon(Icons.CHEVRON_RIGHT, 16, "text-body-subtle")
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
