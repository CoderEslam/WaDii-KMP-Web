package com.wadii.features.money.components

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import com.wadii.core.UploadFile
import com.wadii.core.formatMoney
import com.wadii.domain.money.*
import com.wadii.domain.shared.OrderRef
import com.wadii.ui.*
import com.wadii.utils.RequestState
import org.jetbrains.compose.web.dom.*

/** Which side of a payment the viewer is on; decides the actions shown (the server re-checks each). */
enum class MoneySide { CUSTOMER, PROVIDER, ADMIN, NONE;
    companion object {
        fun of(order: OrderRef): MoneySide = when {
            order.isCustomer -> CUSTOMER
            order.isAcceptedProvider -> PROVIDER
            order.isAdmin -> ADMIN
            else -> NONE
        }
    }
}

/** What a viewer can ask of a payment. */
sealed interface PaymentAction {
    data class SelectMethod(val method: PaymentMethod) : PaymentAction
    data class UploadProof(val file: UploadFile, val transactionReference: String, val senderIdentifier: String, val note: String) : PaymentAction
    data object Confirm : PaymentAction
    data class Reject(val reason: String) : PaymentAction
}

/** Runs one [PaymentAction] against the server. */
suspend fun PaymentsRepository.perform(paymentId: Long, action: PaymentAction): RequestState<Payment> = when (action) {
    is PaymentAction.SelectMethod -> selectMethod(paymentId, action.method)
    is PaymentAction.UploadProof -> uploadProof(paymentId, action.file, action.transactionReference, action.senderIdentifier, action.note)
    PaymentAction.Confirm -> confirm(paymentId)
    is PaymentAction.Reject -> reject(paymentId, action.reason)
}

fun PaymentAction.successMessage(): String = when (this) {
    is PaymentAction.SelectMethod -> tr("{0} selected", method.label)
    is PaymentAction.UploadProof -> tr("Proof uploaded. Waiting for the provider to confirm.")
    PaymentAction.Confirm -> tr("Payment confirmed")
    is PaymentAction.Reject -> tr("Payment marked as not received")
}

const val PROOF_ACCEPT = ".jpg,.jpeg,.png,.webp,.pdf"
private const val MAX_PROOFS = 5

/**
 * One payment with everything its viewer can do: method choice, payee account with copy buttons, proof upload with
 * progress, proof history, and the provider's confirm / reject. Status text comes from the server status only.
 *
 * [canOpenNew]: the order has no active payment and something is outstanding (both from `OrderFinancials`),
 * so a rejected / expired payment may be paid again. [onDispute] opens a PAYMENT_DISPUTE on this payment.
 */
@Composable
fun PaymentPanel(
    payment: Payment,
    side: MoneySide,
    busy: Boolean,
    uploadStatus: UploadStatus,
    canOpenNew: Boolean,
    compact: Boolean = false,
    onAction: (PaymentAction) -> Unit,
    onDispute: (() -> Unit)? = null,
    onOpen: (() -> Unit)? = null
) {
    var expanded by remember(payment.id) { mutableStateOf(!compact) }
    var confirmOpen by remember { mutableStateOf(false) }
    var rejectOpen by remember { mutableStateOf(false) }
    var pendingMethod by remember { mutableStateOf<PaymentMethod?>(null) }

    Div(attrs = { classes("border", "border-default", "rounded-neu-base", "p-4", "bg-surface") }) {
        // Header
        Div(attrs = { classes("flex", "flex-wrap", "items-start", "justify-between", "gap-3") }) {
            Div(attrs = { classes("min-w-0") }) {
                P(attrs = { classes("font-semibold", "text-heading", "inline-flex", "items-center", "gap-2") }) {
                    Icon(Icons.WALLET, 16, "text-body-subtle")
                    Text(tr("Payment #{0} · {1}", payment.id, payment.method?.label ?: tr("No method chosen yet")))
                }
                MetaLine(tr("Opened {0}", dateOrNull(payment.createdAt).orEmpty()), payment.closedAt?.let { tr("Closed {0}", dateOrNull(it)) })
            }
            Div(attrs = { classes("flex", "flex-col", "items-end", "gap-1") }) {
                Span(attrs = { classes("tnum", "text-lg", "font-semibold", "text-heading") }) { Text(formatMoney(payment.amount, payment.currency)) }
                StatusPill(payment.status.label, payment.status.tone)
            }
        }

        if (compact) {
            Div(attrs = { classes("mt-2", "flex", "gap-2") }) {
                GhostButton(if (expanded) tr("Hide details") else tr("Show details"), icon = if (expanded) Icons.CHEVRON_UP else Icons.CHEVRON_DOWN) { expanded = !expanded }
                if (onOpen != null) GhostButton(tr("Open payment"), icon = Icons.ARROW_RIGHT, onClick = onOpen)
            }
        }
        if (!expanded) return@Div

        Div(attrs = { classes("mt-4", "space-y-4") }) {
            // Figures from the server
            Div {
                KeyValue(tr("Amount"), formatMoney(payment.amount, payment.currency), strong = true)
                KeyValue(tr("Confirmed paid"), formatMoney(payment.amountPaid, payment.currency), tone = if (payment.amountPaid > 0) Tone.Success else Tone.Neutral)
                if (payment.amountRefunded > 0) KeyValue(tr("Refunded"), formatMoney(payment.amountRefunded, payment.currency))
                KeyValue(tr("Remaining"), formatMoney(payment.remainingAmount, payment.currency))
            }

            StatusExplanation(payment, side)

            // Customer: choose / change method, or pay again
            if (side == MoneySide.CUSTOMER) {
                val showChooser = payment.methodChangeable || (payment.canPayAgain && canOpenNew)
                if (showChooser) {
                    MethodChooser(
                        current = payment.method,
                        title = when {
                            payment.canPayAgain -> tr("Pay again with")
                            payment.method == null -> tr("Choose how to pay")
                            else -> tr("Change the method")
                        },
                        busy = busy
                    ) { m ->
                        // After a proof, changing the method cancels this payment and opens a new one: confirm first.
                        if (payment.status == PaymentStatus.PROOF_SUBMITTED) pendingMethod = m else onAction(PaymentAction.SelectMethod(m))
                    }
                }
            }

            // Payee account + instructions
            if (payment.status == PaymentStatus.PENDING || payment.status == PaymentStatus.PROOF_SUBMITTED) {
                PayInstructions(payment, side)
            }

            // Proof upload (customer, transfer methods)
            if (side == MoneySide.CUSTOMER && payment.canUploadProof) {
                ProofForm(payment, busy, uploadStatus) { onAction(it) }
            }

            // Provider decision
            if (side == MoneySide.PROVIDER && payment.providerCanDecide) {
                Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
                    SuccessButton(tr("Confirm money received"), icon = Icons.CHECK, loading = busy, disabled = busy) { confirmOpen = true }
                    DangerButton(tr("Not received"), icon = Icons.X, disabled = busy) { rejectOpen = true }
                }
            }

            // Dispute (customer or provider) on a submitted / rejected payment
            if (onDispute != null && payment.disputable && (side == MoneySide.CUSTOMER || side == MoneySide.PROVIDER)) {
                Div { GhostButton(tr("Open a payment dispute"), icon = Icons.SCALE, disabled = busy, onClick = onDispute) }
            }

            ProofHistory(payment)

            if (!compact && onOpen != null) Div { GhostButton(tr("Open payment page"), icon = Icons.ARROW_RIGHT, onClick = onOpen) }
        }
    }

    ConfirmDialog(
        open = confirmOpen,
        title = tr("Confirm this payment?"),
        body = tr(
            "Only confirm if the money arrived in your account. Check your {0} balance for {1} first: a screenshot alone is not proof of payment.",
            payment.method?.label ?: "", formatMoney(payment.amount, payment.currency)
        ),
        confirmLabel = tr("Yes, the money arrived"),
        onConfirm = { confirmOpen = false; onAction(PaymentAction.Confirm) },
        onDismiss = { confirmOpen = false }
    )
    ReasonDialog(
        open = rejectOpen,
        title = tr("Payment not received?"),
        body = tr("The customer is told the money didn't arrive and can pay again or open a dispute."),
        fieldLabel = tr("What's wrong"),
        confirmLabel = tr("Mark as not received"),
        required = true,
        danger = true,
        onConfirm = { rejectOpen = false; onAction(PaymentAction.Reject(it)) },
        onDismiss = { rejectOpen = false }
    )
    ConfirmDialog(
        open = pendingMethod != null,
        title = tr("Change the payment method?"),
        body = tr(
            "You already uploaded a proof. Changing to {0} cancels this payment and opens a new one. Your proofs stay in the history.",
            pendingMethod?.label ?: ""
        ),
        confirmLabel = tr("Change method"),
        onConfirm = { pendingMethod?.let { onAction(PaymentAction.SelectMethod(it)) }; pendingMethod = null },
        onDismiss = { pendingMethod = null }
    )
}

@Composable
private fun StatusExplanation(payment: Payment, side: MoneySide) {
    val customer = side == MoneySide.CUSTOMER
    when (payment.status) {
        PaymentStatus.PENDING -> when {
            payment.method == null && customer -> Alert(AlertVariant.Brand, tr("Choose a payment method to see how to pay."))
            payment.method == null -> Hint(tr("Waiting for the customer to choose a payment method."))
            else -> {}
        }
        PaymentStatus.PROOF_SUBMITTED -> Alert(
            AlertVariant.Brand,
            if (customer) tr("Your proof is evidence only. The payment counts once the provider confirms the money arrived in their account.")
            else if (side == MoneySide.PROVIDER) tr("Check your account. Confirm only if the money really arrived.")
            else tr("A proof was submitted. The provider hasn't confirmed yet."),
            heading = tr("Waiting for the provider to confirm")
        )
        PaymentStatus.PROVIDER_CONFIRMED -> Alert(AlertVariant.Success, tr("Confirmed {0}.", dateOrNull(payment.confirmedAt).orEmpty()), heading = tr("Payment confirmed"))
        PaymentStatus.REJECTED -> Alert(
            AlertVariant.Danger,
            listOfNotNull(
                payment.rejectionReason?.let { tr("Reason: {0}.", it) },
                if (customer) tr("You can pay again or open a payment dispute if you did send the money.") else null
            ).joinToString(" "),
            heading = tr("The provider didn't receive this payment")
        )
        PaymentStatus.DISPUTED -> Alert(AlertVariant.Warning, tr("WaDii support is reviewing this payment. Opened {0}.", dateOrNull(payment.disputedAt).orEmpty()), heading = tr("In dispute"))
        PaymentStatus.EXPIRED -> Hint(if (customer) tr("This payment request expired without a proof. Pay again to continue.") else tr("This payment request expired without a proof."))
        PaymentStatus.CANCELED -> Hint(tr("Canceled. Kept for the history."))
        PaymentStatus.REFUNDED -> Hint(tr("Fully refunded."))
        PaymentStatus.UNKNOWN -> Hint(tr("This payment has a status this app doesn't know yet. Refresh or check again later."))
    }
}

@Composable
private fun MethodChooser(current: PaymentMethod?, title: String, busy: Boolean, onPick: (PaymentMethod) -> Unit) {
    Div {
        P(attrs = { classes("text-sm", "font-medium", "text-heading", "mb-2") }) { Text(title) }
        Div(attrs = { classes("flex", "flex-wrap", "gap-2") }) {
            PaymentMethod.selectable.forEach { m ->
                Chip(m.label, active = m == current, icon = if (m == PaymentMethod.CASH) Icons.BANKNOTE else Icons.PHONE) {
                    if (!busy && m != current) onPick(m)
                }
            }
        }
    }
}

@Composable
private fun PayInstructions(payment: Payment, side: MoneySide) {
    val method = payment.method ?: return
    val amount = formatMoney(payment.amount, payment.currency)
    when {
        method.usesProof -> {
            val payee = payment.payee
            Div(attrs = { classes("rounded-neu-base", "bg-surface-secondary", "p-4") }) {
                P(attrs = { classes("text-sm", "font-semibold", "text-heading", "mb-1") }) { Text(tr("Send {0} to", method.label)) }
                if (payee != null) {
                    payee.accountName?.takeIf { it.isNotBlank() }?.let { CopyRow(tr("Account name"), it) }
                    CopyRow(if (method == PaymentMethod.VODAFONE_CASH) tr("Wallet number") else tr("InstaPay address"), payee.accountIdentifier)
                    CopyRow(tr("Amount"), formatMoney(payment.amount, "").trim().replace(",", ""))
                } else Hint(tr("The receiving account isn't available. Choose the method again or pick another one."))
                if (side == MoneySide.CUSTOMER) {
                    Ol(attrs = { classes("mt-3", "text-sm", "text-body", "list-decimal", "ps-5", "space-y-1") }) {
                        Li { Text(tr("Transfer exactly {0} from your {1} app. The transfer happens outside WaDii.", amount, method.label)) }
                        Li { Text(tr("Take a screenshot of the completed transfer.")) }
                        Li { Text(tr("Upload it below with the transaction reference if you have one.")) }
                        Li { Text(tr("The provider checks their account and confirms.")) }
                    }
                }
            }
        }
        method == PaymentMethod.CASH -> Alert(
            AlertVariant.Brand,
            if (side == MoneySide.CUSTOMER) tr("Pay {0} in cash to the provider in person. The provider confirms here once they have it.", amount)
            else tr("The customer pays {0} in cash. Confirm only once you have the money.", amount),
            heading = tr("Cash")
        )
        else -> Hint(tr("{0} isn't available in this version. Choose another method.", method.label))
    }
}

@Composable
private fun ProofForm(payment: Payment, busy: Boolean, uploadStatus: UploadStatus, onUpload: (PaymentAction) -> Unit) {
    var reference by remember(payment.id) { mutableStateOf("") }
    var sender by remember(payment.id) { mutableStateOf("") }
    var note by remember(payment.id) { mutableStateOf("") }
    val used = payment.proofs.size
    Div(attrs = { classes("space-y-3") }) {
        P(attrs = { classes("text-sm", "font-semibold", "text-heading") }) {
            Text(if (used == 0) tr("Upload your transfer proof") else tr("Add another proof"))
        }
        Div(attrs = { classes("grid", "grid-cols-1", "md:grid-cols-2", "gap-3") }) {
            InputField(tr("Transaction reference"), reference, tr("Optional")) { reference = it }
            InputField(if (payment.method == PaymentMethod.VODAFONE_CASH) tr("Sent from number") else tr("Sent from account"), sender, tr("Optional")) { sender = it }
        }
        TextArea(tr("Note"), note, tr("Optional"), rows = 2) { note = it }
        if (used >= MAX_PROOFS) {
            Hint(tr("You've uploaded {0} proofs, the most allowed for one payment.", used))
        } else {
            FilePickerButton(
                label = if (used == 0) tr("Choose screenshot and upload") else tr("Upload another proof"),
                accept = PROOF_ACCEPT,
                status = if (busy && uploadStatus !is UploadStatus.Uploading) UploadStatus.Idle else uploadStatus
            ) { file -> if (!busy) onUpload(PaymentAction.UploadProof(file, reference, sender, note)) }
            Hint(tr("Images or PDF. Up to {0} proofs per payment; earlier ones are never replaced.", MAX_PROOFS))
        }
    }
}

@Composable
private fun ProofHistory(payment: Payment) {
    if (payment.proofs.isEmpty()) return
    Div {
        P(attrs = { classes("text-sm", "font-semibold", "text-heading", "mb-2") }) { Text(tr("Proofs ({0})", payment.proofs.size)) }
        Div(attrs = { classes("grid", "grid-cols-1", "sm:grid-cols-2", "gap-3") }) {
            payment.proofs.sortedByDescending { it.uploadedAt.orEmpty() }.forEach { proof ->
                Div(attrs = { classes("border", "border-default", "rounded-neu-default", "p-3", "space-y-2") }) {
                    PrivateFile(proof.filePath, proof.contentType, tr("Proof #{0}", proof.id), "w-full h-32 object-cover rounded-neu-default")
                    Div(attrs = { classes("flex", "items-center", "justify-between", "gap-2") }) {
                        Span(attrs = { classes("text-xs", "text-body-subtle") }) { Text(dateOrNull(proof.uploadedAt).orEmpty()) }
                        StatusPill(proof.status.label, proof.status.tone)
                    }
                    proof.transactionReference?.let { KeyValue(tr("Reference"), it) }
                    proof.senderIdentifier?.let { KeyValue(tr("Sender"), it) }
                    proof.note?.let { P(attrs = { classes("text-sm", "text-body") }) { Text(it) } }
                    proof.rejectionReason?.let { P(attrs = { classes("text-sm", "text-fg-danger") }) { Text(it) } }
                }
            }
        }
    }
}
