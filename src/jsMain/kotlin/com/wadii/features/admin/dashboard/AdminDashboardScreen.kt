package com.wadii.features.admin.dashboard

import androidx.compose.runtime.*
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.Navigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatDate
import com.wadii.core.i18n.tr
import com.wadii.core.session.Role
import com.wadii.core.timeAgo
import com.wadii.domain.admin.ActivitySeries
import com.wadii.domain.admin.AdsSummary
import com.wadii.domain.admin.AuditEntry
import com.wadii.domain.admin.DashboardSnapshot
import com.wadii.domain.admin.DisputeBucket
import com.wadii.domain.admin.PaymentBucket
import com.wadii.domain.admin.RefundBucket
import com.wadii.domain.shared.AdStatus
import com.wadii.domain.shared.OrderStatus
import com.wadii.features.admin.ads.AdminAdsScreen
import com.wadii.features.admin.audit.AuditLogScreen
import com.wadii.features.admin.common.count
import com.wadii.features.admin.common.percent
import com.wadii.features.admin.fraud.FraudFlagsScreen
import com.wadii.features.admin.users.AdminUsersScreen
import com.wadii.features.money.admin.AdminDisputesScreen
import com.wadii.features.money.admin.AdminPaymentsScreen
import com.wadii.features.money.admin.AdminRefundsScreen
import com.wadii.features.orders.admin.AdminOrdersScreen
import com.wadii.features.provider.admin.AdminProvidersScreen
import com.wadii.ui.*
import org.jetbrains.compose.web.dom.*
import kotlin.math.roundToInt

/**
 * The admin's operations summary: what needs a decision now, where orders, money and disputes stand, who uses the
 * platform and what happened lately. Every section is derived from list endpoints the admin may call; sections
 * outside their permissions are not requested and not shown.
 */
class AdminDashboardScreen : Screen {
    @Composable
    override fun Content() {
        val vm = koinScreenModel<AdminDashboardViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow
        val snap = state.snapshot

        Div(attrs = { classes("space-y-8") }) {
            PageHeader(
                tr("Operations"),
                subtitle = tr("Everything moving on WaDii right now, limited to what your admin permissions cover."),
                trailing = {
                    SecondaryButton(if (state.loading) tr("Refreshing") else tr("Refresh"), loading = state.loading, icon = Icons.REFRESH) {
                        vm.onEvent(AdminDashboardEvent.Refresh)
                    }
                }
            )

            if (snap == null) {
                Div(attrs = { classes("skeleton", "rounded-[22px]", "h-72") })
                LoadingSkeletons(3, "h-32")
                return@Div
            }

            if (snap.problems.isNotEmpty()) {
                Alert(
                    AlertVariant.Warning,
                    heading = tr("Some sections couldn't load"),
                    body = snap.problems.entries.joinToString("  ") { (k, v) -> tr("{0}: {1}", tr(k), v) } + "  " + tr("Refresh to try again.")
                )
            }

            if (snap.isEmpty && snap.problems.isEmpty()) {
                EmptyState(Icons.DASHBOARD, tr("Nothing to summarise for your permissions"), tr("Your admin permissions don't include any area with live figures. Ask a super admin if that's wrong."))
                return@Div
            }

            key(state.generation) {
                Hero(snap)
                Attention(snap, navigator)
                OrdersSection(snap, navigator)
                MoneySection(snap, navigator)
                PeopleAndAds(snap, navigator)
                snap.activity?.let { Activity(it, navigator) }
            }
        }
    }
}

// ── Hero: the one orchestrated entrance ────────────────────────────────────────────────────────────
@Composable
private fun Hero(snap: DashboardSnapshot) {
    val a = snap.activity
    val ads = snap.ads
    if (a == null && ads == null) return
    Section(attrs = { classes("deck"); attr("aria-labelledby", "pulse-title") }) {
        Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-5", "items-stretch") }) {
            Reveal(classes = "md:col-span-2 p-6 md:p-8 flex flex-col justify-between gap-6 relative z-10", stagger = 0.1) {
                if (a != null) {
                    val busiest = a.total.indices.maxByOrNull { a.total[it] } ?: 0
                    Div {
                        Div(attrs = { classes("flex", "items-center", "gap-2", "text-sm", "muted") }) {
                            Span(attrs = { classes("live-dot") })
                            Span(attrs = { id("pulse-title") }) { Text(tr("System pulse, last {0} days", a.days.size)) }
                        }
                        P(attrs = { classes("font-display", "font-bold", "leading-none", "mt-3", "deck-num", "tnum"); style { property("font-size", "clamp(56px, 9vw, 88px)") } }) {
                            CountUp(a.sum)
                        }
                        P(attrs = { classes("text-base", "mt-1") }) { Text(tr("recorded events: sign-ins, orders, offers, payments and decisions")) }
                    }
                    Div(attrs = { classes("grid", "grid-cols-2", "gap-4") }) {
                        DeckFigure(tr("Today"), a.total.lastOrNull() ?: 0, tr("events"))
                        DeckFigure(tr("Busiest day"), a.total.getOrElse(busiest) { 0 }, shortDay(a.days[busiest]))
                        DeckFigure(tr("New orders"), a.newOrders.sum(), tr("in {0} days", a.days.size))
                        DeckFigure(tr("Payments confirmed"), a.paymentsConfirmed.sum(), tr("in {0} days", a.days.size))
                    }
                } else if (ads != null) {
                    Div {
                        Div(attrs = { classes("flex", "items-center", "gap-2", "text-sm", "muted") }) {
                            Span(attrs = { classes("live-dot") })
                            Span(attrs = { id("pulse-title") }) { Text(tr("Advertising, all time")) }
                        }
                        P(attrs = { classes("font-display", "font-bold", "leading-none", "mt-3", "deck-num", "tnum"); style { property("font-size", "clamp(56px, 9vw, 88px)") } }) {
                            CountUp(ads.impressions.toDouble())
                        }
                        P(attrs = { classes("text-base", "mt-1") }) { Text(tr("times ads were seen on the home screen")) }
                    }
                    Div(attrs = { classes("grid", "grid-cols-2", "gap-4") }) {
                        DeckFigure(tr("Clicks"), ads.clicks.toInt(), "")
                        DeckFigureText(tr("Click rate"), percent(ads.ctrPercent))
                        DeckFigure(tr("Active ads"), (ads.byStatus[AdStatus.ACTIVE] ?: 0L).toInt(), "")
                        DeckFigure(tr("Inactive or expired"), ((ads.byStatus[AdStatus.INACTIVE] ?: 0L) + (ads.byStatus[AdStatus.EXPIRED] ?: 0L)).toInt(), "")
                    }
                }
            }
            if (a != null) Div(attrs = { classes("md:col-span-3", "relative", "h-56", "md:h-auto", "md:min-h-[320px]") }) {
                ActivityTerrain(a.total, "absolute inset-0")
                P(attrs = { classes("absolute", "bottom-3", "start-4", "md:start-0", "text-xs", "muted") }) {
                    Text(tr("Each column is one day of events, oldest left. Today is yellow."))
                }
            } else Div(attrs = { classes("md:col-span-3", "p-6", "md:p-8", "flex", "items-center") }) {
                P(attrs = { classes("text-sm", "muted", "max-w-sm") }) {
                    Text(tr("Impressions and clicks are counted each time an ad is shown or tapped. Open an ad's stats for its daily chart."))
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
            if (unit.isNotBlank()) Span(attrs = { classes("text-sm", "font-normal", "muted", "ms-1.5") }) { Text(unit) }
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

// ── Needs attention ────────────────────────────────────────────────────────────────────────────────
@Composable
private fun Attention(snap: DashboardSnapshot, navigator: Navigator) {
    val openDisputes = snap.disputes?.filterKeys { it.open }?.values?.sum()
    val proofs = snap.payments?.get(PaymentBucket.PROOF_SUBMITTED)
    val refunds = snap.refunds?.get(RefundBucket.REQUESTED)
    val tiles = listOfNotNull(
        snap.pendingProviders?.let { Tile(tr("Providers to verify"), it, Icons.BADGE_CHECK) { navigator.push(AdminProvidersScreen()) } },
        openDisputes?.let { Tile(tr("Open disputes"), it, Icons.SCALE) { navigator.push(AdminDisputesScreen()) } },
        proofs?.let { Tile(tr("Payment proofs awaiting confirmation"), it, Icons.RECEIPT) { navigator.push(AdminPaymentsScreen()) } },
        refunds?.let { Tile(tr("Refunds requested"), it, Icons.UNDO) { navigator.push(AdminRefundsScreen()) } },
        snap.openFraudFlags?.let { Tile(tr("Open fraud flags"), it, Icons.FLAG, danger = true) { navigator.push(FraudFlagsScreen()) } }
    )
    if (tiles.isEmpty()) return
    Section {
        SectionTitle(tr("Needs attention"), Icons.ALERT)
        Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "xl:grid-cols-${tiles.size.coerceIn(2, 5)}", "gap-4") }) {
            tiles.forEach { t ->
                StatCard(
                    t.label, t.value.toString(), t.icon,
                    when { t.value == 0L -> "bg-success-soft"; t.danger -> "bg-danger-soft"; else -> "bg-warning-soft" },
                    onClick = t.open
                )
            }
        }
        if (snap.payments != null) P(attrs = { classes("text-xs", "text-body-subtle", "mt-2") }) {
            Text(tr("Payment proofs are confirmed by the provider who received the money; finance steps in through disputes."))
        }
    }
}

private class Tile(val label: String, val value: Long, val icon: String, val danger: Boolean = false, val open: () -> Unit)

// ── Orders ─────────────────────────────────────────────────────────────────────────────────────────
/** English keys, translated when drawn. Order statuses folded into five fixed palette slots plus a neutral "expired" (more than 5 hues stop reading). */
private class OrderGroup(val label: String, val color: String, val statuses: Set<OrderStatus>)

private val orderGroups = listOf(
    OrderGroup("Waiting for offers", ChartColor.C1, setOf(OrderStatus.CREATED, OrderStatus.MATCHING, OrderStatus.QUOTING, OrderStatus.RESPONSES_AVAILABLE)),
    OrderGroup("Accepted", ChartColor.C2, setOf(OrderStatus.ACCEPTED)),
    OrderGroup("In progress", ChartColor.C3, setOf(OrderStatus.IN_PROGRESS)),
    OrderGroup("Completed", ChartColor.C4, setOf(OrderStatus.COMPLETED)),
    OrderGroup("Canceled", ChartColor.C5, setOf(OrderStatus.CANCELED)),
    OrderGroup("Expired", "var(--surface-quaternary)", setOf(OrderStatus.EXPIRED))
)

@Composable
private fun OrdersSection(snap: DashboardSnapshot, navigator: Navigator) {
    val orders = snap.orders ?: return
    val total = orders.values.sum()
    Section {
        SectionTitle(tr("Orders"), Icons.PACKAGE) { GhostButton(tr("All orders"), icon = Icons.ARROW_RIGHT) { navigator.push(AdminOrdersScreen()) } }
        if (total == 0L) {
            EmptyState(Icons.PACKAGE, tr("No orders yet"), tr("Orders appear here once customers ask for quotes."))
            return@Section
        }
        Div(attrs = { classes("grid", "grid-cols-1", "lg:grid-cols-3", "gap-6") }) {
            Card(classes = "p-5") {
                H3(attrs = { classes("text-sm", "font-semibold", "text-heading", "mb-4") }) { Text(tr("By stage")) }
                DonutChart(
                    slices = orderGroups.map { g -> ChartSlice(tr(g.label), g.statuses.sumOf { (orders[it] ?: 0L) }.toInt(), g.color) },
                    centerLabel = tr("orders"),
                    caption = tr("Orders by stage")
                )
            }
            Card(classes = "p-5 lg:col-span-2") {
                H3(attrs = { classes("text-sm", "font-semibold", "text-heading", "mb-4") }) { Text(tr("Every status, in lifecycle order")) }
                BarList(
                    rows = OrderStatus.entries.filter { it != OrderStatus.UNKNOWN }.map { s ->
                        val n = orders[s] ?: 0L
                        ChartBar(s.label, n.toDouble(), count(n), if (total > 0) "${(n * 100.0 / total).roundToInt()}%" else null)
                    },
                    color = ChartColor.C1,
                    caption = tr("Orders per status")
                )
                val completed = orders[OrderStatus.COMPLETED] ?: 0L
                val closed = completed + (orders[OrderStatus.CANCELED] ?: 0L) + (orders[OrderStatus.EXPIRED] ?: 0L)
                val accepted = completed + (orders[OrderStatus.ACCEPTED] ?: 0L) + (orders[OrderStatus.IN_PROGRESS] ?: 0L)
                Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-5", "mt-6", "pt-5", "border-t", "border-default") }) {
                    RateMeter(
                        tr("Closed orders completed"), if (closed == 0L) 0 else (completed * 100.0 / closed).roundToInt(),
                        tr("{0} of {1} finished orders were completed", count(completed), count(closed)), ChartColor.C4
                    )
                    RateMeter(
                        tr("Orders that reached a deal"), (accepted * 100.0 / total).roundToInt(),
                        tr("{0} of {1} orders accepted an offer", count(accepted), count(total)), ChartColor.C2
                    )
                }
            }
        }
    }
}

// ── Money and disputes ─────────────────────────────────────────────────────────────────────────────
@Composable
private fun MoneySection(snap: DashboardSnapshot, navigator: Navigator) {
    val payments = snap.payments
    val refunds = snap.refunds
    val disputes = snap.disputes
    if (payments == null && refunds == null && disputes == null) return
    Section {
        SectionTitle(tr("Money and disputes"), Icons.WALLET)
        Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-2", "xl:grid-cols-3", "gap-6") }) {
            payments?.let { p ->
                StatusBreakdown(tr("Payments"), Icons.BANKNOTE, p.values.sum(), tr("payments in total"), tr("No payments yet."), tr("Payments by status"),
                    { navigator.push(AdminPaymentsScreen()) }, PaymentBucket.entries.map { Triple(it.label, p[it] ?: 0L, null) }, ChartColor.C1)
            }
            refunds?.let { r ->
                StatusBreakdown(tr("Refunds"), Icons.UNDO, r.values.sum(), tr("refunds in total"), tr("No refunds yet."), tr("Refunds by status"),
                    { navigator.push(AdminRefundsScreen()) }, RefundBucket.entries.map { Triple(it.label, r[it] ?: 0L, null) }, ChartColor.C2)
            }
            disputes?.let { d ->
                StatusBreakdown(tr("Disputes"), Icons.SCALE, d.values.sum(), tr("disputes in total"), tr("No disputes yet."), tr("Disputes by status"),
                    { navigator.push(AdminDisputesScreen()) }, DisputeBucket.entries.map { Triple(it.label, d[it] ?: 0L, if (it.open) tr("open") else null) }, ChartColor.C5)
            }
        }
    }
}

@Composable
private fun StatusBreakdown(
    title: String, icon: String, total: Long, totalNote: String, emptyText: String, caption: String,
    open: () -> Unit, rows: List<Triple<String, Long, String?>>, color: String
) {
    Card(classes = "p-5") {
        Div(attrs = { classes("flex", "items-start", "justify-between", "gap-3", "mb-4") }) {
            Div {
                H3(attrs = { classes("text-sm", "font-semibold", "text-heading", "inline-flex", "items-center", "gap-2") }) { Icon(icon, 16, "text-body-subtle"); Text(title) }
                P(attrs = { classes("font-display", "text-3xl", "font-bold", "text-heading", "tnum", "leading-none", "mt-2") }) { CountUp(total.toDouble()) }
                P(attrs = { classes("text-xs", "text-body-subtle", "mt-1") }) { Text(totalNote) }
            }
            GhostButton(tr("Open"), icon = Icons.ARROW_RIGHT, onClick = open)
        }
        BarList(
            rows = rows.filter { it.second > 0 }.sortedByDescending { it.second }.map { (l, n, note) -> ChartBar(l, n.toDouble(), count(n), note) },
            color = color,
            caption = caption,
            emptyText = emptyText
        )
    }
}

// ── Accounts and ads ───────────────────────────────────────────────────────────────────────────────
@Composable
private fun PeopleAndAds(snap: DashboardSnapshot, navigator: Navigator) {
    val users = snap.users
    val ads = snap.ads
    if (users == null && ads == null) return
    Div(attrs = { classes("grid", "grid-cols-1", "lg:grid-cols-2", "gap-6") }) {
        users?.let { u ->
            Section {
                SectionTitle(tr("Accounts"), Icons.USERS) { GhostButton(tr("Users"), icon = Icons.ARROW_RIGHT) { navigator.push(AdminUsersScreen()) } }
                Card(classes = "p-5") {
                    P(attrs = { classes("font-display", "text-4xl", "font-bold", "text-heading", "tnum", "leading-none") }) { CountUp(u.values.sum().toDouble()) }
                    P(attrs = { classes("text-sm", "text-body-subtle", "mt-1", "mb-4") }) { Text(tr("accounts on the platform")) }
                    SegmentBar(
                        listOf(
                            ChartSlice(tr("Customers"), (u[Role.USER] ?: 0L).toInt(), ChartColor.C1),
                            ChartSlice(tr("Providers"), (u[Role.PROVIDER] ?: 0L).toInt(), ChartColor.C2),
                            ChartSlice(tr("Admins"), (u[Role.ADMIN] ?: 0L).toInt(), ChartColor.C4)
                        ),
                        caption = tr("Accounts by role")
                    )
                }
            }
        }
        ads?.let { AdsCard(it, navigator) }
    }
}

@Composable
private fun AdsCard(ads: AdsSummary, navigator: Navigator) {
    Section {
        SectionTitle(tr("Advertising"), Icons.MEGAPHONE) { GhostButton(tr("Ads"), icon = Icons.ARROW_RIGHT) { navigator.push(AdminAdsScreen()) } }
        Card(classes = "p-5") {
            Div(attrs = { classes("grid", "grid-cols-3", "gap-3", "mb-5") }) {
                Mini(tr("Impressions"), count(ads.impressions))
                Mini(tr("Clicks"), count(ads.clicks))
                Mini(tr("Click rate"), if (ads.impressions == 0L) "–" else percent(ads.ctrPercent))
            }
            Div(attrs = { classes("flex", "flex-wrap", "gap-2", "mb-5") }) {
                listOf(AdStatus.ACTIVE, AdStatus.INACTIVE, AdStatus.EXPIRED).forEach { s ->
                    StatusPill("${count(ads.byStatus[s] ?: 0L)} ${s.label.lowercase()}", s.tone)
                }
            }
            BarList(
                ads.top.map { ChartBar(it.title, it.impressions.toDouble(), tr("{0} seen", count(it.impressions)), tr("{0} clicks", count(it.clicks))) },
                ChartColor.C2,
                tr("Impressions of the most seen ads"),
                tr("No ads yet.")
            )
            if (ads.partial) P(attrs = { classes("text-xs", "text-body-subtle", "mt-3") }) { Text(tr("Totals cover the 300 most recent ads.")) }
        }
    }
}

@Composable
private fun Mini(label: String, value: String) {
    Div {
        P(attrs = { classes("text-xs", "text-body-subtle") }) { Text(label) }
        P(attrs = { classes("font-display", "text-xl", "font-bold", "text-heading", "tnum") }) { Text(value) }
    }
}

// ── Activity ───────────────────────────────────────────────────────────────────────────────────────
@Composable
private fun Activity(a: ActivitySeries, navigator: Navigator) {
    Div(attrs = { classes("grid", "grid-cols-1", "lg:grid-cols-5", "gap-6") }) {
        Section(attrs = { classes("lg:col-span-3") }) {
            SectionTitle(tr("Activity, last {0} days", a.days.size), Icons.ACTIVITY)
            Card(classes = "p-5") {
                if (a.sum == 0) {
                    EmptyState(Icons.ACTIVITY, tr("Nothing recorded in this period"), tr("Sign-ins, orders and payments are charted here as they happen."))
                } else {
                    TrendChart(
                        days = a.days,
                        dayLabels = a.days.map(::shortDay),
                        series = listOf(
                            ChartSeries(tr("All events"), ChartColor.C1, a.total),
                            ChartSeries(tr("New orders"), ChartColor.C2, a.newOrders),
                            ChartSeries(tr("Payments confirmed"), ChartColor.C3, a.paymentsConfirmed)
                        ),
                        caption = tr("Daily events from the audit log")
                    )
                }
                if (a.partial) P(attrs = { classes("text-xs", "text-body-subtle", "mt-3") }) {
                    Text(tr("Busy period: only the latest 600 events were read, so the oldest days show fewer than happened."))
                }
            }
        }
        Section(attrs = { classes("lg:col-span-2") }) {
            SectionTitle(tr("Latest activity"), Icons.HISTORY) { GhostButton(tr("Audit log"), icon = Icons.ARROW_RIGHT) { navigator.push(AuditLogScreen()) } }
            Card(classes = "p-2") {
                if (a.recent.isEmpty()) EmptyState(Icons.HISTORY, tr("Nothing recorded yet"), tr("Every sign-in and decision is logged here."))
                else Ul(attrs = { classes("divide-y", "divide-default") }) { a.recent.forEach { FeedRow(it) } }
            }
        }
    }
}

@Composable
private fun FeedRow(e: AuditEntry) {
    Li(attrs = { classes("flex", "items-start", "gap-3", "px-3", "py-3") }) {
        Span(attrs = {
            classes("inline-flex", "items-center", "justify-center", "rounded-neu-default", "bg-surface-secondary", "text-body", "flex-shrink-0")
            style { property("width", "34px"); property("height", "34px") }
        }) { Icon(feedIcon(e), 16) }
        Div(attrs = { classes("min-w-0", "flex-1") }) {
            P(attrs = { classes("text-sm", "font-medium", "text-heading") }) { Text(e.actionLabel) }
            P(attrs = { classes("text-sm", "text-body-subtle", "truncate") }) {
                Text(listOfNotNull(
                    e.actorRole.label + (e.actorUserId?.let { " #$it" } ?: ""),
                    e.entityLabel,
                    e.details
                ).joinToString(" · "))
            }
        }
        Span(attrs = { classes("text-xs", "text-body-subtle", "whitespace-nowrap", "pt-0.5") }) { Text(timeAgo(e.createdAt)) }
    }
}

private fun feedIcon(e: AuditEntry): String {
    val n = e.action.name
    return when {
        n.startsWith("LOGIN") || n == "REGISTER" -> Icons.LOGIN
        n.startsWith("ORDER") -> Icons.PACKAGE
        n.startsWith("RESPONSE") -> Icons.CHAT
        n.startsWith("PAYMENT") || n.startsWith("ADDITIONAL_CHARGE") || n == "INVOICE_ISSUED" -> Icons.BANKNOTE
        n.startsWith("REFUND") -> Icons.UNDO
        n.startsWith("DISPUTE") -> Icons.SCALE
        n.startsWith("PROVIDER") -> Icons.STORE
        n == "FRAUD_FLAG_RAISED" || n == "AUTHORIZATION_FAILURE" -> Icons.FLAG
        n == "ROLE_CHANGE" || n == "ACCOUNT_STATUS_CHANGE" || n == "ADMIN_ACTION" -> Icons.SHIELD
        else -> Icons.ACTIVITY
    }
}

/** `2026-10-29` -> `29 Oct`. */
private fun shortDay(day: String): String = formatDate(day).substringBeforeLast(' ')
