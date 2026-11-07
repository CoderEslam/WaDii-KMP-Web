package com.wadii.domain.money

import com.wadii.core.UploadFile
import com.wadii.core.network.Page
import com.wadii.domain.shared.OrderRef
import com.wadii.utils.RequestState

/** Payments, additional charges, refunds and invoices (§9-§12). Every mutation returns the server's new view. */
interface PaymentsRepository {
    suspend fun financials(orderId: Long): RequestState<OrderFinancials>
    suspend fun payment(id: Long): RequestState<Payment>
    /** Provider: payments received; customer: own payments. Newest first. */
    suspend fun mine(page: Int, size: Int = 20): RequestState<Page<Payment>>
    /** 422 PAYMENT_ACCOUNT_MISSING when the provider has no account for a transfer method. May return a new payment. */
    suspend fun selectMethod(paymentId: Long, method: PaymentMethod): RequestState<Payment>
    suspend fun uploadProof(paymentId: Long, file: UploadFile, transactionReference: String?, senderIdentifier: String?, note: String?): RequestState<Payment>
    suspend fun confirm(paymentId: Long): RequestState<Payment>
    suspend fun reject(paymentId: Long, reason: String): RequestState<Payment>
    /** FINANCE_ADMIN. */
    suspend fun adminPayments(status: PaymentStatus?, page: Int, size: Int = 20): RequestState<Page<Payment>>

    suspend fun charges(orderId: Long): RequestState<List<Charge>>
    suspend fun requestCharge(orderId: Long, amount: Double, reason: String): RequestState<Charge>
    suspend fun decideCharge(chargeId: Long, approve: Boolean): RequestState<Charge>
    suspend fun cancelCharge(chargeId: Long): RequestState<Charge>

    suspend fun requestRefund(orderId: Long, paymentId: Long?, amount: Double, reason: String): RequestState<Refund>
    suspend fun refund(id: Long): RequestState<Refund>
    suspend fun decideRefund(id: Long, approve: Boolean, note: String?): RequestState<Refund>
    suspend fun completeRefund(id: Long): RequestState<Refund>
    /** FINANCE_ADMIN. */
    suspend fun adminRefunds(status: RefundStatus?, page: Int, size: Int = 20): RequestState<Page<Refund>>

    /** 404 INVOICE_NOT_FOUND until the order is completed. */
    suspend fun invoice(orderId: Long): RequestState<Invoice>

    /**
     * How the caller relates to an order (`GET /orders/{id}`, only the fields money screens need). Used by the
     * standalone payment / refund screens to decide which side's actions to show.
     */
    suspend fun orderRef(orderId: Long): RequestState<OrderRef>
}

/** Disputes (§14). */
interface DisputesRepository {
    suspend fun open(orderId: Long, draft: DisputeDraft): RequestState<Dispute>
    suspend fun mine(page: Int, size: Int = 20): RequestState<Page<Dispute>>
    suspend fun dispute(id: Long): RequestState<Dispute>
    suspend fun addEvidence(disputeId: Long, draft: EvidenceDraft): RequestState<DisputeEvidence>
    suspend fun cancel(id: Long): RequestState<Dispute>

    /** SUPPORT or FINANCE admins; empty [statuses] = the open ones (server default). Oldest first. */
    suspend fun adminList(statuses: Set<DisputeStatus>, page: Int, size: Int = 20): RequestState<Page<Dispute>>
    suspend fun adminSetStatus(id: Long, status: DisputeStatus, note: String?): RequestState<Dispute>
    suspend fun adminResolve(id: Long, outcome: DisputeOutcome, resolution: String, refundAmount: Double?): RequestState<Dispute>
    suspend fun adminReject(id: Long, resolution: String): RequestState<Dispute>
}

/** Warranty claims and product returns (§15). */
interface AftercareRepository {
    /** 404 WARRANTY_NOT_FOUND when the order has none. */
    suspend fun warranty(orderId: Long): RequestState<Warranty>
    suspend fun claims(orderId: Long): RequestState<List<WarrantyClaim>>
    suspend fun fileClaim(orderId: Long, description: String): RequestState<WarrantyClaim>
    suspend fun decideClaim(claimId: Long, accept: Boolean, response: String?): RequestState<WarrantyClaim>
    suspend fun resolveClaim(claimId: Long): RequestState<WarrantyClaim>
    suspend fun escalateClaim(claimId: Long): RequestState<WarrantyClaim>

    suspend fun returns(orderId: Long): RequestState<List<ReturnRequest>>
    suspend fun requestReturn(orderId: Long, description: String): RequestState<ReturnRequest>
    suspend fun decideReturn(returnId: Long, approve: Boolean, note: String?): RequestState<ReturnRequest>
    suspend fun markReturnReceived(returnId: Long, refundAmount: Double?): RequestState<ReturnRequest>
    suspend fun closeReturn(returnId: Long): RequestState<ReturnRequest>
}
