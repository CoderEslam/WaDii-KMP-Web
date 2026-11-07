package com.wadii.features.admin.overview

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.core.formatDate
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.core.wireEnum
import com.wadii.domain.admin.AdminSummary
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.shared.OrderStatus
import com.wadii.domain.shared.RequestStatus
import com.wadii.features.admin.common.AdminTable
import com.wadii.features.admin.common.Col
import com.wadii.features.admin.common.FilterBar
import com.wadii.features.admin.common.NumCell
import com.wadii.features.admin.common.SearchButton
import com.wadii.features.admin.common.TextCell
import com.wadii.features.admin.common.count
import com.wadii.features.admin.common.humanize
import com.wadii.ui.AlertBox
import com.wadii.ui.Metrics
import com.wadii.ui.Muted
import com.wadii.ui.Page
import com.wadii.ui.Segmented
import com.wadii.ui.Sheet
import com.wadii.ui.Skeleton
import com.wadii.ui.StateView
import com.wadii.ui.TextField
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Tr

/** Admin overview (API_V1 §14 Reports): marketplace numbers for a date range. Any admin. */
class AdminOverviewScreen : Screen {
    override val key: ScreenKey get() = "AdminOverviewScreen"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<AdminOverviewViewModel>()
        val state by vm.state.collectAsState()

        Page(tr("Overview"), subtitle = tr("Marketplace activity for the selected dates. Cash figures are what the parties reported.")) {
            FilterBar(onSubmit = { vm.onEvent(AdminOverviewEvent.Apply) }) {
                TextField(tr("From"), state.from, { vm.onEvent(AdminOverviewEvent.FromChanged(it)) }, type = "date", max = state.to.ifBlank { null })
                TextField(tr("To"), state.to, { vm.onEvent(AdminOverviewEvent.ToChanged(it)) }, type = "date", min = state.from.ifBlank { null })
                SearchButton(tr("Show"))
                Segmented(tr("Quick ranges"), listOf("7" to tr("7 days"), "30" to tr("30 days"), "90" to tr("90 days")), selected = "") {
                    vm.onEvent(AdminOverviewEvent.Preset(it.toInt()))
                }
            }
            state.rangeError?.let { AlertBox(it, Tone.BAD) }
            StateView(state.summary, onRetry = { vm.onEvent(AdminOverviewEvent.Apply) }, loading = { Skeleton(6) }) { s -> SummaryView(s) }
        }
    }
}

@Composable
private fun SummaryView(s: AdminSummary) {
    if (s.from != null || s.to != null) Muted(tr("Showing {0} to {1}", formatDate(s.from), formatDate(s.to)))

    Sheet(tr("Users")) {
        Metrics(listOf(
            tr("Accounts") to count(s.users.total),
            tr("New in range") to count(s.users.newInRange),
            tr("Verified providers") to count(s.users.providersVerified),
            tr("Applications waiting") to count(s.users.pendingApplications)
        ))
    }
    Sheet(tr("Trust and safety")) {
        Metrics(listOf(
            tr("Open disputes") to count(s.trust.openDisputes),
            tr("Open fraud flags") to count(s.trust.openFraudFlags),
            tr("Open warranty claims") to count(s.trust.openWarrantyClaims),
            tr("Cancellations") to count(s.trust.cancellations),
            tr("No-shows") to count(s.trust.noShows)
        ))
    }
    Sheet(tr("Fees owed to WaDii")) {
        Metrics(listOf(
            tr("Commission accrued") to formatMoney(s.finance.commissionAccrued),
            tr("Commission settled") to formatMoney(s.finance.commissionSettled),
            tr("Subscriptions due") to formatMoney(s.finance.subscriptionDue),
            tr("Subscriptions settled") to formatMoney(s.finance.subscriptionSettled),
            tr("Seller fees due") to formatMoney(s.finance.sellerFeesDue),
            tr("Seller fees settled") to formatMoney(s.finance.sellerFeesSettled),
            tr("Providers overdue") to count(s.finance.overdueProviders)
        ))
    }
    Div(attrs = { cls("grid-2") }) {
        Sheet(tr("Requests by status")) {
            BreakdownTable(tr("Requests by status"), s.requests.total, s.requests.byStatus) { wireEnum(it, RequestStatus.UNKNOWN).takeIf { e -> e != RequestStatus.UNKNOWN }?.label ?: humanize(it) }
        }
        Sheet(tr("Orders by status")) {
            BreakdownTable(tr("Orders by status"), s.orders.total, s.orders.byStatus) { wireEnum(it, OrderStatus.UNKNOWN).takeIf { e -> e != OrderStatus.UNKNOWN }?.label ?: humanize(it) }
        }
    }
    Sheet(tr("Orders by category")) {
        BreakdownTable(tr("Orders by category"), s.orders.total, s.orders.byCategory, bars = true) { Catalog.categoryName(it) }
    }
}

/** A `{key: number}` map as a table, largest first, with an optional proportional bar (the number carries the value). */
@Composable
private fun BreakdownTable(label: String, total: Long, values: Map<String, Double>, bars: Boolean = false, name: (String) -> String) {
    if (values.isEmpty()) { Muted(tr("Nothing in this range.")); return }
    val rows = values.entries.sortedByDescending { it.value }
    val max = rows.maxOf { it.value }.takeIf { it > 0 } ?: 1.0
    val cols = buildList {
        add(Col(tr("Name"))); add(Col(tr("Count"), numeric = true))
        if (bars) add(Col(tr("Share")))
    }
    AdminTable(cols, label) {
        rows.forEach { (key, v) ->
            Tr {
                TextCell(name(key))
                NumCell(count(v))
                if (bars) Td(attrs = { attr("aria-hidden", "true"); style { property("min-width", "160px"); property("width", "50%") } }) {
                    Div(attrs = { cls("track-step", "done"); style { property("width", "${(v / max * 100).coerceIn(2.0, 100.0)}%") } }) {
                        Div(attrs = { cls("bar") })
                    }
                }
            }
        }
        Tr {
            Td(attrs = { cls("strong") }) { Text(tr("Total")) }
            Td(attrs = { cls("n", "strong") }) { Text(count(total)) }
            if (bars) Td { }
        }
    }
}
