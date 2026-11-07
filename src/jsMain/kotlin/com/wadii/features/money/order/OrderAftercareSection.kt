package com.wadii.features.money.order

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.formatDate
import com.wadii.domain.money.*
import com.wadii.domain.shared.OrderRef
import com.wadii.domain.shared.OrderStatus
import com.wadii.features.money.components.*
import com.wadii.features.money.disputes.DisputeDetailScreen
import com.wadii.features.money.refunds.RefundDetailScreen
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*
import org.koin.compose.koinInject

/** Warranty, warranty claims and product returns of a completed order (§15). */
class OrderAftercareModel(
    private val orderId: Long,
    private val repo: AftercareRepository,
    scope: CoroutineScope,
    onChanged: () -> Unit
) : SectionModel(scope, onChanged) {
    var warranty by mutableStateOf<RequestState<Warranty>>(RequestState.Idle)
        private set
    var claims by mutableStateOf<RequestState<List<WarrantyClaim>>>(RequestState.Idle)
        private set
    var returns by mutableStateOf<RequestState<List<ReturnRequest>>>(RequestState.Idle)
        private set

    fun load() { scope.launch { reload() } }

    override suspend fun reload() {
        if (warranty !is RequestState.Success) warranty = RequestState.Loading
        if (claims !is RequestState.Success) claims = RequestState.Loading
        if (returns !is RequestState.Success) returns = RequestState.Loading
        warranty = repo.warranty(orderId)
        claims = repo.claims(orderId)
        returns = repo.returns(orderId)
    }

    fun fileClaim(description: String, done: (Boolean) -> Unit) =
        mutate(tr("Warranty claim sent to the provider"), { repo.fileClaim(orderId, description) }, done)
    fun decideClaim(id: Long, accept: Boolean, response: String?) =
        mutate(if (accept) tr("Claim accepted") else tr("Claim rejected"), { repo.decideClaim(id, accept, response) })
    fun resolveClaim(id: Long) = mutate(tr("Claim marked as resolved"), { repo.resolveClaim(id) })
    fun escalateClaim(id: Long) = mutate(tr("Claim escalated. WaDii support opened a warranty dispute."), { repo.escalateClaim(id) })

    fun requestReturn(description: String, done: (Boolean) -> Unit) =
        mutate(tr("Return requested. The provider reviews it."), { repo.requestReturn(orderId, description) }, done)
    fun decideReturn(id: Long, approve: Boolean, note: String?) =
        mutate(if (approve) tr("Return approved") else tr("Return rejected"), { repo.decideReturn(id, approve, note) })
    fun markReceived(id: Long, refundAmount: Double?, done: (Boolean) -> Unit) =
        mutate(if (refundAmount != null) tr("Return received. The refund was created.") else tr("Return received"), { repo.markReturnReceived(id, refundAmount) }, done)
    fun closeReturn(id: Long) = mutate(tr("Return closed"), { repo.closeReturn(id) })
}

/** Warranty and returns of a completed order (owner: money feature). */
@Composable
fun OrderAftercareSection(order: OrderRef, onOrderChanged: () -> Unit) {
    val side = MoneySide.of(order)
    if (side == MoneySide.NONE || order.status != OrderStatus.COMPLETED) return
    val repo = koinInject<AftercareRepository>()
    val scope = rememberCoroutineScope()
    val changed by rememberUpdatedState(onOrderChanged)
    val model = remember(order.id) { OrderAftercareModel(order.id, repo, scope) { changed() } }
    LaunchedEffect(order.id) { model.load() }

    Div(attrs = { classes("space-y-4") }) {
        WarrantyBlock(side, model)
        ReturnsBlock(side, model)
    }
}

@Composable
private fun WarrantyBlock(side: MoneySide, model: OrderAftercareModel) {
    val navigator = LocalNavigator.currentOrThrow
    var claimOpen by remember { mutableStateOf(false) }
    var deciding by remember { mutableStateOf<Pair<WarrantyClaim, Boolean>?>(null) }
    var escalating by remember { mutableStateOf<WarrantyClaim?>(null) }
    var resolving by remember { mutableStateOf<WarrantyClaim?>(null) }
    val w = (model.warranty as? RequestState.Success)?.data

    MoneyBlock(tr("Warranty"), Icons.SHIELD_CHECK, trailing = if (side == MoneySide.CUSTOMER && w?.validToday == true) {
        { SecondaryButton(tr("File a claim"), icon = Icons.PLUS, disabled = model.busy) { claimOpen = true } }
    } else null) {
        when (val ws = model.warranty) {
            is RequestState.Success -> {
                val wd = ws.data
                Div(attrs = { classes("flex", "flex-wrap", "items-center", "justify-between", "gap-2", "mb-2") }) {
                    P(attrs = { classes("text-sm", "text-heading") }) { Text(tr("{0} to {1}", formatDate(wd.startDate), formatDate(wd.endDate))) }
                    StatusPill(wd.status.label, wd.status.tone)
                }
                wd.terms?.takeIf { it.isNotBlank() }?.let { P(attrs = { classes("text-sm", "text-body", "whitespace-pre-line") }) { Text(it) } }
                if (!wd.validToday) Hint(tr("Claims can't be filed any more on this warranty."))
            }
            is RequestState.Error ->
                if (ws.apiCode == "WARRANTY_NOT_FOUND") Hint(tr("This order has no warranty: the provider's warranty policy didn't include one."))
                else ErrorPanel(ws) { model.load() }
            else -> LoadingSkeletons(1, "h-16")
        }

        val claims = (model.claims as? RequestState.Success)?.data.orEmpty()
        if (claims.isNotEmpty()) Div(attrs = { classes("mt-4", "space-y-3") }) {
            P(attrs = { classes("text-sm", "font-semibold", "text-heading") }) { Text(tr("Claims")) }
            claims.forEach { c ->
                Div(attrs = { classes("border", "border-default", "rounded-neu-base", "p-3", "space-y-2") }) {
                    Div(attrs = { classes("flex", "items-start", "justify-between", "gap-3") }) {
                        Div(attrs = { classes("min-w-0") }) {
                            P(attrs = { classes("text-sm", "text-heading", "break-words") }) { Text(c.description) }
                            MetaLine(tr("Claim #{0}", c.id), dateOrNull(c.createdAt), c.decidedAt?.let { tr("decided {0}", dateOrNull(it)) })
                            c.providerResponse?.let { P(attrs = { classes("text-sm", "text-body-subtle", "mt-1") }) { Text(tr("Provider: {0}", it)) } }
                        }
                        StatusPill(c.status.label, c.status.tone)
                    }
                    Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                        if (side == MoneySide.PROVIDER && c.status == ClaimStatus.SUBMITTED) {
                            SuccessButton(tr("Accept"), icon = Icons.CHECK, disabled = model.busy) { deciding = c to true }
                            SecondaryButton(tr("Reject"), disabled = model.busy) { deciding = c to false }
                        }
                        if (side == MoneySide.PROVIDER && c.status == ClaimStatus.ACCEPTED) {
                            PrimaryButton(tr("Mark as resolved"), icon = Icons.CHECK_CIRCLE, loading = model.busy) { resolving = c }
                        }
                        if (side == MoneySide.CUSTOMER && c.status.escalatable) {
                            GhostButton(tr("Escalate to a dispute"), icon = Icons.SCALE, disabled = model.busy) { escalating = c }
                        }
                        c.disputeId?.let { id -> GhostButton(tr("Open dispute #{0}", id), icon = Icons.ARROW_RIGHT) { navigator.push(DisputeDetailScreen(id)) } }
                    }
                }
            }
        } else if (model.claims is RequestState.Error) {
            Div(attrs = { classes("mt-3") }) { ErrorPanel(model.claims as RequestState.Error) { model.load() } }
        }
    }

    DescriptionDialog(claimOpen, tr("File a warranty claim"), tr("Describe the problem. The provider accepts or rejects the claim; you can escalate it to WaDii support."),
        tr("What's wrong"), tr("Send claim"), model.busy, onSubmit = { model.fileClaim(it) { ok -> if (ok) claimOpen = false } }, onDismiss = { claimOpen = false })
    deciding?.let { (c, accept) ->
        ReasonDialog(true, if (accept) tr("Accept this claim?") else tr("Reject this claim?"),
            if (accept) tr("Accepting means you'll fix it under warranty. Mark it resolved when done.") else tr("The customer can escalate a rejected claim to WaDii support."),
            tr("Response to the customer"), if (accept) tr("Accept claim") else tr("Reject claim"), required = !accept, danger = !accept,
            onConfirm = { deciding = null; model.decideClaim(c.id, accept, it.ifBlank { null }) }, onDismiss = { deciding = null })
    }
    escalating?.let { c ->
        ConfirmDialog(true, tr("Escalate to WaDii support?"), tr("A warranty dispute opens with your claim. Only one warranty dispute can be open on an order."),
            tr("Escalate"), onConfirm = { escalating = null; model.escalateClaim(c.id) }, onDismiss = { escalating = null })
    }
    resolving?.let { c ->
        ConfirmDialog(true, tr("Mark the claim as resolved?"), tr("Do this once the problem is fixed."), tr("Mark resolved"),
            onConfirm = { resolving = null; model.resolveClaim(c.id) }, onDismiss = { resolving = null })
    }
}

@Composable
private fun ReturnsBlock(side: MoneySide, model: OrderAftercareModel) {
    val navigator = LocalNavigator.currentOrThrow
    var requestOpen by remember { mutableStateOf(false) }
    var deciding by remember { mutableStateOf<Pair<ReturnRequest, Boolean>?>(null) }
    var receiving by remember { mutableStateOf<ReturnRequest?>(null) }
    var closing by remember { mutableStateOf<ReturnRequest?>(null) }

    MoneyBlock(tr("Returns"), Icons.PACKAGE_RETURN, trailing = if (side == MoneySide.CUSTOMER) {
        { SecondaryButton(tr("Request a return"), icon = Icons.PACKAGE_RETURN, disabled = model.busy) { requestOpen = true } }
    } else null) {
        StateView(model.returns, onRetry = { model.load() }, skeleton = { LoadingSkeletons(1, "h-16") }) { list ->
            if (list.isEmpty()) Hint(if (side == MoneySide.CUSTOMER) tr("Need to send parts back? Request a return inside the provider's return window. A return and a refund are separate.") else tr("No returns on this order."))
            else Div(attrs = { classes("space-y-3") }) {
                list.forEach { r ->
                    Div(attrs = { classes("border", "border-default", "rounded-neu-base", "p-3", "space-y-2") }) {
                        Div(attrs = { classes("flex", "items-start", "justify-between", "gap-3") }) {
                            Div(attrs = { classes("min-w-0") }) {
                                P(attrs = { classes("text-sm", "text-heading", "break-words") }) { Text(r.description) }
                                MetaLine(tr("Return #{0}", r.id), dateOrNull(r.createdAt), r.decidedAt?.let { tr("decided {0}", dateOrNull(it)) })
                                r.decisionNote?.let { P(attrs = { classes("text-sm", "text-body-subtle", "mt-1") }) { Text(tr("Note: {0}", it)) } }
                            }
                            StatusPill(r.status.label, r.status.tone)
                        }
                        Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                            if (side == MoneySide.PROVIDER) {
                                if (r.status == ReturnStatus.REQUESTED) {
                                    SuccessButton(tr("Approve"), icon = Icons.CHECK, disabled = model.busy) { deciding = r to true }
                                    SecondaryButton(tr("Reject"), disabled = model.busy) { deciding = r to false }
                                }
                                if (r.status == ReturnStatus.APPROVED) PrimaryButton(tr("Items received"), icon = Icons.PACKAGE, loading = model.busy) { receiving = r }
                                if (r.status.closable) GhostButton(tr("Close"), icon = Icons.X, disabled = model.busy) { closing = r }
                            }
                            r.refundId?.let { id -> GhostButton(tr("Refund #{0}", id), icon = Icons.ARROW_RIGHT) { navigator.push(RefundDetailScreen(id)) } }
                        }
                    }
                }
            }
        }
    }

    DescriptionDialog(requestOpen, tr("Request a return"), tr("Say which items you want to return and why. Whether money comes back is decided separately."),
        tr("Items and reason"), tr("Request return"), model.busy, onSubmit = { model.requestReturn(it) { ok -> if (ok) requestOpen = false } }, onDismiss = { requestOpen = false })
    deciding?.let { (r, approve) ->
        ReasonDialog(true, if (approve) tr("Approve this return?") else tr("Reject this return?"),
            if (approve) tr("The customer sends the items back. Mark them received when they arrive.") else tr("The customer is told the return was rejected."),
            tr("Note to the customer"), if (approve) tr("Approve return") else tr("Reject return"), required = false, danger = !approve,
            onConfirm = { deciding = null; model.decideReturn(r.id, approve, it.ifBlank { null }) }, onDismiss = { deciding = null })
    }
    receiving?.let { r -> ReceivedDialog(model.busy, onSubmit = { amount -> model.markReceived(r.id, amount) { ok -> if (ok) receiving = null } }, onDismiss = { receiving = null }) }
    closing?.let { r ->
        ConfirmDialog(true, tr("Close this return?"), tr("Closing ends the return. It can't be reopened."), tr("Close return"),
            onConfirm = { closing = null; model.closeReturn(r.id) }, onDismiss = { closing = null })
    }
}

@Composable
private fun DescriptionDialog(open: Boolean, title: String, body: String, label: String, confirm: String, busy: Boolean, onSubmit: (String) -> Unit, onDismiss: () -> Unit) {
    if (!open) return
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Modal(open = true, title = title, variant = ModalVariant.Form, onDismiss = { if (!busy) onDismiss() }, footer = {
        SecondaryButton(tr("Back"), disabled = busy, onClick = onDismiss)
        PrimaryButton(confirm, loading = busy) { if (text.isBlank()) error = tr("Please describe it.") else onSubmit(text) }
    }) {
        Hint(body)
        TextArea(label, text, rows = 4, required = true, error = error) { text = it; error = null }
    }
}

@Composable
private fun ReceivedDialog(busy: Boolean, onSubmit: (Double?) -> Unit, onDismiss: () -> Unit) {
    var withRefund by remember { mutableStateOf(false) }
    var amount by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    Modal(open = true, title = tr("Items received"), variant = ModalVariant.Form, onDismiss = { if (!busy) onDismiss() }, footer = {
        SecondaryButton(tr("Back"), disabled = busy, onClick = onDismiss)
        PrimaryButton(tr("Confirm received"), loading = busy) {
            if (!withRefund) onSubmit(null)
            else parseAmount(amount)?.let(onSubmit) ?: run { error = tr("Enter an amount above 0.") }
        }
    }) {
        Hint(tr("Confirm the items came back. You can also refund part of the payment; the refund is recorded separately and must be marked as sent."))
        Toggle("return-refund", withRefund, { withRefund = it }, label = tr("Refund money for this return"))
        if (withRefund) InputField(tr("Refund amount"), amount, "0.00", type = "number", required = true, error = error) { amount = it; error = null }
    }
}
