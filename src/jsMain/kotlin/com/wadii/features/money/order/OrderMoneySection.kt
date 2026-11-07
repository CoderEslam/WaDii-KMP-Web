package com.wadii.features.money.order

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import cafe.adriel.voyager.navigator.LocalNavigator
import cafe.adriel.voyager.navigator.currentOrThrow
import com.wadii.core.UploadFile
import com.wadii.core.formatMoney
import com.wadii.core.network.ErrorCodes
import com.wadii.domain.money.*
import com.wadii.domain.shared.OrderRef
import com.wadii.domain.shared.OrderStatus
import com.wadii.features.money.components.*
import com.wadii.features.money.payments.PaymentDetailScreen
import com.wadii.ui.*
import com.wadii.utils.RequestState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.web.dom.*
import org.koin.compose.koinInject

/** Everything money on one order: financials, payments, charges, refunds, invoice. */
class OrderMoneyModel(
    private val orderId: Long,
    private val repo: PaymentsRepository,
    private val disputes: DisputesRepository,
    scope: CoroutineScope,
    onChanged: () -> Unit
) : SectionModel(scope, onChanged) {
    var financials by mutableStateOf<RequestState<OrderFinancials>>(RequestState.Idle)
        private set
    var charges by mutableStateOf<RequestState<List<Charge>>>(RequestState.Idle)
        private set
    var invoice by mutableStateOf<RequestState<Invoice>>(RequestState.Idle)
        private set
    var uploadStatus by mutableStateOf<UploadStatus>(UploadStatus.Idle)
        private set
    private var withInvoice = false

    fun load(completed: Boolean) {
        withInvoice = completed
        scope.launch { reload() }
    }

    override suspend fun reload() {
        if (financials !is RequestState.Success) financials = RequestState.Loading
        financials = repo.financials(orderId)
        if (charges !is RequestState.Success) charges = RequestState.Loading
        charges = repo.charges(orderId)
        if (withInvoice) {
            if (invoice !is RequestState.Success) invoice = RequestState.Loading
            invoice = repo.invoice(orderId)
        }
    }

    fun payment(paymentId: Long, action: PaymentAction) {
        if (action is PaymentAction.UploadProof) uploadStatus = UploadStatus.Uploading
        mutate(action.successMessage(), { repo.perform(paymentId, action) }) { ok ->
            if (action is PaymentAction.UploadProof) uploadStatus = if (ok) UploadStatus.Done else UploadStatus.Failed(tr("Upload failed. Try again."))
        }
    }

    fun requestCharge(amount: Double, reason: String, done: (Boolean) -> Unit) =
        mutate(tr("Charge sent to the customer for approval"), { repo.requestCharge(orderId, amount, reason) }, done)

    fun decideCharge(id: Long, approve: Boolean) =
        mutate(if (approve) tr("Charge approved. A payment for it is open.") else tr("Charge rejected"), { repo.decideCharge(id, approve) })

    fun cancelCharge(id: Long) = mutate(tr("Charge withdrawn"), { repo.cancelCharge(id) })

    fun requestRefund(paymentId: Long?, amount: Double, reason: String, done: (Boolean) -> Unit) =
        mutate(tr("Refund requested. The provider reviews it."), { repo.requestRefund(orderId, paymentId, amount, reason) }, done)

    fun decideRefund(id: Long, approve: Boolean, note: String?) =
        mutate(if (approve) tr("Refund approved. Send the money, then mark it as sent.") else tr("Refund rejected"), { repo.decideRefund(id, approve, note) })

    fun completeRefund(id: Long) = mutate(tr("Refund marked as sent"), { repo.completeRefund(id) })

    fun openDispute(draft: DisputeDraft, done: (Boolean) -> Unit) =
        mutate(tr("Dispute opened. WaDii support will review it."), { disputes.open(orderId, draft) }, done)
}

/** Payments, additional charges, refunds and invoice of one order (owner: money feature). */
@Composable
fun OrderMoneySection(order: OrderRef, onOrderChanged: () -> Unit) {
    val side = MoneySide.of(order)
    if (side == MoneySide.NONE) return
    if (order.acceptedProviderId == null && order.acceptedResponseId == null) {
        MoneyBlock(tr("Payment"), Icons.BANKNOTE) {
            Hint(if (order.status.isTerminal) tr("No offer was accepted on this order, so nothing was paid.") else tr("Payment opens once an offer is accepted."))
        }
        return
    }
    val repo = koinInject<PaymentsRepository>()
    val disputes = koinInject<DisputesRepository>()
    val scope = rememberCoroutineScope()
    val changed by rememberUpdatedState(onOrderChanged)
    val model = remember(order.id) { OrderMoneyModel(order.id, repo, disputes, scope) { changed() } }
    LaunchedEffect(order.id, order.status, order.providerMarkedDone) { model.load(order.status == OrderStatus.COMPLETED) }

    StateView(model.financials, onRetry = { model.load(order.status == OrderStatus.COMPLETED) }, skeleton = { LoadingSkeletons(2, "h-32") }) { f ->
        Div(attrs = { classes("space-y-4") }) {
            BreakdownBlock(f)
            PaymentsBlock(order, side, f, model)
            ChargesBlock(order, side, f, model)
            RefundsBlock(order, side, f, model)
            InvoiceBlock(order, model.invoice) { model.load(true) }
        }
    }
}

@Composable
internal fun BreakdownBlock(f: OrderFinancials) {
    MoneyBlock(tr("Money"), Icons.BANKNOTE) {
        KeyValue(tr("Accepted offer price"), formatMoney(f.acceptedPrice, f.currency))
        KeyValue(tr("Approved additional charges"), formatMoney(f.approvedCharges, f.currency))
        KeyValue(tr("Amount due"), formatMoney(f.amountDue, f.currency), strong = true)
        KeyValue(tr("Paid (confirmed)"), formatMoney(f.paid, f.currency), tone = if (f.paid > 0) Tone.Success else Tone.Neutral)
        if (f.refunded > 0) KeyValue(tr("Refunded"), formatMoney(f.refunded, f.currency))
        KeyValue(tr("Outstanding"), formatMoney(f.outstanding, f.currency), strong = true, tone = if (f.outstanding > 0) Tone.Danger else Tone.Success)
        if (f.outstanding > 0) Hint(tr("Work starts and completes only once the provider has confirmed everything due."))
    }
}

@Composable
private fun PaymentsBlock(order: OrderRef, side: MoneySide, f: OrderFinancials, model: OrderMoneyModel) {
    val navigator = LocalNavigator.currentOrThrow
    var disputeFor by remember { mutableStateOf<Long?>(null) }
    val payments = f.paymentsForDisplay
    val canOpenNew = f.activePayment == null && f.outstanding > 0
    MoneyBlock(tr("Payments"), Icons.WALLET) {
        if (payments.isEmpty()) {
            Hint(if (f.outstanding > 0) tr("A payment request appears here shortly.") else tr("No payments on this order."))
        } else {
            Div(attrs = { classes("space-y-3") }) {
                payments.forEachIndexed { i, p ->
                    // Newest active (or newest) payment fully open; history collapsed.
                    PaymentPanel(
                        payment = p, side = side, busy = model.busy, uploadStatus = model.uploadStatus,
                        canOpenNew = canOpenNew && i == payments.indexOfFirst { it.canPayAgain },
                        compact = i > 0,
                        onAction = { model.payment(p.id, it) },
                        onDispute = { disputeFor = p.id },
                        onOpen = { navigator.push(PaymentDetailScreen(p.id)) }
                    )
                }
            }
        }
    }
    OpenDisputeDialog(
        open = disputeFor != null, payments = f.payments, presetType = DisputeType.PAYMENT_DISPUTE, presetPaymentId = disputeFor,
        busy = model.busy, onSubmit = { draft -> model.openDispute(draft) { ok -> if (ok) disputeFor = null } }, onDismiss = { disputeFor = null }
    )
}

@Composable
private fun ChargesBlock(order: OrderRef, side: MoneySide, f: OrderFinancials, model: OrderMoneyModel) {
    val assigned = order.status == OrderStatus.ACCEPTED || order.status == OrderStatus.IN_PROGRESS
    var formOpen by remember { mutableStateOf(false) }
    var decide by remember { mutableStateOf<Pair<Charge, Boolean>?>(null) }
    var withdraw by remember { mutableStateOf<Charge?>(null) }
    val charges = (model.charges as? RequestState.Success)?.data.orEmpty()
    if (model.charges is RequestState.Success && charges.isEmpty() && !(side == MoneySide.PROVIDER && assigned)) return

    MoneyBlock(tr("Additional charges"), Icons.PLUS, trailing = if (side == MoneySide.PROVIDER && assigned) {
        { SecondaryButton(tr("Request a charge"), icon = Icons.PLUS, disabled = model.busy) { formOpen = true } }
    } else null) {
        Hint(tr("The accepted offer price never changes. Extra work is a separate charge the customer approves; approval opens a payment for the difference."))
        when (val state = model.charges) {
            is RequestState.Error -> ErrorPanel(state) { model.load(order.status == OrderStatus.COMPLETED) }
            is RequestState.Success -> {}
            else -> LoadingSkeletons(1, "h-16")
        }
        if (charges.isNotEmpty()) Div(attrs = { classes("mt-3", "divide-y", "divide-default") }) {
            charges.sortedByDescending { it.createdAt.orEmpty() }.forEach { c ->
                Div(attrs = { classes("py-3", "space-y-2") }) {
                    Div(attrs = { classes("flex", "items-start", "justify-between", "gap-3") }) {
                        Div(attrs = { classes("min-w-0") }) {
                            P(attrs = { classes("text-sm", "text-heading", "break-words") }) { Text(c.reason) }
                            MetaLine(tr("Requested {0}", dateOrNull(c.createdAt).orEmpty()), c.decidedAt?.let { tr("Decided {0}", dateOrNull(it)) })
                        }
                        Div(attrs = { classes("flex", "flex-col", "items-end", "gap-1", "shrink-0") }) {
                            Span(attrs = { classes("tnum", "font-semibold", "text-heading") }) { Text("+ " + formatMoney(c.amount, c.currency)) }
                            StatusPill(c.status.label, c.status.tone)
                        }
                    }
                    if (c.status == ChargeStatus.REQUESTED && assigned) {
                        Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                            if (side == MoneySide.CUSTOMER) {
                                SuccessButton(tr("Approve"), icon = Icons.CHECK, disabled = model.busy) { decide = c to true }
                                SecondaryButton(tr("Reject"), disabled = model.busy) { decide = c to false }
                            }
                            if (side == MoneySide.PROVIDER) GhostButton(tr("Withdraw"), icon = Icons.UNDO, disabled = model.busy) { withdraw = c }
                        }
                    }
                }
            }
        }
    }

    ChargeFormDialog(formOpen, order.currency, model.busy, onSubmit = { amount, reason ->
        model.requestCharge(amount, reason) { ok -> if (ok) formOpen = false }
    }, onDismiss = { formOpen = false })
    decide?.let { (c, approve) ->
        ConfirmDialog(
            open = true,
            title = if (approve) tr("Approve this charge?") else tr("Reject this charge?"),
            body = if (approve) tr("You'll owe {0} more. The accepted offer price stays the same; a new payment opens for this amount.", formatMoney(c.amount, c.currency))
                else tr("The provider is told you rejected {0}: {1}", formatMoney(c.amount, c.currency), c.reason),
            confirmLabel = if (approve) tr("Approve charge") else tr("Reject charge"),
            danger = !approve,
            onConfirm = { decide = null; model.decideCharge(c.id, approve) },
            onDismiss = { decide = null }
        )
    }
    withdraw?.let { c ->
        ConfirmDialog(true, tr("Withdraw this charge?"), tr("The customer won't be asked to pay {0}.", formatMoney(c.amount, c.currency)), tr("Withdraw"),
            danger = true, onConfirm = { withdraw = null; model.cancelCharge(c.id) }, onDismiss = { withdraw = null })
    }
}

@Composable
private fun ChargeFormDialog(open: Boolean, currency: String, busy: Boolean, onSubmit: (Double, String) -> Unit, onDismiss: () -> Unit) {
    if (!open) return
    var amount by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var errors by remember { mutableStateOf(emptyMap<String, String>()) }
    Modal(open = true, title = tr("Request an additional charge"), variant = ModalVariant.Form, onDismiss = { if (!busy) onDismiss() }, footer = {
        SecondaryButton(tr("Back"), disabled = busy, onClick = onDismiss)
        PrimaryButton(tr("Send to customer"), loading = busy) {
            val a = parseAmount(amount)
            errors = buildMap {
                if (a == null) put("amount", tr("Enter an amount above 0."))
                if (reason.isBlank()) put("reason", tr("Explain what the extra work or part is."))
            }
            if (errors.isEmpty() && a != null) onSubmit(a, reason)
        }
    }) {
        Hint(tr("The customer must approve it. The accepted offer price doesn't change."))
        InputField(tr("Amount ({0})", currency), amount, "0.00", type = "number", required = true, error = errors["amount"]) { amount = it; errors = errors - "amount" }
        TextArea(tr("Reason"), reason, tr("e.g. Brake discs also worn, replaced both"), rows = 3, required = true, error = errors["reason"]) { reason = it; errors = errors - "reason" }
    }
}

@Composable
private fun RefundsBlock(order: OrderRef, side: MoneySide, f: OrderFinancials, model: OrderMoneyModel) {
    val navigator = LocalNavigator.currentOrThrow
    val refundable = f.payments.filter { it.refundTarget }
    val canDecide = side == MoneySide.PROVIDER || (side == MoneySide.ADMIN && com.wadii.core.session.PermissionManager.can(com.wadii.core.session.Permission.MANAGE_REFUNDS))
    var formOpen by remember { mutableStateOf(false) }
    if (f.refunds.isEmpty() && !(side == MoneySide.CUSTOMER && refundable.isNotEmpty())) return

    MoneyBlock(tr("Refunds"), Icons.UNDO, trailing = if (side == MoneySide.CUSTOMER && refundable.isNotEmpty()) {
        { SecondaryButton(tr("Request a refund"), icon = Icons.UNDO, disabled = model.busy) { formOpen = true } }
    } else null) {
        if (f.refunds.isEmpty()) Hint(tr("No refunds on this order."))
        else Div(attrs = { classes("space-y-3") }) {
            f.refunds.sortedByDescending { it.createdAt.orEmpty() }.forEach { r ->
                RefundRow(r, canDecide, model.busy,
                    onDecide = { approve, note -> model.decideRefund(r.id, approve, note) },
                    onComplete = { model.completeRefund(r.id) },
                    onOpen = { navigator.push(com.wadii.features.money.refunds.RefundDetailScreen(r.id)) })
            }
        }
    }
    RefundFormDialog(formOpen, refundable, model.busy, onSubmit = { pid, amount, reason ->
        model.requestRefund(pid, amount, reason) { ok -> if (ok) formOpen = false }
    }, onDismiss = { formOpen = false })
}

/** One refund with the decider's actions (accepted provider or FINANCE admin). Shared with the refund screen. */
@Composable
fun RefundRow(r: Refund, canDecide: Boolean, busy: Boolean, onDecide: (Boolean, String?) -> Unit, onComplete: () -> Unit, onOpen: (() -> Unit)?) {
    var deciding by remember { mutableStateOf<Boolean?>(null) }
    var completing by remember { mutableStateOf(false) }
    Div(attrs = { classes("border", "border-default", "rounded-neu-base", "p-3", "space-y-2") }) {
        Div(attrs = { classes("flex", "items-start", "justify-between", "gap-3") }) {
            Div(attrs = { classes("min-w-0") }) {
                P(attrs = { classes("text-sm", "font-semibold", "text-heading") }) { Text(tr("Refund #{0} · {1}", r.id, r.source.label)) }
                P(attrs = { classes("text-sm", "text-body", "break-words") }) { Text(r.reason) }
                MetaLine(dateOrNull(r.createdAt), r.paymentId?.let { tr("payment #{0}", it) }, r.processedAt?.let { tr("sent {0}", dateOrNull(it)) })
                r.decisionNote?.let { P(attrs = { classes("text-sm", "text-body-subtle", "mt-1") }) { Text(tr("Note: {0}", it)) } }
            }
            Div(attrs = { classes("flex", "flex-col", "items-end", "gap-1", "shrink-0") }) {
                Span(attrs = { classes("tnum", "font-semibold", "text-heading") }) { Text(formatMoney(r.amount, r.currency)) }
                StatusPill(r.status.label, r.status.tone)
            }
        }
        Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
            if (canDecide && r.canDecide) {
                SuccessButton(tr("Approve"), icon = Icons.CHECK, disabled = busy) { deciding = true }
                SecondaryButton(tr("Reject"), disabled = busy) { deciding = false }
            }
            if (canDecide && r.canComplete) PrimaryButton(tr("Mark as sent"), icon = Icons.SEND, loading = busy) { completing = true }
            if (onOpen != null) GhostButton(tr("Details"), icon = Icons.ARROW_RIGHT, onClick = onOpen)
        }
    }
    deciding?.let { approve ->
        ReasonDialog(
            open = true,
            title = if (approve) tr("Approve this refund?") else tr("Reject this refund?"),
            body = if (approve) tr("After approving, send {0} back to the customer and mark the refund as sent.", formatMoney(r.amount, r.currency))
            else tr("The customer is told the refund was rejected and can open a dispute."),
            fieldLabel = tr("Note to the customer"),
            confirmLabel = if (approve) tr("Approve refund") else tr("Reject refund"),
            required = false,
            danger = !approve,
            onConfirm = { deciding = null; onDecide(approve, it.ifBlank { null }) },
            onDismiss = { deciding = null }
        )
    }
    ConfirmDialog(
        open = completing,
        title = tr("Mark the refund as sent?"),
        body = tr("Only do this after {0} has actually been sent back to the customer.", formatMoney(r.amount, r.currency)),
        confirmLabel = tr("Yes, it was sent"),
        onConfirm = { completing = false; onComplete() },
        onDismiss = { completing = false }
    )
}

@Composable
private fun RefundFormDialog(open: Boolean, payments: List<Payment>, busy: Boolean, onSubmit: (Long?, Double, String) -> Unit, onDismiss: () -> Unit) {
    if (!open || payments.isEmpty()) return
    var paymentId by remember { mutableStateOf(payments.first().id) }
    var amount by remember { mutableStateOf("") }
    var reason by remember { mutableStateOf("") }
    var errors by remember { mutableStateOf(emptyMap<String, String>()) }
    val payment = payments.firstOrNull { it.id == paymentId } ?: payments.first()
    Modal(open = true, title = tr("Request a refund"), variant = ModalVariant.Form, onDismiss = { if (!busy) onDismiss() }, footer = {
        SecondaryButton(tr("Back"), disabled = busy, onClick = onDismiss)
        PrimaryButton(tr("Request refund"), loading = busy) {
            val a = parseAmount(amount)
            errors = buildMap {
                if (a == null) put("amount", tr("Enter an amount above 0."))
                else if (a > payment.amountPaid) put("amount", tr("That's more than you paid on this payment."))
                if (reason.isBlank()) put("reason", tr("Tell the provider why."))
            }
            if (errors.isEmpty() && a != null) onSubmit(payment.id, a, reason)
        }
    }) {
        Hint(tr("The provider reviews refund requests. The refund is only done once they mark the money as sent."))
        if (payments.size > 1) SelectField(tr("Payment"), payments, payment, { "#${it.id} · ${it.method?.label ?: "-"} · ${formatMoney(it.amountPaid, it.currency)}" }) { paymentId = it.id }
        KeyValue(tr("Paid on this payment"), formatMoney(payment.amountPaid, payment.currency))
        KeyValue(tr("Already refunded"), formatMoney(payment.amountRefunded, payment.currency))
        Hint(tr("Refunds still waiting also count against what can be refunded. The server checks the limit."))
        InputField(tr("Amount ({0})", payment.currency), amount, "0.00", type = "number", required = true, error = errors["amount"]) { amount = it; errors = errors - "amount" }
        TextArea(tr("Reason"), reason, tr("Why you're asking for money back"), rows = 3, required = true, error = errors["reason"]) { reason = it; errors = errors - "reason" }
    }
}

@Composable
private fun InvoiceBlock(order: OrderRef, invoice: RequestState<Invoice>, onRetry: () -> Unit) {
    MoneyBlock(tr("Invoice"), Icons.RECEIPT) {
        if (order.status != OrderStatus.COMPLETED) {
            Hint(tr("The invoice is issued when the order is completed."))
            return@MoneyBlock
        }
        when (invoice) {
            is RequestState.Success -> InvoiceView(invoice.data)
            is RequestState.Error ->
                if (invoice.apiCode == "INVOICE_NOT_FOUND") Hint(invoice.message) else ErrorPanel(invoice, onRetry)
            else -> LoadingSkeletons(1, "h-24")
        }
    }
}

@Composable
fun InvoiceView(i: Invoice) {
    Div(attrs = { classes("flex", "flex-wrap", "justify-between", "gap-2", "mb-2") }) {
        P(attrs = { classes("font-semibold", "text-heading", "tnum") }) { Text(i.invoiceNumber) }
        P(attrs = { classes("text-sm", "text-body-subtle") }) { Text(tr("Issued {0}", dateOrNull(i.issuedAt).orEmpty())) }
    }
    KeyValue(tr("Subtotal"), formatMoney(i.subtotal, i.currency))
    if (i.discount != 0.0) KeyValue(tr("Discount"), "- " + formatMoney(i.discount, i.currency))
    KeyValue(tr("Additional charges"), formatMoney(i.additionalCharges, i.currency))
    KeyValue(tr("Total"), formatMoney(i.total, i.currency), strong = true)
    KeyValue(tr("Paid"), formatMoney(i.paid, i.currency), tone = Tone.Success)
    KeyValue(tr("Refunds"), formatMoney(i.refunds, i.currency))
    KeyValue(tr("Remaining"), formatMoney(i.remaining, i.currency), strong = true, tone = if (i.remaining > 0) Tone.Danger else Tone.Neutral)
    Div(attrs = { classes("mt-2", "pt-2", "border-t", "border-default") }) {
        KeyValue(tr("Platform fee"), formatMoney(i.platformFee, i.currency))
        KeyValue(tr("Provider net"), formatMoney(i.providerNet, i.currency))
    }
}
