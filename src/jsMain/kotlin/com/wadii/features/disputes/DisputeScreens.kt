package com.wadii.features.disputes

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import com.wadii.core.session.Session
import com.wadii.domain.shared.Dispute
import com.wadii.domain.shared.DisputeStatus
import com.wadii.domain.shared.DisputeType
import com.wadii.domain.shared.FilePurpose
import com.wadii.domain.shared.PartyRole
import com.wadii.features.orders.OrderDetailScreen
import com.wadii.features.seller.ListingDetailScreen
import com.wadii.ui.ACCEPT_IMAGES_PDF
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.Dialog
import com.wadii.ui.EmptyState
import com.wadii.ui.FileUploadButton
import com.wadii.ui.Icons
import com.wadii.ui.KeyValues
import com.wadii.ui.Muted
import com.wadii.ui.NumberField
import com.wadii.ui.Page
import com.wadii.ui.PagedView
import com.wadii.ui.PhotoKeysEditor
import com.wadii.ui.PrimaryButton
import com.wadii.ui.PrivateFileLink
import com.wadii.ui.QuietButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.SelectField
import com.wadii.ui.Sheet
import com.wadii.ui.StateView
import com.wadii.ui.Tag
import com.wadii.ui.TextAreaField
import com.wadii.ui.Ticket
import com.wadii.ui.TicketHead
import com.wadii.ui.TicketList
import com.wadii.ui.Timeline
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Text
import org.koin.core.parameter.parametersOf

/** Disputes I opened or am a party to (API_V1 §10), plus opening a CANCELLATION / LISTING / OTHER dispute. */
class DisputesScreen : Screen {
    override val key: ScreenKey get() = "DisputesScreen"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<DisputesViewModel>()
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        LaunchedEffect(state.opened) {
            state.opened?.let { id ->
                vm.onEvent(DisputesEvent.OpenedShown)
                navigator.push(DisputeDetailScreen(id))
            }
        }

        Page(
            tr("Disputes"),
            subtitle = tr("When something goes wrong that you can't settle with the other side, WaDii reviews it here."),
            actions = { PrimaryButton(tr("Open a dispute"), icon = Icons.PLUS) { vm.onEvent(DisputesEvent.StartOpen) } }
        ) {
            PagedView(state.disputes, onRetry = { vm.onEvent(DisputesEvent.Refresh) }, onMore = { vm.onEvent(DisputesEvent.More) }, empty = {
                EmptyState(
                    tr("No disputes"),
                    tr("Problems with a service, its cash or its warranty are raised from the order. Use \"Open a dispute\" for a cancellation, a listing or anything else."),
                    Icons.SCALE
                ) { SecondaryButton(tr("Open a dispute"), icon = Icons.PLUS) { vm.onEvent(DisputesEvent.StartOpen) } }
            }) { list ->
                TicketList {
                    list.forEach { d ->
                        Ticket(d.status.tone, onClick = { navigator.push(DisputeDetailScreen(d.id)) }, label = tr("Open dispute #{0}", d.id)) {
                            TicketHead(
                                tr("{0} dispute", d.type.label),
                                tag = { Tag(d.status.label, d.status.tone) },
                                meta = listOf(
                                    "#${d.id}",
                                    relatedLabel(d),
                                    d.createdAt?.let { tr("Opened {0}", formatDateTime(it)) }.orEmpty()
                                )
                            )
                        }
                    }
                }
            }
        }

        state.form?.let { f -> OpenDisputeDialog(f, vm) }
    }
}

@Composable
private fun OpenDisputeDialog(f: OpenDisputeForm, vm: DisputesViewModel) {
    val change: (OpenDisputeForm) -> Unit = { vm.onEvent(DisputesEvent.FormChanged(it)) }
    val close = { vm.onEvent(DisputesEvent.CloseForm) }
    Dialog(tr("Open a dispute"), onClose = close, footer = {
        SecondaryButton(tr("Cancel"), enabled = !f.saving, onClick = close)
        Btn(tr("Open dispute"), BtnKind.PRIMARY, loading = f.saving) { vm.onEvent(DisputesEvent.Submit) }
    }) {
        f.errors["form"]?.let { AlertBox(it, Tone.BAD) }
        AlertBox(tr("Service quality, stopped work, cash and warranty problems are raised from the order or the warranty claim itself."), Tone.INFO)
        SelectField(
            tr("What is it about?"), f.type.name, DisputeType.openable.map { it.name to it.label },
            { v -> change(f.copy(type = DisputeType.openable.firstOrNull { it.name == v } ?: f.type, errors = f.errors - "type" - "orderId" - "listingId")) },
            error = f.errors["type"], required = true
        )
        if (f.type == DisputeType.CANCELLATION || f.type == DisputeType.OTHER) {
            NumberField(
                if (f.type == DisputeType.OTHER) tr("Order number (optional)") else tr("Order number"), f.orderId,
                { change(f.copy(orderId = it, errors = f.errors - "orderId")) }, error = f.errors["orderId"],
                required = f.type == DisputeType.CANCELLATION, integer = true, hint = tr("The number shown as # on the order.")
            )
        }
        if (f.type == DisputeType.LISTING || f.type == DisputeType.OTHER) {
            NumberField(
                if (f.type == DisputeType.OTHER) tr("Listing number (optional)") else tr("Listing number"), f.listingId,
                { change(f.copy(listingId = it, errors = f.errors - "listingId")) }, error = f.errors["listingId"],
                required = f.type == DisputeType.LISTING, integer = true
            )
        }
        TextAreaField(tr("What happened?"), f.description, { change(f.copy(description = it, errors = f.errors - "description")) },
            error = f.errors["description"], required = true, maxLength = 4000, rows = 4)
        PhotoKeysEditor(tr("Evidence"), f.keys, FilePurpose.EVIDENCE, 10, { change(f.copy(keys = it)) }, accept = ACCEPT_IMAGES_PDF)
    }
}

/** One dispute: what it's about, its outcome, and the evidence both sides added. */
data class DisputeDetailScreen(val disputeId: Long) : Screen {
    override val key: ScreenKey get() = "DisputeDetailScreen-$disputeId"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<DisputeDetailViewModel> { parametersOf(disputeId) }
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow
        val dispute = state.dispute.getSuccessDataOrNull()
        val canAdd = dispute != null && (dispute.status == DisputeStatus.OPEN || dispute.status == DisputeStatus.UNDER_REVIEW)

        Page(
            dispute?.let { tr("{0} dispute", it.type.label) } ?: tr("Dispute #{0}", disputeId),
            subtitle = dispute?.let { tr("Dispute #{0}", it.id) },
            back = true,
            actions = if (canAdd) {
                { PrimaryButton(tr("Add evidence"), icon = Icons.PLUS) { vm.onEvent(DisputeDetailEvent.AddEvidence) } }
            } else null
        ) {
            StateView(state.dispute, onRetry = { vm.onEvent(DisputeDetailEvent.Refresh) }) { d ->
                Div(attrs = { cls("stack-lg") }) {
                    Sheet(tr("Case")) {
                        Div(attrs = { cls("stack") }) {
                            Div(attrs = { cls("row-tight") }) { Tag(d.status.label, d.status.tone) }
                            Muted(statusNote(d.status))
                            P(attrs = { cls("prose") }) { Text(d.description) }
                            KeyValues(
                                listOf(
                                    tr("Type") to d.type.label,
                                    tr("Opened by") to d.openedByRole.takeIf { it != PartyRole.UNKNOWN }?.label,
                                    tr("Opened") to d.createdAt?.let { formatDateTime(it) },
                                    tr("Request") to d.requestId?.let { "#$it" },
                                    tr("Warranty claim") to d.warrantyClaimId?.let { "#$it" }
                                )
                            )
                            if (d.orderId != null || d.listingId != null) Div(attrs = { cls("row-tight") }) {
                                d.orderId?.let { id -> SecondaryButton(tr("Open order #{0}", id), icon = Icons.PACKAGE, small = true) { navigator.push(OrderDetailScreen(id)) } }
                                d.listingId?.let { id -> SecondaryButton(tr("Open listing #{0}", id), icon = Icons.TAG, small = true) { navigator.push(ListingDetailScreen(id)) } }
                            }
                        }
                    }

                    if (d.outcome != null || d.resolutionNote != null || d.finalAmount != null || d.resolvedAt != null) {
                        Sheet(tr("Decision")) {
                            KeyValues(
                                listOf(
                                    tr("Outcome") to d.outcome?.let { tr(it.lowercase().replace('_', ' ').replaceFirstChar { c -> c.uppercase() }) },
                                    tr("Note from WaDii") to d.resolutionNote,
                                    tr("Final amount") to d.finalAmount?.let { formatMoney(it) },
                                    tr("Decided") to d.resolvedAt?.let { formatDateTime(it) }
                                )
                            )
                        }
                    }

                    Sheet(tr("Evidence")) {
                        if (d.evidence.isEmpty()) {
                            Muted(if (canAdd) tr("No evidence yet. Add photos, receipts or a note that supports your side.") else tr("No evidence was added."))
                        } else EvidenceList(d)
                    }
                }
            }
        }

        state.form?.let { f -> EvidenceDialog(f, vm) }
    }
}

@Composable
private fun EvidenceList(d: Dispute) {
    val me = Session.user?.id
    Div(attrs = { cls("stack") }) {
        Timeline(d.evidence.sortedBy { it.createdAt.orEmpty() }.map { e ->
            val who = when (e.byUserId) {
                null -> tr("Unknown")
                me -> tr("You")
                d.openedByUserId -> tr("Person who opened the dispute")
                else -> tr("Another participant")
            }
            (e.note?.takeIf { it.isNotBlank() } ?: tr("File attached")) to listOfNotNull(who, e.createdAt?.let { formatDateTime(it) }).joinToString(" · ")
        })
        val files = d.evidence.mapNotNull { it.fileKey }
        if (files.isNotEmpty()) Div(attrs = { cls("thumbs") }) {
            files.forEachIndexed { i, key ->
                PrivateFileLink(key, tr("Evidence file {0}", i + 1), contentType = if (key.endsWith(".pdf")) "application/pdf" else null)
            }
        }
    }
}

@Composable
private fun EvidenceDialog(f: EvidenceForm, vm: DisputeDetailViewModel) {
    val change: (EvidenceForm) -> Unit = { vm.onEvent(DisputeDetailEvent.FormChanged(it)) }
    val close = { vm.onEvent(DisputeDetailEvent.CloseForm) }
    Dialog(tr("Add evidence"), onClose = close, footer = {
        SecondaryButton(tr("Cancel"), enabled = !f.saving, onClick = close)
        Btn(tr("Add evidence"), BtnKind.PRIMARY, loading = f.saving) { vm.onEvent(DisputeDetailEvent.Submit) }
    }) {
        f.errors["form"]?.let { AlertBox(it, Tone.BAD) }
        TextAreaField(tr("Note"), f.note, { change(f.copy(note = it, errors = f.errors - "note")) }, error = f.errors["note"], maxLength = 4000, rows = 4,
            hint = tr("Everyone in this dispute and WaDii can see it."))
        if (f.fileKey != null) {
            Div(attrs = { cls("row-tight") }) {
                PrivateFileLink(f.fileKey, tr("Attached file"), f.fileType)
                QuietButton(tr("Remove file"), icon = Icons.X, small = true) { change(f.copy(fileKey = null, fileType = null)) }
            }
        } else {
            FileUploadButton(tr("Attach a photo or PDF"), purpose = FilePurpose.EVIDENCE, accept = ACCEPT_IMAGES_PDF) { ref ->
                change(f.copy(fileKey = ref.key, fileType = ref.contentType, errors = f.errors - "note" - "fileKey"))
            }
        }
        f.errors["fileKey"]?.let { AlertBox(it, Tone.BAD) }
    }
}

private fun relatedLabel(d: Dispute): String = when {
    d.orderId != null -> tr("Order #{0}", d.orderId)
    d.listingId != null -> tr("Listing #{0}", d.listingId)
    d.warrantyClaimId != null -> tr("Warranty claim #{0}", d.warrantyClaimId)
    else -> ""
}

private fun statusNote(s: DisputeStatus): String = when (s) {
    DisputeStatus.OPEN -> tr("Waiting for WaDii to pick it up. You can still add evidence.")
    DisputeStatus.UNDER_REVIEW -> tr("WaDii is reviewing it. You can still add evidence.")
    DisputeStatus.RESOLVED -> tr("WaDii decided this dispute.")
    DisputeStatus.REJECTED -> tr("WaDii closed this dispute without changes.")
    DisputeStatus.UNKNOWN -> ""
}
