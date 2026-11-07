package com.wadii.features.warranty

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import cafe.adriel.voyager.core.screen.Screen
import cafe.adriel.voyager.core.screen.ScreenKey
import cafe.adriel.voyager.koin.koinScreenModel
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatDate
import com.wadii.core.formatDateTime
import com.wadii.core.i18n.tr
import com.wadii.domain.catalog.Catalog
import com.wadii.domain.shared.FilePurpose
import com.wadii.domain.shared.WarrantyClaim
import com.wadii.domain.shared.WarrantyClaimStatus
import com.wadii.domain.warranty.WarrantyView
import com.wadii.features.disputes.DisputeDetailScreen
import com.wadii.features.orders.OrderDetailScreen
import com.wadii.features.orders.OrdersScreen
import com.wadii.ui.AlertBox
import com.wadii.ui.Btn
import com.wadii.ui.BtnKind
import com.wadii.ui.ConfirmDialog
import com.wadii.ui.Dialog
import com.wadii.ui.EmptyState
import com.wadii.ui.Icons
import com.wadii.ui.KeyValues
import com.wadii.ui.Page
import com.wadii.ui.PagedView
import com.wadii.ui.PhotoKeysEditor
import com.wadii.ui.PrivateGallery
import com.wadii.ui.QuietButton
import com.wadii.ui.SecondaryButton
import com.wadii.ui.Segmented
import com.wadii.ui.StateView
import com.wadii.ui.Tabs
import com.wadii.ui.Tag
import com.wadii.ui.TextAreaField
import com.wadii.ui.Ticket
import com.wadii.ui.TicketHead
import com.wadii.ui.TicketList
import com.wadii.ui.Tone
import com.wadii.ui.cls
import org.jetbrains.compose.web.dom.Div
import org.jetbrains.compose.web.dom.P
import org.jetbrains.compose.web.dom.Span
import org.jetbrains.compose.web.dom.Text
import org.koin.core.parameter.parametersOf

/** Warranties and warranty claims (API_V1 §9) of the customer, or of the provider when [asProvider]. */
data class WarrantiesScreen(val asProvider: Boolean = false) : Screen {
    override val key: ScreenKey get() = "WarrantiesScreen-$asProvider"

    @Composable
    override fun Content() {
        val vm = koinScreenModel<WarrantiesViewModel> { parametersOf(asProvider) }
        val state by vm.state.collectAsState()
        val navigator = LocalNavigator.currentOrThrow

        LaunchedEffect(state.openDispute) {
            state.openDispute?.let { id ->
                vm.onEvent(WarrantiesEvent.DisputeShown)
                navigator.push(DisputeDetailScreen(id))
            }
        }

        Page(
            tr("Warranty"),
            subtitle = if (asProvider) tr("Warranties on the work you completed, and the claims customers made on them.")
            else tr("Warranties on completed services. If a covered problem comes back, make a claim to the provider.")
        ) {
            Tabs(
                listOf(WarrantyTab.WARRANTIES.name to tr("Warranties"), WarrantyTab.CLAIMS.name to tr("Claims")),
                state.tab.name
            ) { v -> vm.onEvent(WarrantiesEvent.SelectTab(if (v == WarrantyTab.CLAIMS.name) WarrantyTab.CLAIMS else WarrantyTab.WARRANTIES)) }

            when (state.tab) {
                WarrantyTab.WARRANTIES -> StateView(state.warranties, onRetry = { vm.onEvent(WarrantiesEvent.Refresh) }) { list ->
                    if (list.isEmpty()) {
                        if (asProvider) EmptyState(tr("No warranties yet"), tr("A warranty starts when the customer confirms a job you offered with a warranty."), Icons.SHIELD)
                        else EmptyState(tr("No warranties yet"), tr("A warranty starts when you confirm a completed service that came with one."), Icons.SHIELD) {
                            SecondaryButton(tr("See my orders"), icon = Icons.PACKAGE) { navigator.push(OrdersScreen()) }
                        }
                    } else TicketList {
                        list.sortedByDescending { it.active }.forEach { w -> WarrantyRow(w, asProvider, vm) { id -> navigator.push(OrderDetailScreen(id)) } }
                    }
                }
                WarrantyTab.CLAIMS -> PagedView(state.claims, onRetry = { vm.onEvent(WarrantiesEvent.Refresh) }, onMore = { vm.onEvent(WarrantiesEvent.MoreClaims) }, empty = {
                    if (asProvider) EmptyState(tr("No claims"), tr("When a customer claims under one of your warranties, it shows here for you to answer."), Icons.CLIPBOARD)
                    else EmptyState(tr("No claims"), tr("Make a claim from an active warranty if a covered problem comes back."), Icons.CLIPBOARD) {
                        SecondaryButton(tr("See my warranties")) { vm.onEvent(WarrantiesEvent.SelectTab(WarrantyTab.WARRANTIES)) }
                    }
                }) { claims ->
                    TicketList { claims.forEach { c -> ClaimRow(c, asProvider, vm, openDispute = { id -> navigator.push(DisputeDetailScreen(id)) }) { id -> navigator.push(OrderDetailScreen(id)) } } }
                }
            }
        }

        Dialogs(state, vm)
    }
}

@Composable
private fun WarrantyRow(w: WarrantyView, asProvider: Boolean, vm: WarrantiesViewModel, openOrder: (Long) -> Unit) {
    val title = w.category?.name ?: w.categoryCode.takeIf { it.isNotBlank() }?.let { Catalog.categoryName(it) } ?: tr("Warranty #{0}", w.id)
    Ticket(if (w.active) Tone.OK else Tone.MUTED) {
        TicketHead(
            title,
            tag = { if (w.active) Tag(tr("Active"), Tone.OK) else Tag(tr("Ended"), Tone.MUTED) },
            meta = listOf(
                w.providerName,
                listOfNotNull(w.durationDays?.let { tr("{0} days", it) }, w.coverage?.label).joinToString(", "),
                w.endsAt?.let { if (w.active) tr("Covered until {0}", formatDate(it)) else tr("Ended {0}", formatDate(it)) }.orEmpty()
            )
        )
        KeyValues(listOf(tr("Excludes") to w.exclusions, tr("Conditions") to w.conditions, tr("Started") to w.startsAt?.let { formatDate(it) }))
        Div(attrs = { cls("row-tight") }) {
            if (!asProvider && w.active) SecondaryButton(tr("Make a claim"), icon = Icons.SHIELD_CHECK, small = true) { vm.onEvent(WarrantiesEvent.StartClaim(w)) }
            w.orderId?.let { id -> QuietButton(tr("View order"), icon = Icons.ARROW_RIGHT, small = true) { openOrder(id) } }
        }
    }
}

@Composable
private fun ClaimRow(c: WarrantyClaim, asProvider: Boolean, vm: WarrantiesViewModel, openDispute: (Long) -> Unit, openOrder: (Long) -> Unit) {
    Ticket(c.status.tone) {
        TicketHead(
            tr("Claim #{0}", c.id),
            tag = { Tag(c.status.label, c.status.tone) },
            meta = listOf(
                c.createdAt?.let { tr("Made {0}", formatDateTime(it)) }.orEmpty(),
                c.respondedAt?.let { tr("Answered {0}", formatDateTime(it)) }.orEmpty(),
                c.orderId?.let { tr("Order #{0}", it) }.orEmpty()
            )
        )
        P(attrs = { cls("prose", "small") }) { Text(c.description) }
        PrivateGallery(c.evidenceKeys, tr("Claim evidence"))
        c.providerNote?.takeIf { it.isNotBlank() }?.let { KeyValues(listOf(tr("Provider's note") to it)) }
        Div(attrs = { cls("row-tight") }) {
            if (asProvider && c.status == WarrantyClaimStatus.OPEN) {
                SecondaryButton(tr("Respond"), icon = Icons.PENCIL, small = true) { vm.onEvent(WarrantiesEvent.StartRespond(c)) }
            }
            if (!asProvider && c.status == WarrantyClaimStatus.ACCEPTED) {
                SecondaryButton(tr("Mark resolved"), icon = Icons.CHECK, small = true) { vm.onEvent(WarrantiesEvent.AskResolve(c)) }
            }
            if (!asProvider && (c.status == WarrantyClaimStatus.ACCEPTED || c.status == WarrantyClaimStatus.REJECTED)) {
                Btn(tr("Escalate to WaDii"), BtnKind.DANGER, icon = Icons.FLAG, small = true) { vm.onEvent(WarrantiesEvent.StartEscalate(c)) }
            }
            c.disputeId?.let { id -> QuietButton(tr("View dispute"), icon = Icons.FLAG, small = true) { openDispute(id) } }
            c.orderId?.let { id -> QuietButton(tr("View order"), icon = Icons.ARROW_RIGHT, small = true) { openOrder(id) } }
        }
    }
}

@Composable
private fun Dialogs(state: WarrantiesState, vm: WarrantiesViewModel) {
    val close = { vm.onEvent(WarrantiesEvent.CloseForms) }

    state.claimForm?.let { f ->
        Dialog(tr("Make a warranty claim"), onClose = close, footer = {
            SecondaryButton(tr("Cancel"), enabled = !state.busy, onClick = close)
            Btn(tr("Send claim"), BtnKind.PRIMARY, loading = state.busy) { vm.onEvent(WarrantiesEvent.Submit) }
        }) {
            AlertBox(tr("The provider accepts or rejects the claim. If you disagree with the answer, you can escalate it to WaDii."), Tone.INFO)
            TextAreaField(tr("What's the problem?"), f.description, { vm.onEvent(WarrantiesEvent.ClaimChanged(f.copy(description = it, errors = f.errors - "description"))) },
                error = f.errors["description"], required = true, maxLength = 4000, rows = 4)
            PhotoKeysEditor(tr("Evidence photos"), f.keys, FilePurpose.EVIDENCE, 10, { vm.onEvent(WarrantiesEvent.ClaimChanged(f.copy(keys = it))) })
        }
    }

    state.respondForm?.let { f ->
        Dialog(tr("Respond to claim #{0}", f.claim.id), onClose = close, footer = {
            SecondaryButton(tr("Cancel"), enabled = !state.busy, onClick = close)
            Btn(
                when (f.accept) { true -> tr("Accept claim"); false -> tr("Reject claim"); null -> tr("Send answer") },
                if (f.accept == false) BtnKind.DANGER_SOLID else BtnKind.PRIMARY, loading = state.busy
            ) { vm.onEvent(WarrantiesEvent.Submit) }
        }) {
            P(attrs = { cls("prose", "small") }) { Text(f.claim.description) }
            PrivateGallery(f.claim.evidenceKeys, tr("Claim evidence"))
            Div(attrs = { cls("stack-sm") }) {
                Span(attrs = { cls("label") }) { Text(tr("Your answer")) }
                Segmented(
                    tr("Your answer"),
                    listOf("yes" to tr("Accept"), "no" to tr("Reject")),
                    when (f.accept) { true -> "yes"; false -> "no"; null -> "" }
                ) { v -> vm.onEvent(WarrantiesEvent.RespondChanged(f.copy(accept = v == "yes", errors = f.errors - "accept"))) }
                f.errors["accept"]?.let { Span(attrs = { cls("err") }) { Text(it) } }
            }
            TextAreaField(
                tr("Note for the customer"), f.note, { vm.onEvent(WarrantiesEvent.RespondChanged(f.copy(note = it, errors = f.errors - "note"))) },
                error = f.errors["note"], required = true, maxLength = 2000, rows = 3,
                hint = if (f.accept == false) tr("Say why it isn't covered. The customer can escalate to WaDii.") else tr("Say when and how you'll fix it.")
            )
        }
    }

    state.escalateForm?.let { f ->
        Dialog(tr("Escalate claim #{0} to WaDii", f.claim.id), onClose = close, footer = {
            SecondaryButton(tr("Cancel"), enabled = !state.busy, onClick = close)
            Btn(tr("Escalate to WaDii"), BtnKind.DANGER_SOLID, loading = state.busy) { vm.onEvent(WarrantiesEvent.Submit) }
        }) {
            AlertBox(tr("This opens a warranty dispute. WaDii reviews the claim, the provider's answer and your evidence."), Tone.WARN)
            TextAreaField(tr("What's wrong?"), f.description, { vm.onEvent(WarrantiesEvent.EscalateChanged(f.copy(description = it, errors = f.errors - "description"))) },
                error = f.errors["description"], required = true, maxLength = 4000, rows = 4)
        }
    }

    state.resolving?.let { c ->
        ConfirmDialog(
            tr("Mark claim #{0} resolved?", c.id),
            tr("Do this once the provider has fixed the problem. The claim closes."),
            tr("Mark resolved"), busy = state.busy,
            onConfirm = { vm.onEvent(WarrantiesEvent.Submit) }, onCancel = { vm.onEvent(WarrantiesEvent.AskResolve(null)) }
        )
    }
}
