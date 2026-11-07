package com.wadii.data.money

import com.wadii.domain.money.*
import com.wadii.domain.shared.OrderRef
import com.wadii.domain.shared.OrderRelation
import com.wadii.domain.shared.OrderStatus
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

// DTOs with the exact field names of the backend records:
//   payment/dto/PaymentDtos.java (PayeeView, ProofView, PaymentView, RefundView, ChargeView, InvoiceView, OrderFinancials,
//   SelectMethodRequest, RejectRequest, RefundRequest, DecisionRequest, ChargeRequest),
//   dispute/DisputeService.java (DisputeView, EvidenceView, OpenRequest, StatusRequest, ResolveRequest),
//   warranty/WarrantyService.java (WarrantyView, ClaimView, ClaimRequest, ClaimDecision, ReturnView, ReturnCreate,
//   ReturnDecision, ReturnReceived). BigDecimal -> Double, Instant/LocalDate -> String, enums -> String.

// ── Payments ───────────────────────────────────────────────────────────────────────────────────────
@Serializable
data class PayeeViewDto(@SerialName("accountName") val accountName: String? = null, @SerialName("accountIdentifier") val accountIdentifier: String? = null)

@Serializable
data class ProofViewDto(
    @SerialName("id") val id: Long,
    @SerialName("contentType") val contentType: String? = null,
    @SerialName("transactionReference") val transactionReference: String? = null,
    @SerialName("senderIdentifier") val senderIdentifier: String? = null,
    @SerialName("note") val note: String? = null,
    @SerialName("uploadedBy") val uploadedBy: Long? = null,
    @SerialName("uploadedAt") val uploadedAt: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("reviewedAt") val reviewedAt: String? = null,
    @SerialName("rejectionReason") val rejectionReason: String? = null
)

@Serializable
data class PaymentViewDto(
    @SerialName("id") val id: Long,
    @SerialName("orderId") val orderId: Long,
    @SerialName("method") val method: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("amount") val amount: Double = 0.0,
    @SerialName("currency") val currency: String? = null,
    @SerialName("amountPaid") val amountPaid: Double = 0.0,
    @SerialName("amountRefunded") val amountRefunded: Double = 0.0,
    @SerialName("remainingAmount") val remainingAmount: Double = 0.0,
    @SerialName("payee") val payee: PayeeViewDto? = null,
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("methodSelectedAt") val methodSelectedAt: String? = null,
    @SerialName("submittedAt") val submittedAt: String? = null,
    @SerialName("confirmedAt") val confirmedAt: String? = null,
    @SerialName("confirmedBy") val confirmedBy: Long? = null,
    @SerialName("rejectedAt") val rejectedAt: String? = null,
    @SerialName("rejectionReason") val rejectionReason: String? = null,
    @SerialName("disputedAt") val disputedAt: String? = null,
    @SerialName("closedAt") val closedAt: String? = null,
    @SerialName("proofs") val proofs: List<ProofViewDto> = emptyList()
)

@Serializable
data class SelectMethodRequestDto(@SerialName("method") val method: String)

@Serializable
data class RejectRequestDto(@SerialName("reason") val reason: String)

@Serializable
data class RefundViewDto(
    @SerialName("id") val id: Long,
    @SerialName("paymentId") val paymentId: Long? = null,
    @SerialName("orderId") val orderId: Long,
    @SerialName("amount") val amount: Double = 0.0,
    @SerialName("currency") val currency: String? = null,
    @SerialName("reason") val reason: String? = null,
    @SerialName("source") val source: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("disputeId") val disputeId: Long? = null,
    @SerialName("requestedBy") val requestedBy: Long? = null,
    @SerialName("approvedBy") val approvedBy: Long? = null,
    @SerialName("decisionNote") val decisionNote: String? = null,
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("approvedAt") val approvedAt: String? = null,
    @SerialName("processedAt") val processedAt: String? = null
)

@Serializable
data class RefundRequestDto(@SerialName("paymentId") val paymentId: Long? = null, @SerialName("amount") val amount: Double, @SerialName("reason") val reason: String)

/** `DecisionRequest {approve, note?}` — shared by refunds and charges (charges ignore the note). */
@Serializable
data class DecisionRequestDto(@SerialName("approve") val approve: Boolean, @SerialName("note") val note: String? = null)

@Serializable
data class ChargeViewDto(
    @SerialName("id") val id: Long,
    @SerialName("orderId") val orderId: Long,
    @SerialName("amount") val amount: Double = 0.0,
    @SerialName("currency") val currency: String? = null,
    @SerialName("reason") val reason: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("requestedBy") val requestedBy: Long? = null,
    @SerialName("decidedBy") val decidedBy: Long? = null,
    @SerialName("decidedAt") val decidedAt: String? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

@Serializable
data class ChargeRequestDto(@SerialName("amount") val amount: Double, @SerialName("reason") val reason: String)

@Serializable
data class InvoiceViewDto(
    @SerialName("id") val id: Long,
    @SerialName("invoiceNumber") val invoiceNumber: String? = null,
    @SerialName("orderId") val orderId: Long,
    @SerialName("providerId") val providerId: Long? = null,
    @SerialName("customerId") val customerId: Long? = null,
    @SerialName("subtotal") val subtotal: Double = 0.0,
    @SerialName("discount") val discount: Double = 0.0,
    @SerialName("additionalCharges") val additionalCharges: Double = 0.0,
    @SerialName("refunds") val refunds: Double = 0.0,
    @SerialName("total") val total: Double = 0.0,
    @SerialName("paid") val paid: Double = 0.0,
    @SerialName("remaining") val remaining: Double = 0.0,
    @SerialName("platformFee") val platformFee: Double = 0.0,
    @SerialName("providerNet") val providerNet: Double = 0.0,
    @SerialName("currency") val currency: String? = null,
    @SerialName("issuedAt") val issuedAt: String? = null
)

@Serializable
data class OrderFinancialsDto(
    @SerialName("orderId") val orderId: Long,
    @SerialName("currency") val currency: String? = null,
    @SerialName("acceptedPrice") val acceptedPrice: Double = 0.0,
    @SerialName("approvedCharges") val approvedCharges: Double = 0.0,
    @SerialName("amountDue") val amountDue: Double = 0.0,
    @SerialName("paid") val paid: Double = 0.0,
    @SerialName("refunded") val refunded: Double = 0.0,
    @SerialName("outstanding") val outstanding: Double = 0.0,
    @SerialName("payments") val payments: List<PaymentViewDto> = emptyList(),
    @SerialName("charges") val charges: List<ChargeViewDto> = emptyList(),
    @SerialName("refunds") val refunds: List<RefundViewDto> = emptyList()
)

/** The subset of `OrderView` (order/dto) the money screens need to know the caller's side. */
@Serializable
data class OrderRelationDto(
    @SerialName("id") val id: Long,
    @SerialName("status") val status: String? = null,
    @SerialName("relation") val relation: String? = null,
    @SerialName("currency") val currency: String? = null,
    @SerialName("acceptedResponseId") val acceptedResponseId: Long? = null,
    @SerialName("acceptedProviderId") val acceptedProviderId: Long? = null,
    @SerialName("providerCompletedAt") val providerCompletedAt: String? = null,
    @SerialName("completedAt") val completedAt: String? = null
)

// ── Disputes ───────────────────────────────────────────────────────────────────────────────────────
@Serializable
data class EvidenceViewDto(
    @SerialName("id") val id: Long,
    @SerialName("submittedBy") val submittedBy: Long? = null,
    @SerialName("kind") val kind: String? = null,
    @SerialName("hasFile") val hasFile: Boolean = false,
    @SerialName("contentType") val contentType: String? = null,
    @SerialName("messageId") val messageId: Long? = null,
    @SerialName("paymentProofId") val paymentProofId: Long? = null,
    @SerialName("note") val note: String? = null,
    @SerialName("createdAt") val createdAt: String? = null
)

@Serializable
data class DisputeViewDto(
    @SerialName("id") val id: Long,
    @SerialName("orderId") val orderId: Long,
    @SerialName("paymentId") val paymentId: Long? = null,
    @SerialName("customerId") val customerId: Long? = null,
    @SerialName("providerId") val providerId: Long? = null,
    @SerialName("openedBy") val openedBy: Long? = null,
    @SerialName("type") val type: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("reason") val reason: String? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("resolution") val resolution: String? = null,
    @SerialName("resolutionOutcome") val resolutionOutcome: String? = null,
    @SerialName("resolvedBy") val resolvedBy: Long? = null,
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("updatedAt") val updatedAt: String? = null,
    @SerialName("resolvedAt") val resolvedAt: String? = null,
    @SerialName("evidence") val evidence: List<EvidenceViewDto> = emptyList()
)

@Serializable
data class OpenDisputeRequestDto(
    @SerialName("type") val type: String,
    @SerialName("reason") val reason: String,
    @SerialName("description") val description: String? = null,
    @SerialName("paymentId") val paymentId: Long? = null
)

@Serializable
data class DisputeStatusRequestDto(@SerialName("status") val status: String, @SerialName("note") val note: String? = null)

@Serializable
data class ResolveRequestDto(@SerialName("outcome") val outcome: String, @SerialName("resolution") val resolution: String, @SerialName("refundAmount") val refundAmount: Double? = null)

// ── Warranty and returns ───────────────────────────────────────────────────────────────────────────
@Serializable
data class WarrantyViewDto(
    @SerialName("id") val id: Long,
    @SerialName("orderId") val orderId: Long,
    @SerialName("providerId") val providerId: Long? = null,
    @SerialName("startDate") val startDate: String? = null,
    @SerialName("endDate") val endDate: String? = null,
    @SerialName("terms") val terms: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("validToday") val validToday: Boolean = false
)

@Serializable
data class ClaimViewDto(
    @SerialName("id") val id: Long,
    @SerialName("warrantyId") val warrantyId: Long? = null,
    @SerialName("description") val description: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("providerResponse") val providerResponse: String? = null,
    @SerialName("disputeId") val disputeId: Long? = null,
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("decidedAt") val decidedAt: String? = null
)

@Serializable
data class DescriptionRequestDto(@SerialName("description") val description: String)

@Serializable
data class ClaimDecisionDto(@SerialName("accept") val accept: Boolean, @SerialName("response") val response: String? = null)

@Serializable
data class ReturnViewDto(
    @SerialName("id") val id: Long,
    @SerialName("orderId") val orderId: Long,
    @SerialName("description") val description: String? = null,
    @SerialName("status") val status: String? = null,
    @SerialName("refundId") val refundId: Long? = null,
    @SerialName("decisionNote") val decisionNote: String? = null,
    @SerialName("createdAt") val createdAt: String? = null,
    @SerialName("decidedAt") val decidedAt: String? = null
)

@Serializable
data class ReturnReceivedDto(@SerialName("refundAmount") val refundAmount: Double? = null)

// ── Mappers ────────────────────────────────────────────────────────────────────────────────────────
private const val EGP = "EGP"

internal fun ProofViewDto.toDomain() = PaymentProof(
    id, contentType, transactionReference, senderIdentifier, note, uploadedAt, ProofStatus.of(status), reviewedAt, rejectionReason
)

internal fun PaymentViewDto.toDomain() = Payment(
    id = id, orderId = orderId, method = PaymentMethod.of(method), status = PaymentStatus.of(status),
    amount = amount, currency = currency ?: EGP, amountPaid = amountPaid, amountRefunded = amountRefunded,
    remainingAmount = remainingAmount,
    payee = payee?.accountIdentifier?.takeIf { it.isNotBlank() }?.let { Payee(payee.accountName, it) },
    createdAt = createdAt, methodSelectedAt = methodSelectedAt, submittedAt = submittedAt, confirmedAt = confirmedAt,
    rejectedAt = rejectedAt, rejectionReason = rejectionReason, disputedAt = disputedAt, closedAt = closedAt,
    proofs = proofs.map { it.toDomain() }
)

internal fun ChargeViewDto.toDomain() = Charge(id, orderId, amount, currency ?: EGP, reason.orEmpty(), ChargeStatus.of(status), decidedAt, createdAt)

internal fun RefundViewDto.toDomain() = Refund(
    id, paymentId, orderId, amount, currency ?: EGP, reason.orEmpty(), RefundSource.of(source), RefundStatus.of(status),
    disputeId, decisionNote, createdAt, approvedAt, processedAt
)

internal fun InvoiceViewDto.toDomain() = Invoice(
    id, invoiceNumber.orEmpty(), orderId, subtotal, discount, additionalCharges, refunds, total, paid, remaining,
    platformFee, providerNet, currency ?: EGP, issuedAt
)

internal fun OrderFinancialsDto.toDomain() = OrderFinancials(
    orderId, currency ?: EGP, acceptedPrice, approvedCharges, amountDue, paid, refunded, outstanding,
    payments.map { it.toDomain() }, charges.map { it.toDomain() }, refunds.map { it.toDomain() }
)

internal fun OrderRelationDto.toDomain() = OrderRef(
    id = id, status = OrderStatus.of(status), relation = OrderRelation.of(relation), currency = currency ?: EGP,
    acceptedResponseId = acceptedResponseId, acceptedProviderId = acceptedProviderId, completedAt = completedAt,
    providerMarkedDone = providerCompletedAt != null
)

internal fun EvidenceViewDto.toDomain() = DisputeEvidence(id, submittedBy, EvidenceKind.of(kind), hasFile, contentType, messageId, paymentProofId, note, createdAt)

internal fun DisputeViewDto.toDomain() = Dispute(
    id, orderId, paymentId, customerId, providerId, openedBy, DisputeType.of(type), DisputeStatus.of(status), reason.orEmpty(),
    description, resolution, DisputeOutcome.of(resolutionOutcome), createdAt, updatedAt, resolvedAt, evidence.map { it.toDomain() }
)

internal fun WarrantyViewDto.toDomain() = Warranty(id, orderId, startDate, endDate, terms, WarrantyStatus.of(status), validToday)

internal fun ClaimViewDto.toDomain() = WarrantyClaim(id, description.orEmpty(), ClaimStatus.of(status), providerResponse, disputeId, createdAt, decidedAt)

internal fun ReturnViewDto.toDomain() = ReturnRequest(id, orderId, description.orEmpty(), ReturnStatus.of(status), refundId, decisionNote, createdAt, decidedAt)
