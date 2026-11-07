package com.wadii.data.money

import com.wadii.core.UploadFile
import com.wadii.core.roundMoney
import com.wadii.core.network.ApiClient
import com.wadii.core.network.Page
import com.wadii.core.network.PageDto
import com.wadii.core.network.map
import com.wadii.domain.money.*
import com.wadii.domain.shared.OrderRef
import com.wadii.utils.RequestState

private fun String?.blankToNull(): String? = this?.trim()?.takeIf { it.isNotEmpty() }

/** `/api/v1` payments, charges, refunds, invoice (backend `payment/PaymentController`). */
class PaymentsRepositoryImpl(private val api: ApiClient) : PaymentsRepository {

    override suspend fun financials(orderId: Long): RequestState<OrderFinancials> =
        api.get<OrderFinancialsDto>("/orders/$orderId/financials").map { it.toDomain() }

    override suspend fun payment(id: Long): RequestState<Payment> =
        api.get<PaymentViewDto>("/payments/$id").map { it.toDomain() }

    override suspend fun mine(page: Int, size: Int): RequestState<Page<Payment>> =
        api.get<PageDto<PaymentViewDto>>("/payments/mine", mapOf("page" to page, "size" to size)).map { p -> p.map { it.toDomain() } }

    override suspend fun selectMethod(paymentId: Long, method: PaymentMethod): RequestState<Payment> =
        api.post<SelectMethodRequestDto, PaymentViewDto>("/payments/$paymentId/method", SelectMethodRequestDto(method.name)).map { it.toDomain() }

    override suspend fun uploadProof(
        paymentId: Long, file: UploadFile, transactionReference: String?, senderIdentifier: String?, note: String?
    ): RequestState<Payment> =
        api.upload<PaymentViewDto>(
            "/payments/$paymentId/proofs", file,
            mapOf(
                "transactionReference" to transactionReference.blankToNull(),
                "senderIdentifier" to senderIdentifier.blankToNull(),
                "note" to note.blankToNull()
            )
        ).map { it.toDomain() }

    override suspend fun confirm(paymentId: Long): RequestState<Payment> =
        api.post<PaymentViewDto>("/payments/$paymentId/confirm").map { it.toDomain() }

    override suspend fun reject(paymentId: Long, reason: String): RequestState<Payment> =
        api.post<RejectRequestDto, PaymentViewDto>("/payments/$paymentId/reject", RejectRequestDto(reason.trim())).map { it.toDomain() }

    override suspend fun adminPayments(status: PaymentStatus?, page: Int, size: Int): RequestState<Page<Payment>> =
        api.get<PageDto<PaymentViewDto>>("/admin/payments", mapOf("status" to status?.name, "page" to page, "size" to size))
            .map { p -> p.map { it.toDomain() } }

    // ── charges ────────────────────────────────────────────────────────────────────────────────────
    override suspend fun charges(orderId: Long): RequestState<List<Charge>> =
        api.get<List<ChargeViewDto>>("/orders/$orderId/charges").map { l -> l.map { it.toDomain() } }

    override suspend fun requestCharge(orderId: Long, amount: Double, reason: String): RequestState<Charge> =
        api.post<ChargeRequestDto, ChargeViewDto>("/orders/$orderId/charges", ChargeRequestDto(roundMoney(amount), reason.trim())).map { it.toDomain() }

    override suspend fun decideCharge(chargeId: Long, approve: Boolean): RequestState<Charge> =
        api.post<DecisionRequestDto, ChargeViewDto>("/charges/$chargeId/decision", DecisionRequestDto(approve)).map { it.toDomain() }

    override suspend fun cancelCharge(chargeId: Long): RequestState<Charge> =
        api.post<ChargeViewDto>("/charges/$chargeId/cancel").map { it.toDomain() }

    // ── refunds ────────────────────────────────────────────────────────────────────────────────────
    override suspend fun requestRefund(orderId: Long, paymentId: Long?, amount: Double, reason: String): RequestState<Refund> =
        api.post<RefundRequestDto, RefundViewDto>("/orders/$orderId/refunds", RefundRequestDto(paymentId, roundMoney(amount), reason.trim())).map { it.toDomain() }

    override suspend fun refund(id: Long): RequestState<Refund> =
        api.get<RefundViewDto>("/refunds/$id").map { it.toDomain() }

    override suspend fun decideRefund(id: Long, approve: Boolean, note: String?): RequestState<Refund> =
        api.post<DecisionRequestDto, RefundViewDto>("/refunds/$id/decision", DecisionRequestDto(approve, note.blankToNull())).map { it.toDomain() }

    override suspend fun completeRefund(id: Long): RequestState<Refund> =
        api.post<RefundViewDto>("/refunds/$id/complete").map { it.toDomain() }

    override suspend fun adminRefunds(status: RefundStatus?, page: Int, size: Int): RequestState<Page<Refund>> =
        api.get<PageDto<RefundViewDto>>("/admin/refunds", mapOf("status" to status?.name, "page" to page, "size" to size))
            .map { p -> p.map { it.toDomain() } }

    // ── invoice ────────────────────────────────────────────────────────────────────────────────────
    override suspend fun invoice(orderId: Long): RequestState<Invoice> =
        api.get<InvoiceViewDto>("/orders/$orderId/invoice").map { it.toDomain() }

    override suspend fun orderRef(orderId: Long): RequestState<OrderRef> =
        api.get<OrderRelationDto>("/orders/$orderId").map { it.toDomain() }
}

/** `/api/v1` disputes (backend `dispute/DisputeController`). */
class DisputesRepositoryImpl(private val api: ApiClient) : DisputesRepository {

    override suspend fun open(orderId: Long, draft: DisputeDraft): RequestState<Dispute> =
        api.post<OpenDisputeRequestDto, DisputeViewDto>(
            "/orders/$orderId/disputes",
            OpenDisputeRequestDto(draft.type.name, draft.reason.trim(), draft.description.blankToNull(), draft.paymentId)
        ).map { it.toDomain() }

    override suspend fun mine(page: Int, size: Int): RequestState<Page<Dispute>> =
        api.get<PageDto<DisputeViewDto>>("/disputes/mine", mapOf("page" to page, "size" to size)).map { p -> p.map { it.toDomain() } }

    override suspend fun dispute(id: Long): RequestState<Dispute> =
        api.get<DisputeViewDto>("/disputes/$id").map { it.toDomain() }

    override suspend fun addEvidence(disputeId: Long, draft: EvidenceDraft): RequestState<DisputeEvidence> =
        api.upload<EvidenceViewDto>(
            "/disputes/$disputeId/evidence", draft.file,
            mapOf(
                "kind" to draft.kind.name,
                "messageId" to draft.messageId?.toString(),
                "paymentProofId" to draft.paymentProofId?.toString(),
                "note" to draft.note.blankToNull()
            )
        ).map { it.toDomain() }

    override suspend fun cancel(id: Long): RequestState<Dispute> =
        api.post<DisputeViewDto>("/disputes/$id/cancel").map { it.toDomain() }

    override suspend fun adminList(statuses: Set<DisputeStatus>, page: Int, size: Int): RequestState<Page<Dispute>> =
        api.get<PageDto<DisputeViewDto>>("/admin/disputes", mapOf("status" to statuses.map { it.name }, "page" to page, "size" to size))
            .map { p -> p.map { it.toDomain() } }

    override suspend fun adminSetStatus(id: Long, status: DisputeStatus, note: String?): RequestState<Dispute> =
        api.post<DisputeStatusRequestDto, DisputeViewDto>("/admin/disputes/$id/status", DisputeStatusRequestDto(status.name, note.blankToNull()))
            .map { it.toDomain() }

    override suspend fun adminResolve(id: Long, outcome: DisputeOutcome, resolution: String, refundAmount: Double?): RequestState<Dispute> =
        api.post<ResolveRequestDto, DisputeViewDto>(
            "/admin/disputes/$id/resolve", ResolveRequestDto(outcome.name, resolution.trim(), refundAmount?.let(::roundMoney))
        ).map { it.toDomain() }

    /** `resolution` is a query parameter on this endpoint (backend `@RequestParam String resolution`). */
    override suspend fun adminReject(id: Long, resolution: String): RequestState<Dispute> =
        api.post<DisputeViewDto>("/admin/disputes/$id/reject", mapOf("resolution" to resolution.trim())).map { it.toDomain() }
}

/** `/api/v1` warranty claims and returns (backend `warranty/WarrantyController`). */
class AftercareRepositoryImpl(private val api: ApiClient) : AftercareRepository {

    override suspend fun warranty(orderId: Long): RequestState<Warranty> =
        api.get<WarrantyViewDto>("/orders/$orderId/warranty").map { it.toDomain() }

    override suspend fun claims(orderId: Long): RequestState<List<WarrantyClaim>> =
        api.get<List<ClaimViewDto>>("/orders/$orderId/warranty/claims").map { l -> l.map { it.toDomain() } }

    override suspend fun fileClaim(orderId: Long, description: String): RequestState<WarrantyClaim> =
        api.post<DescriptionRequestDto, ClaimViewDto>("/orders/$orderId/warranty/claims", DescriptionRequestDto(description.trim())).map { it.toDomain() }

    override suspend fun decideClaim(claimId: Long, accept: Boolean, response: String?): RequestState<WarrantyClaim> =
        api.post<ClaimDecisionDto, ClaimViewDto>("/warranty-claims/$claimId/decision", ClaimDecisionDto(accept, response.blankToNull())).map { it.toDomain() }

    override suspend fun resolveClaim(claimId: Long): RequestState<WarrantyClaim> =
        api.post<ClaimViewDto>("/warranty-claims/$claimId/resolve").map { it.toDomain() }

    override suspend fun escalateClaim(claimId: Long): RequestState<WarrantyClaim> =
        api.post<ClaimViewDto>("/warranty-claims/$claimId/escalate").map { it.toDomain() }

    override suspend fun returns(orderId: Long): RequestState<List<ReturnRequest>> =
        api.get<List<ReturnViewDto>>("/orders/$orderId/returns").map { l -> l.map { it.toDomain() } }

    override suspend fun requestReturn(orderId: Long, description: String): RequestState<ReturnRequest> =
        api.post<DescriptionRequestDto, ReturnViewDto>("/orders/$orderId/returns", DescriptionRequestDto(description.trim())).map { it.toDomain() }

    override suspend fun decideReturn(returnId: Long, approve: Boolean, note: String?): RequestState<ReturnRequest> =
        api.post<DecisionRequestDto, ReturnViewDto>("/returns/$returnId/decision", DecisionRequestDto(approve, note.blankToNull())).map { it.toDomain() }

    override suspend fun markReturnReceived(returnId: Long, refundAmount: Double?): RequestState<ReturnRequest> =
        api.post<ReturnReceivedDto, ReturnViewDto>("/returns/$returnId/received", ReturnReceivedDto(refundAmount?.let(::roundMoney))).map { it.toDomain() }

    override suspend fun closeReturn(returnId: Long): RequestState<ReturnRequest> =
        api.post<ReturnViewDto>("/returns/$returnId/close").map { it.toDomain() }
}
