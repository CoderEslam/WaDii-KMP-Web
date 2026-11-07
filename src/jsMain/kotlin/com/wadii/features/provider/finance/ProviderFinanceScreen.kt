package com.wadii.features.provider.finance

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import com.wadii.core.formatDate
import com.wadii.core.formatDateTime
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.domain.shared.LedgerEntry
import com.wadii.domain.shared.LedgerStatus
import com.wadii.domain.shared.LedgerType
import com.wadii.domain.shared.PaymentMethod
import com.wadii.domain.shared.ProviderSubscription
import com.wadii.domain.shared.SubscriptionStatus
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.Dialog
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.KeyValues
import com.wadii.ui.Muted
import com.wadii.ui.Page
import com.wadii.ui.PagedView
import com.wadii.ui.SecondaryButton
import com.wadii.ui.SelectField
import com.wadii.ui.Sheet
import com.wadii.ui.StateView
import com.wadii.ui.Tag
import com.wadii.ui.TextField
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Table
import org.jetbrains.compose.web.dom.Tbody
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Text
import org.jetbrains.compose.web.dom.Th
import org.jetbrains.compose.web.dom.Thead
import org.jetbrains.compose.web.dom.Tr

private val providerLedgerTypes = listOf(LedgerType.SUBSCRIPTION, LedgerType.COMMISSION, LedgerType.CANCELLATION_FEE, LedgerType.ADJUSTMENT)
private val ledgerStatuses = listOf(LedgerStatus.DUE, LedgerStatus.REPORTED_PAID, LedgerStatus.SETTLED, LedgerStatus.WAIVED, LedgerStatus.CANCELED)

/** Subscription and the provider's ledger of dues to WaDii (API_V1 §13). Reporting a payment never settles it. */
class ProviderFinanceScreen : Screen {
    override val key: ScreenKey get() = "ProviderFinanceScreen"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<ProviderFinanceViewModel>()
        val state by vm.state.collectAsState()

        Page(tr("Subscription and dues"), subtitle = tr("What you owe WaDii and what you've reported paying.")) {
            Sheet(tr("Subscription")) {
                StateView(state.subscription, onRetry = { vm.onEvent(ProviderFinanceEvent.Refresh) }) { SubscriptionDetails(it) }
            }
            Sheet(tr("Ledger"), flush = false) {
                Div(attrs = { cls("stack") }) {
                    AlertBox(tr("Paid a due amount? Report it here. WaDii finance checks it and marks it settled; until then it stays \"Reported paid\"."), Tone.INFO)
                    Div(attrs = { cls("filters") }) {
                        SelectField(tr("Type"), state.type?.name.orEmpty(), providerLedgerTypes.map { it.name to it.label }, { v ->
                            vm.onEvent(ProviderFinanceEvent.Filter(providerLedgerTypes.firstOrNull { it.name == v }, state.status))
                        }, emptyLabel = tr("All types"))
                        SelectField(tr("Status"), state.status?.name.orEmpty(), ledgerStatuses.map { it.name to it.label }, { v ->
                            vm.onEvent(ProviderFinanceEvent.Filter(state.type, ledgerStatuses.firstOrNull { it.name == v }))
                        }, emptyLabel = tr("All statuses"))
                    }
                    PagedView(state.ledger, onRetry = { vm.onEvent(ProviderFinanceEvent.Refresh) }, onMore = { vm.onEvent(ProviderFinanceEvent.More) }, empty = {
                        EmptyState(tr("Nothing in the ledger"),
                            if (state.type != null || state.status != null) tr("No entries match these filters.") else tr("Subscription fees and commissions appear here when they're due."),
                            Icons.RECEIPT)
                    }) { entries -> LedgerTable(entries) { vm.onEvent(ProviderFinanceEvent.AskReport(it)) } }
                }
            }
        }

        state.report?.let { ReportDialog(it, vm::onEvent) }
    }
}

@Composable
private fun SubscriptionDetails(s: ProviderSubscription) {
    Div(attrs = { cls("stack-sm") }) {
        Div(attrs = { cls("row-tight") }) { Tag(s.status.label, s.status.tone) }
        when (s.status) {
            SubscriptionStatus.PAYMENT_OVERDUE -> AlertBox(tr("Your subscription is overdue. Pay before the grace period ends to keep receiving requests."), Tone.BAD)
            SubscriptionStatus.RESTRICTED -> AlertBox(tr("New requests are paused until the subscription is paid."), Tone.BAD)
            SubscriptionStatus.REMINDER_DUE -> AlertBox(tr("Your monthly subscription is due soon."), Tone.WARN)
            SubscriptionStatus.FREE_OR_DISABLED -> Muted(tr("WaDii doesn't charge a subscription right now."))
            else -> {}
        }
        KeyValues(listOf(
            tr("Monthly price") to formatMoney(s.monthlyPrice),
            tr("Current period from") to s.currentPeriodStart?.let { formatDate(it) },
            tr("Next due date") to s.nextDueDate?.let { formatDate(it) },
            tr("Grace ends") to s.graceEndsOn?.let { formatDate(it) },
            tr("Exempt until") to s.exemptUntil?.let { formatDate(it) },
            tr("Last paid") to s.lastPaidAt?.let { formatDateTime(it) }
        ))
    }
}

@Composable
private fun LedgerTable(entries: List<LedgerEntry>, onReport: (LedgerEntry) -> Unit) {
    Div(attrs = { cls("table-wrap") }) {
        Table(attrs = { cls("table") }) {
            Thead {
                Tr {
                    Th { Text(tr("Type")) }
                    Th { Text(tr("Description")) }
                    Th(attrs = { cls("n") }) { Text(tr("Amount")) }
                    Th { Text(tr("Status")) }
                    Th { Text(tr("Due date")) }
                    Th { Text(tr("Reported / settled")) }
                    Th { Text(tr("Method / reference")) }
                    Th { Span(attrs = { cls("sr-only") }) { Text(tr("Actions")) } }
                }
            }
            Tbody {
                entries.forEach { e ->
                    Tr {
                        Td { Text(e.type.label) }
                        Td {
                            Text(e.ruleDescription ?: "—")
                            val refs = listOfNotNull(e.orderId?.let { tr("Order #{0}", it) }, e.requestId?.let { tr("Request #{0}", it) })
                            if (refs.isNotEmpty()) Div(attrs = { cls("tiny", "muted") }) { Text(refs.joinToString(" · ")) }
                        }
                        Td(attrs = { cls("n") }) { Text(formatMoney(e.amount, e.currency)) }
                        Td { Tag(e.status.label, e.status.tone) }
                        Td { Text(e.dueDate?.let { formatDate(it) } ?: "—") }
                        Td {
                            Div(attrs = { cls("stack-sm") }) {
                                e.reportedAt?.let { Span(attrs = { cls("small") }) { Text(tr("Reported {0}", formatDate(it))) } }
                                e.settledAt?.let { Span(attrs = { cls("small") }) { Text(tr("Settled {0}", formatDate(it))) } }
                                if (e.reportedAt == null && e.settledAt == null) Text("—")
                            }
                        }
                        Td { Text(listOfNotNull(e.method?.label, e.reference).joinToString(" · ").ifBlank { "—" }) }
                        Td { if (e.status == LedgerStatus.DUE) SecondaryButton(tr("Report paid"), small = true) { onReport(e) } }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReportDialog(f: ReportPaidForm, onEvent: (ProviderFinanceEvent) -> Unit) {
    Dialog(tr("Report paid"), onClose = { onEvent(ProviderFinanceEvent.AskReport(null)) }, footer = {
        SecondaryButton(tr("Cancel"), enabled = !f.saving) { onEvent(ProviderFinanceEvent.AskReport(null)) }
        Btn(tr("Report paid"), BtnKind.PRIMARY, loading = f.saving) { onEvent(ProviderFinanceEvent.ConfirmReport) }
    }) {
        KeyValues(listOf(
            tr("Entry") to (f.entry.ruleDescription ?: f.entry.type.label),
            tr("Amount") to formatMoney(f.entry.amount, f.entry.currency),
            tr("Due date") to f.entry.dueDate?.let { formatDate(it) }
        ))
        f.error?.let { AlertBox(it, Tone.BAD) }
        SelectField(tr("How you paid"), f.method.name, PaymentMethod.selectable.map { it.name to it.label }, { v ->
            PaymentMethod.selectable.firstOrNull { it.name == v }?.let { onEvent(ProviderFinanceEvent.ReportChanged(f.copy(method = it))) }
        }, required = true)
        TextField(tr("Reference (optional)"), f.reference, { onEvent(ProviderFinanceEvent.ReportChanged(f.copy(reference = it, error = null))) }, maxLength = 120,
            hint = tr("Transfer number, wallet transaction ID or receipt number."))
        Muted(tr("Reporting doesn't settle the entry. WaDii finance confirms the payment and marks it settled."))
    }
}
