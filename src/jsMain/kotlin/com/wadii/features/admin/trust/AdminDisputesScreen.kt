package com.wadii.features.admin.trust

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatDateTime
import com.wadii.core.formatMoney
import com.wadii.core.i18n.tr
import com.wadii.core.session.AdminRole
import com.wadii.core.session.Session
import com.wadii.core.wireEnum
import com.wadii.domain.shared.Dispute
import com.wadii.domain.shared.DisputeStatus
import com.wadii.domain.shared.DisputeType
import com.wadii.features.admin.common.AdminTable
import com.wadii.features.admin.common.ClickRow
import com.wadii.features.admin.common.Col
import com.wadii.features.admin.common.FilterBar
import com.wadii.features.admin.common.NeedRole
import com.wadii.features.admin.common.NoRows
import com.wadii.features.admin.common.OpenCell
import com.wadii.features.admin.common.ReasonDialog
import com.wadii.features.admin.common.TextCell
import com.wadii.features.admin.common.ref
import com.wadii.features.orders.OrderDetailScreen
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.Dialog
import com.wadii.ui.Icons
import com.wadii.ui.KeyValues
import com.wadii.ui.Muted
import com.wadii.ui.NumberField
import com.wadii.ui.PagedView
import com.wadii.ui.Page
import com.wadii.ui.PrivateFileLink
import com.wadii.ui.QuietButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.SelectField
import com.wadii.ui.Skeleton
import com.wadii.ui.StateView
import com.wadii.ui.Tag
import com.wadii.ui.TextAreaField
import com.wadii.ui.TextField
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.H3
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Td
import org.jetbrains.compose.web.dom.Text

/**
 * Disputes queue (API_V1 §14 Disputes). Support assigns, resolves and rejects; a final amount or a cash outcome needs
 * the finance role, so those parts are shown only to finance (and super admins).
 */
class AdminDisputesScreen : Screen {
    override val key: ScreenKey get() = "AdminDisputesScreen"

    @Composable
    override fun Content() {
        if (!Session.hasAdminRole(AdminRole.SUPPORT_ADMIN, AdminRole.FINANCE_ADMIN)) { NeedRole(tr("Disputes"), AdminRole.SUPPORT_ADMIN); return }
        val vm = koinScreenModel<AdminDisputesViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        Page(tr("Disputes"), subtitle = tr("Open a dispute to read both sides and the evidence, then resolve or reject it with a note.")) {
            FilterBar {
                SelectField(tr("Status"), state.status?.name.orEmpty(), DisputeStatus.entries.filter { it != DisputeStatus.UNKNOWN }.map { it.name to it.label },
                    { vm.onEvent(AdminDisputesEvent.StatusChanged(it.ifBlank { null }?.let { v -> wireEnum(v, DisputeStatus.UNKNOWN) })) }, emptyLabel = tr("Any status"))
                SelectField(tr("Type"), state.type?.name.orEmpty(), DisputeType.entries.filter { it != DisputeType.UNKNOWN }.map { it.name to it.label },
                    { vm.onEvent(AdminDisputesEvent.TypeChanged(it.ifBlank { null }?.let { v -> wireEnum(v, DisputeType.UNKNOWN) })) }, emptyLabel = tr("Any type"))
            }
            PagedView(state.disputes, onRetry = { vm.onEvent(AdminDisputesEvent.Refresh) }, onMore = { vm.onEvent(AdminDisputesEvent.More) },
                empty = { NoRows(tr("No disputes here"), tr("Nothing matches these filters. Open disputes appear here first."), onClear = { vm.onEvent(AdminDisputesEvent.ClearFilters) }) }
            ) { rows ->
                Muted(tr("{0} disputes", state.disputes.totalItems))
                AdminTable(listOf(Col(tr("Dispute")), Col(tr("Type")), Col(tr("Status")), Col(tr("Opened by")), Col(tr("About")), Col(tr("Assigned to")), Col(tr("Opened"))), tr("Disputes")) {
                    rows.forEach { d ->
                        val open = { vm.onEvent(AdminDisputesEvent.Open(d.id)) }
                        ClickRow(open) {
                            OpenCell("#${d.id}", tr("Open dispute {0}", d.id), open)
                            TextCell(d.type.label)
                            Td { Tag(d.status.label, d.status.tone) }
                            TextCell(tr("{0} {1}", d.openedByRole.label, ref(d.openedByUserId)))
                            TextCell(subjectOf(d))
                            TextCell(when (d.assignedAdminId) { null -> tr("Nobody yet"); Session.user?.id -> tr("You"); else -> ref(d.assignedAdminId) }, muted = d.assignedAdminId == null)
                            TextCell(formatDateTime(d.createdAt), muted = true)
                        }
                    }
                }
            }
        }

        if (state.openId != null) {
            val finance = Session.hasAdminRole(AdminRole.FINANCE_ADMIN)
            val resolve = state.resolve
            val reject = state.reject
            when {
                resolve != null -> ResolveDialog(resolve, finance, state.detail.getSuccessDataOrNull(), vm::onEvent)
                reject != null -> ReasonDialog(tr("Reject dispute {0}?", reject.subject),
                    tr("Rejecting closes the dispute with no change. Both parties see your note."),
                    tr("Note both parties will see"), tr("Reject dispute"), reject.text, reject.error, reject.busy, danger = true,
                    onText = { vm.onEvent(AdminDisputesEvent.RejectText(it)) }, onConfirm = { vm.onEvent(AdminDisputesEvent.SubmitReject) },
                    onCancel = { vm.onEvent(AdminDisputesEvent.CloseForm) })
                else -> Dialog(tr("Dispute {0}", ref(state.openId)), onClose = { vm.onEvent(AdminDisputesEvent.CloseDetail) }, wide = true, footer = {
                    state.detail.getSuccessDataOrNull()?.let { d -> DetailActions(d, finance, state.assigning, vm::onEvent) }
                }) {
                    StateView(state.detail, onRetry = { vm.onEvent(AdminDisputesEvent.RetryDetail) }, loading = { Skeleton(4, blocks = false) }) { d ->
                        DisputeDetail(d, onOpenOrder = { id -> vm.onEvent(AdminDisputesEvent.CloseDetail); navigator.push(OrderDetailScreen(id)) })
                    }
                }
            }
        }
    }
}

private fun subjectOf(d: Dispute): String = listOfNotNull(
    d.orderId?.let { tr("Order {0}", ref(it)) },
    d.listingId?.let { tr("Listing {0}", ref(it)) },
    d.warrantyClaimId?.let { tr("Warranty claim {0}", ref(it)) },
    d.requestId?.takeIf { d.orderId == null }?.let { tr("Request {0}", ref(it)) }
).joinToString(", ")

private val DisputeStatus.handleable: Boolean get() = this == DisputeStatus.OPEN || this == DisputeStatus.UNDER_REVIEW

@Composable
private fun DetailActions(d: Dispute, finance: Boolean, assigning: Boolean, onEvent: (AdminDisputesEvent) -> Unit) {
    if (!d.status.handleable) { Muted(tr("This dispute is closed.")); return }
    if (d.assignedAdminId != Session.user?.id) Btn(tr("Assign to me"), BtnKind.SECONDARY, loading = assigning) { onEvent(AdminDisputesEvent.Assign) }
    Btn(tr("Reject"), BtnKind.DANGER) { onEvent(AdminDisputesEvent.StartReject) }
    // A cash outcome needs the finance role.
    if (d.type != DisputeType.CASH_COLLECTION || finance) Btn(tr("Resolve"), BtnKind.PRIMARY) { onEvent(AdminDisputesEvent.StartResolve) }
}

@Composable
private fun DisputeDetail(d: Dispute, onOpenOrder: (Long) -> Unit) {
    Div(attrs = { cls("row-tight") }) { Tag(d.status.label, d.status.tone); Tag(d.type.label, Tone.MUTED) }
    if (d.type == DisputeType.CASH_COLLECTION && !Session.hasAdminRole(AdminRole.FINANCE_ADMIN) && d.status.handleable)
        AlertBox(tr("Resolving a cash dispute needs the Finance role. You can still assign it or reject it."), Tone.INFO)
    KeyValues(listOf(
        tr("Opened by") to tr("{0} {1}", d.openedByRole.label, ref(d.openedByUserId)),
        tr("Opened") to formatDateTime(d.createdAt),
        tr("Assigned to") to (d.assignedAdminId?.let { if (it == Session.user?.id) tr("You") else ref(it) } ?: tr("Nobody yet")),
        tr("Request") to d.requestId?.let { ref(it) },
        tr("Listing") to d.listingId?.let { ref(it) },
        tr("Warranty claim") to d.warrantyClaimId?.let { ref(it) },
        tr("Outcome") to d.outcome,
        tr("Resolution note") to d.resolutionNote,
        tr("Final amount") to d.finalAmount?.let { formatMoney(it) },
        tr("Closed") to d.resolvedAt?.let { formatDateTime(it) }
    ))
    d.orderId?.let { id -> Div { QuietButton(tr("Open order {0}", ref(id)), icon = Icons.EXTERNAL, small = true) { onOpenOrder(id) } } }
    H3 { Text(tr("Description")) }
    P(attrs = { cls("prose") }) { Text(d.description) }
    H3 { Text(tr("Evidence")) }
    if (d.evidence.isEmpty()) Muted(tr("No evidence was added."))
    else Div(attrs = { cls("stack") }) {
        d.evidence.forEach { e ->
            Div(attrs = { cls("stack-sm") }) {
                Span(attrs = { cls("tiny", "muted") }) { Text(tr("From user {0}, {1}", ref(e.byUserId), formatDateTime(e.createdAt))) }
                e.note?.let { P(attrs = { cls("prose", "small") }) { Text(it) } }
                e.fileKey?.let { key -> PrivateFileLink(key, tr("Evidence"), if (key.endsWith(".pdf", ignoreCase = true)) "application/pdf" else null) }
            }
        }
    }
}

private val outcomeSuggestions = listOf("CUSTOMER_FAVOURED", "PROVIDER_FAVOURED", "SPLIT", "NO_ACTION")

private fun outcomeLabel(code: String): String = tr(
    when (code) {
        "CUSTOMER_FAVOURED" -> "In favour of the customer"; "PROVIDER_FAVOURED" -> "In favour of the provider"
        "SPLIT" -> "Split"; "NO_ACTION" -> "No action"; else -> code
    }
)

@Composable
private fun ResolveDialog(f: ResolveForm, finance: Boolean, d: Dispute?, onEvent: (AdminDisputesEvent) -> Unit) {
    Dialog(tr("Resolve dispute {0}", ref(d?.id)), onClose = { onEvent(AdminDisputesEvent.CloseForm) }, wide = true, footer = {
        SecondaryButton(tr("Cancel"), enabled = !f.saving) { onEvent(AdminDisputesEvent.CloseForm) }
        Btn(tr("Resolve dispute"), BtnKind.PRIMARY, loading = f.saving) { onEvent(AdminDisputesEvent.SubmitResolve(finance)) }
    }) {
        f.errors["form"]?.let { AlertBox(it, Tone.BAD) }
        TextField(tr("Outcome"), f.outcome, { onEvent(AdminDisputesEvent.ResolveChanged(f.copy(outcome = it, errors = f.errors - "outcome"))) },
            error = f.errors["outcome"], required = true, maxLength = 60, hint = tr("A short code both parties see with your note. Pick one below or write your own."))
        Div(attrs = { cls("row-tight"); attr("role", "group"); attr("aria-label", tr("Suggested outcomes")) }) {
            outcomeSuggestions.forEach { code ->
                Btn(outcomeLabel(code), if (f.outcome == code) BtnKind.SECONDARY else BtnKind.QUIET, small = true) {
                    onEvent(AdminDisputesEvent.ResolveChanged(f.copy(outcome = code, errors = f.errors - "outcome")))
                }
            }
        }
        TextAreaField(tr("Resolution note"), f.note, { onEvent(AdminDisputesEvent.ResolveChanged(f.copy(note = it, errors = f.errors - "note"))) },
            error = f.errors["note"], required = true, rows = 4, maxLength = 2000)
        if (finance) NumberField(tr("Final amount (EGP)"), f.finalAmount, { onEvent(AdminDisputesEvent.ResolveChanged(f.copy(finalAmount = it, errors = f.errors - "finalAmount"))) },
            error = f.errors["finalAmount"],
            hint = tr("Optional. The amount the parties settle on. WaDii records it; cash still moves between them."))
    }
}
