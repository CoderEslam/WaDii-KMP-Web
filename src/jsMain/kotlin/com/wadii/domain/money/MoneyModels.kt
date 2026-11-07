package com.wadii.domain.money

import com.wadii.core.i18n.tr
import com.wadii.core.wireEnum
import com.wadii.ui.Tone

// Money & aftercare domain (API_REFERENCE §9-§12, §14, §15). Plain models: screens never see DTOs.
// Amounts are server values (EGP, 2 decimals). Nothing here computes a total.

// ── Payments (§9) ──────────────────────────────────────────────────────────────────────────────────
enum class PaymentStatus(private val en: String, val tone: Tone) {
    PENDING("Waiting for payment", Tone.Warning),
    PROOF_SUBMITTED("Waiting for the provider to confirm", Tone.Info),
    PROVIDER_CONFIRMED("Confirmed", Tone.Success),
    REJECTED("Not received", Tone.Danger),
    DISPUTED("In dispute", Tone.Danger),
    EXPIRED("Expired", Tone.Neutral),
    CANCELED("Canceled", Tone.Neutral),
    REFUNDED("Refunded", Tone.Neutral),
    UNKNOWN("Unknown", Tone.Neutral);

    val label: String get() = tr(en)

    /** At most one payment per order is in one of these (server partial unique index). */
    val isActive: Boolean get() = this == PENDING || this == PROOF_SUBMITTED || this == DISPUTED

    companion object {
        fun of(wire: String?) = wireEnum(wire, UNKNOWN)
        /** Filters offered on admin lists. */
        val filters = listOf(PENDING, PROOF_SUBMITTED, PROVIDER_CONFIRMED, REJECTED, DISPUTED, EXPIRED, CANCELED, REFUNDED)
    }
}

enum class PaymentMethod(private val en: String) {
    VODAFONE_CASH("Vodafone Cash"),
    INSTAPAY("InstaPay"),
    CASH("Cash"),
    CARD("Card"),
    WALLET("Wallet"),
    OTHER("Other"),
    UNKNOWN("Unknown");

    val label: String get() = tr(en)

    /** Manual transfers verified with an uploaded proof. */
    val usesProof: Boolean get() = this == VODAFONE_CASH || this == INSTAPAY

    companion object {
        fun of(wire: String?): PaymentMethod? = wire?.let { wireEnum(it, UNKNOWN) }
        /** Methods available in V1; the others are reserved for gateways (422). */
        val selectable = listOf(VODAFONE_CASH, INSTAPAY, CASH)
    }
}

enum class ProofStatus(private val en: String, val tone: Tone) {
    PENDING_REVIEW("Waiting for review", Tone.Info),
    ACCEPTED("Accepted", Tone.Success),
    REJECTED("Rejected", Tone.Danger),
    SUPERSEDED("Superseded", Tone.Neutral),
    UNKNOWN("Unknown", Tone.Neutral);

    val label: String get() = tr(en)

    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

/** The provider's receiving account copied onto the payment when a transfer method is chosen. */
data class Payee(val accountName: String?, val accountIdentifier: String)

data class PaymentProof(
    val id: Long,
    val contentType: String?,
    val transactionReference: String?,
    val senderIdentifier: String?,
    val note: String?,
    val uploadedAt: String?,
    val status: ProofStatus,
    val reviewedAt: String?,
    val rejectionReason: String?
) {
    /** Private file path (fetched with the token). */
    val filePath: String get() = "/payment-proofs/$id/file"
}

data class Payment(
    val id: Long,
    val orderId: Long,
    /** Null until the customer picks one. */
    val method: PaymentMethod?,
    val status: PaymentStatus,
    val amount: Double,
    val currency: String,
    val amountPaid: Double,
    val amountRefunded: Double,
    val remainingAmount: Double,
    val payee: Payee?,
    val createdAt: String?,
    val methodSelectedAt: String?,
    val submittedAt: String?,
    val confirmedAt: String?,
    val rejectedAt: String?,
    val rejectionReason: String?,
    val disputedAt: String?,
    val closedAt: String?,
    val proofs: List<PaymentProof>
) {
    // What the UI may offer, mirroring the server's state checks. The server re-checks every action.
    /** Customer: pick or change the method (PENDING in place; PROOF_SUBMITTED cancels and reopens). */
    val methodChangeable: Boolean get() = status == PaymentStatus.PENDING || status == PaymentStatus.PROOF_SUBMITTED
    /** Customer: open a new payment after a rejected / expired one ("pay again"). */
    val canPayAgain: Boolean get() = status == PaymentStatus.REJECTED || status == PaymentStatus.EXPIRED
    val canUploadProof: Boolean get() = method?.usesProof == true && (status == PaymentStatus.PENDING || status == PaymentStatus.PROOF_SUBMITTED)
    /** Accepted provider: confirm / reject (proof flow after a proof; cash while pending). */
    val providerCanDecide: Boolean get() =
        (method?.usesProof == true && status == PaymentStatus.PROOF_SUBMITTED) || (method == PaymentMethod.CASH && status == PaymentStatus.PENDING)
    /** A PAYMENT_DISPUTE is possible on a submitted or rejected payment. */
    val disputable: Boolean get() = status == PaymentStatus.PROOF_SUBMITTED || status == PaymentStatus.REJECTED
    /** Has confirmed money not yet refunded (customer refund request target). */
    val refundTarget: Boolean get() = amountPaid > amountRefunded
}

// ── Additional charges (§10) ───────────────────────────────────────────────────────────────────────
enum class ChargeStatus(private val en: String, val tone: Tone) {
    REQUESTED("Waiting for the customer", Tone.Warning),
    APPROVED("Approved", Tone.Success),
    REJECTED("Rejected", Tone.Danger),
    CANCELED("Withdrawn", Tone.Neutral),
    UNKNOWN("Unknown", Tone.Neutral);

    val label: String get() = tr(en)

    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

data class Charge(
    val id: Long,
    val orderId: Long,
    val amount: Double,
    val currency: String,
    val reason: String,
    val status: ChargeStatus,
    val decidedAt: String?,
    val createdAt: String?
)

// ── Refunds (§11) ──────────────────────────────────────────────────────────────────────────────────
enum class RefundStatus(private val en: String, val tone: Tone) {
    REQUESTED("Requested", Tone.Warning),
    APPROVED("Approved, waiting to be sent", Tone.Info),
    REJECTED("Rejected", Tone.Danger),
    PROCESSING("Processing", Tone.Info),
    COMPLETED("Sent", Tone.Success),
    FAILED("Failed", Tone.Danger),
    UNKNOWN("Unknown", Tone.Neutral);

    val label: String get() = tr(en)

    companion object {
        fun of(wire: String?) = wireEnum(wire, UNKNOWN)
        val filters = listOf(REQUESTED, APPROVED, REJECTED, PROCESSING, COMPLETED, FAILED)
    }
}

enum class RefundSource(private val en: String) {
    CUSTOMER_REQUEST("Customer request"),
    CANCELLATION("Cancellation"),
    NO_SHOW("No-show"),
    DISPUTE("Dispute decision"),
    RETURN("Return"),
    ADMIN("Admin"),
    UNKNOWN("Other");

    val label: String get() = tr(en)

    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

data class Refund(
    val id: Long,
    val paymentId: Long?,
    val orderId: Long,
    val amount: Double,
    val currency: String,
    val reason: String,
    val source: RefundSource,
    val status: RefundStatus,
    val disputeId: Long?,
    val decisionNote: String?,
    val createdAt: String?,
    val approvedAt: String?,
    val processedAt: String?
) {
    val canDecide: Boolean get() = status == RefundStatus.REQUESTED
    val canComplete: Boolean get() = status == RefundStatus.APPROVED
}

// ── Invoice (§12) and financials ───────────────────────────────────────────────────────────────────
data class Invoice(
    val id: Long,
    val invoiceNumber: String,
    val orderId: Long,
    val subtotal: Double,
    val discount: Double,
    val additionalCharges: Double,
    val refunds: Double,
    val total: Double,
    val paid: Double,
    val remaining: Double,
    val platformFee: Double,
    val providerNet: Double,
    val currency: String,
    val issuedAt: String?
)

/** `OrderFinancials`: every money figure of one order, computed by the server from the financial records. */
data class OrderFinancials(
    val orderId: Long,
    val currency: String,
    val acceptedPrice: Double,
    val approvedCharges: Double,
    val amountDue: Double,
    val paid: Double,
    val refunded: Double,
    val outstanding: Double,
    /** Oldest first, as the server sends them. */
    val payments: List<Payment>,
    val charges: List<Charge>,
    val refunds: List<Refund>
) {
    /** Display order: the active payment first, then newest first. */
    val paymentsForDisplay: List<Payment>
        get() = payments.sortedWith(compareByDescending<Payment> { it.status.isActive }.thenByDescending { it.createdAt.orEmpty() })
    val activePayment: Payment? get() = payments.firstOrNull { it.status.isActive }
}

// ── Disputes (§14) ─────────────────────────────────────────────────────────────────────────────────
enum class DisputeType(private val en: String) {
    ORDER_DISPUTE("Order"),
    PAYMENT_DISPUTE("Payment"),
    SERVICE_DISPUTE("Service quality"),
    PRODUCT_DISPUTE("Product / parts"),
    REFUND_DISPUTE("Refund"),
    WARRANTY_DISPUTE("Warranty"),
    UNKNOWN("Other");

    val label: String get() = tr(en)

    /** PAYMENT and REFUND disputes belong to FINANCE admins, the others to SUPPORT admins. */
    val isFinance: Boolean get() = this == PAYMENT_DISPUTE || this == REFUND_DISPUTE

    companion object {
        fun of(wire: String?) = wireEnum(wire, UNKNOWN)
        /** Types a party can open directly (WARRANTY_DISPUTE comes from escalating a claim, but is allowed too). */
        val openable = listOf(ORDER_DISPUTE, PAYMENT_DISPUTE, SERVICE_DISPUTE, PRODUCT_DISPUTE, REFUND_DISPUTE, WARRANTY_DISPUTE)
    }
}

enum class DisputeStatus(private val en: String, val tone: Tone) {
    OPEN("Open", Tone.Warning),
    UNDER_REVIEW("Under review", Tone.Info),
    WAITING_CUSTOMER("Waiting for the customer", Tone.Brand),
    WAITING_PROVIDER("Waiting for the provider", Tone.Brand),
    RESOLVED("Resolved", Tone.Success),
    REJECTED("Rejected", Tone.Danger),
    CANCELED("Canceled", Tone.Neutral),
    UNKNOWN("Unknown", Tone.Neutral);

    val label: String get() = tr(en)

    val isOpen: Boolean get() = this == OPEN || this == UNDER_REVIEW || this == WAITING_CUSTOMER || this == WAITING_PROVIDER

    companion object {
        fun of(wire: String?) = wireEnum(wire, UNKNOWN)
        val filters = listOf(OPEN, UNDER_REVIEW, WAITING_CUSTOMER, WAITING_PROVIDER, RESOLVED, REJECTED, CANCELED)
        /** Statuses an admin may move an open dispute to (closing goes through resolve / reject). */
        val adminSettable = listOf(UNDER_REVIEW, WAITING_CUSTOMER, WAITING_PROVIDER)
    }
}

enum class DisputeOutcome(private val en: String) {
    PAYMENT_CONFIRMED("Payment confirmed (the money arrived)"),
    PAYMENT_REJECTED("Payment rejected (no money arrived)"),
    REFUND_CUSTOMER("Refund the customer"),
    IN_FAVOUR_OF_PROVIDER("In favour of the provider"),
    IN_FAVOUR_OF_CUSTOMER("In favour of the customer, no refund"),
    NO_ACTION("No action"),
    UNKNOWN("Unknown");

    val label: String get() = tr(en)

    /** Needs a FINANCE admin. */
    val isFinancial: Boolean get() = this == PAYMENT_CONFIRMED || this == PAYMENT_REJECTED || this == REFUND_CUSTOMER
    val needsPayment: Boolean get() = this == PAYMENT_CONFIRMED || this == PAYMENT_REJECTED

    companion object {
        fun of(wire: String?): DisputeOutcome? = wire?.let { wireEnum(it, UNKNOWN) }
        val choosable = listOf(PAYMENT_CONFIRMED, PAYMENT_REJECTED, REFUND_CUSTOMER, IN_FAVOUR_OF_PROVIDER, IN_FAVOUR_OF_CUSTOMER, NO_ACTION)
    }
}

enum class EvidenceKind(private val en: String) {
    IMAGE("Image"),
    VIDEO("Video"),
    DOCUMENT("Document"),
    PAYMENT_PROOF("Payment proof"),
    MESSAGE("Chat message"),
    INVOICE("Invoice"),
    SERVICE_EVIDENCE("Service evidence"),
    TEXT("Written statement"),
    UNKNOWN("Other");

    val label: String get() = tr(en)

    companion object {
        fun of(wire: String?) = wireEnum(wire, UNKNOWN)
        val choosable = listOf(TEXT, IMAGE, VIDEO, DOCUMENT, PAYMENT_PROOF, MESSAGE, INVOICE, SERVICE_EVIDENCE)
    }
}

data class DisputeEvidence(
    val id: Long,
    val submittedBy: Long?,
    val kind: EvidenceKind,
    val hasFile: Boolean,
    val contentType: String?,
    val messageId: Long?,
    val paymentProofId: Long?,
    val note: String?,
    val createdAt: String?
) {
    val filePath: String get() = "/dispute-evidence/$id/file"
}

data class Dispute(
    val id: Long,
    val orderId: Long,
    val paymentId: Long?,
    val customerId: Long?,
    val providerId: Long?,
    val openedBy: Long?,
    val type: DisputeType,
    val status: DisputeStatus,
    val reason: String,
    val description: String?,
    val resolution: String?,
    val outcome: DisputeOutcome?,
    val createdAt: String?,
    val updatedAt: String?,
    val resolvedAt: String?,
    val evidence: List<DisputeEvidence>
)

data class DisputeDraft(val type: DisputeType, val reason: String, val description: String?, val paymentId: Long?)

data class EvidenceDraft(
    val kind: EvidenceKind,
    val file: com.wadii.core.UploadFile?,
    val messageId: Long?,
    val paymentProofId: Long?,
    val note: String?
)

// ── Warranty and returns (§15) ─────────────────────────────────────────────────────────────────────
enum class WarrantyStatus(private val en: String, val tone: Tone) {
    ACTIVE("Active", Tone.Success),
    EXPIRED("Expired", Tone.Neutral),
    VOID("Void", Tone.Danger),
    UNKNOWN("Unknown", Tone.Neutral);

    val label: String get() = tr(en)

    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

data class Warranty(
    val id: Long,
    val orderId: Long,
    val startDate: String?,
    val endDate: String?,
    val terms: String?,
    val status: WarrantyStatus,
    /** Server-computed: a claim can be filed today. */
    val validToday: Boolean
)

enum class ClaimStatus(private val en: String, val tone: Tone) {
    SUBMITTED("Waiting for the provider", Tone.Warning),
    ACCEPTED("Accepted", Tone.Info),
    REJECTED("Rejected", Tone.Danger),
    RESOLVED("Resolved", Tone.Success),
    ESCALATED("Escalated to a dispute", Tone.Brand),
    UNKNOWN("Unknown", Tone.Neutral);

    val label: String get() = tr(en)

    val escalatable: Boolean get() = this == SUBMITTED || this == ACCEPTED || this == REJECTED

    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

data class WarrantyClaim(
    val id: Long,
    val description: String,
    val status: ClaimStatus,
    val providerResponse: String?,
    val disputeId: Long?,
    val createdAt: String?,
    val decidedAt: String?
)

enum class ReturnStatus(private val en: String, val tone: Tone) {
    REQUESTED("Requested", Tone.Warning),
    APPROVED("Approved", Tone.Info),
    REJECTED("Rejected", Tone.Danger),
    RECEIVED("Received by the provider", Tone.Success),
    CLOSED("Closed", Tone.Neutral),
    UNKNOWN("Unknown", Tone.Neutral);

    val label: String get() = tr(en)

    val closable: Boolean get() = this == RECEIVED || this == REJECTED

    companion object { fun of(wire: String?) = wireEnum(wire, UNKNOWN) }
}

data class ReturnRequest(
    val id: Long,
    val orderId: Long,
    val description: String,
    val status: ReturnStatus,
    val refundId: Long?,
    val decisionNote: String?,
    val createdAt: String?,
    val decidedAt: String?
)
