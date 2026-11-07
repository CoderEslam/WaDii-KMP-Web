package com.wadii.features.money.components

import com.wadii.core.i18n.tr
import androidx.compose.runtime.*
import com.wadii.core.UploadFile
import com.wadii.core.formatMoney
import com.wadii.core.formatDateTime
import com.wadii.domain.comms.ChatMessage
import com.wadii.domain.comms.MessageType
import com.wadii.domain.money.*
import com.wadii.utils.RequestState
import com.wadii.ui.*
import org.jetbrains.compose.web.dom.*

/**
 * Form to open a dispute on an order. [payments] are the order's payments (for PAYMENT_DISPUTE, which needs one in
 * PROOF_SUBMITTED or REJECTED). The server enforces one open dispute per type (409 DISPUTE_ALREADY_OPEN).
 */
@Composable
fun OpenDisputeDialog(
    open: Boolean,
    payments: List<Payment>,
    presetType: DisputeType? = null,
    presetPaymentId: Long? = null,
    busy: Boolean,
    onSubmit: (DisputeDraft) -> Unit,
    onDismiss: () -> Unit
) {
    if (!open) return
    val disputablePayments = payments.filter { it.disputable }
    var type by remember { mutableStateOf(presetType ?: DisputeType.ORDER_DISPUTE) }
    // Payments may finish loading after the dialog opens, so an untouched choice follows what's listed now.
    var chosenPaymentId by remember { mutableStateOf(presetPaymentId) }
    val paymentId = chosenPaymentId ?: disputablePayments.firstOrNull()?.id
    var reason by remember { mutableStateOf("") }
    var description by remember { mutableStateOf("") }
    var errors by remember { mutableStateOf(emptyMap<String, String>()) }

    Modal(open = true, title = tr("Open a dispute"), variant = ModalVariant.Form, onDismiss = { if (!busy) onDismiss() }, footer = {
        SecondaryButton(tr("Back"), disabled = busy, onClick = onDismiss)
        PrimaryButton(tr("Send to WaDii support"), loading = busy) {
            val e = buildMap {
                if (reason.isBlank()) put("reason", tr("Say in a few words what went wrong."))
                if (reason.length > 255) put("reason", tr("Keep the reason under 255 characters; use the description for details."))
                if (type == DisputeType.PAYMENT_DISPUTE && paymentId == null) put("payment", tr("Pick the payment this is about."))
            }
            errors = e
            if (e.isEmpty()) onSubmit(DisputeDraft(type, reason, description, if (type == DisputeType.PAYMENT_DISPUTE) paymentId else null))
        }
    }) {
        Hint(tr("WaDii support reviews disputes. Payment and refund disputes go to the finance team. Add evidence after opening."))
        SelectField(tr("Type"), DisputeType.openable, type, { it.label }, required = true) { type = it; errors = errors - "payment" }
        if (type == DisputeType.PAYMENT_DISPUTE) {
            if (disputablePayments.isEmpty()) {
                Alert(AlertVariant.Warning, tr("A payment dispute is possible only on a payment with a submitted proof or one the provider rejected."))
            } else {
                val selected = disputablePayments.firstOrNull { it.id == paymentId } ?: disputablePayments.first()
                SelectField(
                    tr("Payment"), disputablePayments, selected,
                    { "#${it.id} · ${it.method?.label ?: "-"} · ${formatMoney(it.amount, it.currency)} · ${it.status.label}" },
                    required = true, error = errors["payment"]
                ) { chosenPaymentId = it.id }
            }
        }
        InputField(tr("Reason"), reason, tr("e.g. The provider didn't show up"), required = true, error = errors["reason"]) { reason = it; errors = errors - "reason" }
        TextArea(tr("Description"), description, tr("What happened, when, and what you expect"), rows = 4) { description = it }
    }
}

/** Form to add one piece of evidence: a file, a payment proof / chat message reference, and/or a note. */
/** One chat message in the evidence picker: its text, or what kind of file it is, with the time it was sent. */
private fun messageChoice(m: ChatMessage): String {
    val text = m.text?.trim().orEmpty().ifEmpty { tr("Attachment") }
    val short = if (text.length > 60) text.take(60) + "…" else text
    return m.createdAt?.let { "$short · ${formatDateTime(it)}" } ?: short
}

@Composable
fun AddEvidenceDialog(
    open: Boolean,
    proofs: List<PaymentProof>,
    /** Null: the caller can't read this order's chat, so the chat message kind isn't offered. */
    messages: RequestState<List<ChatMessage>>?,
    busy: Boolean,
    onSubmit: (EvidenceDraft) -> Unit,
    onDismiss: () -> Unit
) {
    if (!open) return
    var kind by remember { mutableStateOf(EvidenceKind.TEXT) }
    var file by remember { mutableStateOf<UploadFile?>(null) }
    var note by remember { mutableStateOf("") }
    var messageId by remember { mutableStateOf<Long?>(null) }
    val choices = (messages as? RequestState.Success)?.data.orEmpty().filter { it.type != MessageType.SYSTEM }
    var proofId by remember { mutableStateOf(proofs.firstOrNull()?.id) }
    var error by remember { mutableStateOf<String?>(null) }

    val canPickMessages = messages != null
    Modal(open = true, title = tr("Add evidence"), variant = ModalVariant.Form, onDismiss = { if (!busy) onDismiss() }, footer = {
        SecondaryButton(tr("Back"), disabled = busy, onClick = onDismiss)
        PrimaryButton(tr("Add evidence"), loading = busy) {
            val msg = messageId ?: choices.firstOrNull()?.id
            val proof = if (kind == EvidenceKind.PAYMENT_PROOF) proofId else null
            if (kind == EvidenceKind.MESSAGE && msg == null) { error = tr("Choose a chat message."); return@PrimaryButton }
            if (file == null && kind != EvidenceKind.MESSAGE && proof == null && note.isBlank()) { error = tr("Add a file, a reference or a note."); return@PrimaryButton }
            onSubmit(EvidenceDraft(kind, file, if (kind == EvidenceKind.MESSAGE) msg else null, proof, note))
        }
    }) {
        SelectField(tr("Kind"), EvidenceKind.choosable.filter { it != EvidenceKind.MESSAGE || canPickMessages }, kind, { it.label }) { kind = it; error = null }
        when (kind) {
            EvidenceKind.PAYMENT_PROOF -> {
                if (proofs.isEmpty()) Hint(tr("This order has no payment proofs. Upload a file instead."))
                else {
                    val selected = proofs.firstOrNull { it.id == proofId } ?: proofs.first()
                    SelectField(tr("Payment proof"), proofs, selected, { tr("Proof #{0}", it.id) + (dateOrNull(it.uploadedAt)?.let { d -> " · $d" } ?: "") }) { proofId = it.id }
                }
            }
            EvidenceKind.MESSAGE -> when {
                choices.isNotEmpty() -> SelectField(tr("Chat message"), choices, choices.firstOrNull { it.id == messageId } ?: choices.first(), ::messageChoice) { messageId = it.id; error = null }
                messages is RequestState.Success -> Hint(tr("This order's chat has no messages yet."))
                messages is RequestState.Error -> Hint(if (messages.apiCode == "CONVERSATION_NOT_FOUND") tr("This order has no chat yet.") else messages.message)
                else -> LoadingSkeletons(1, "h-10")
            }
            EvidenceKind.TEXT -> {}
            else -> {
                FilePickerButton(
                    label = if (file == null) tr("Choose file") else tr("Replace file"),
                    accept = when (kind) {
                        EvidenceKind.IMAGE -> ".jpg,.jpeg,.png,.webp"
                        EvidenceKind.VIDEO -> ".mp4,.webm"
                        EvidenceKind.DOCUMENT -> ".jpg,.jpeg,.png,.webp,.pdf,.mp3,.ogg,.m4a"
                        else -> ".jpg,.jpeg,.png,.webp,.pdf"
                    },
                    status = UploadStatus.Idle
                ) { file = it; error = null }
                file?.let { Hint(tr("Selected: {0}. It's uploaded when you add the evidence.", it.name)) }
            }
        }
        TextArea(tr("Note"), note, if (kind == EvidenceKind.TEXT) tr("Your statement") else tr("Optional"), rows = 3, required = kind == EvidenceKind.TEXT) { note = it; error = null }
        error?.let { P(attrs = { classes("field-error"); attr("role", "alert") }) { Text(it) } }
    }
}
