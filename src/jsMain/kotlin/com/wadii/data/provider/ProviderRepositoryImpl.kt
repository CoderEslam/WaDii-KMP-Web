package com.wadii.data.provider

import com.wadii.core.UploadFile
import com.wadii.core.roundMoney
import com.wadii.core.network.ApiClient
import com.wadii.core.network.Page
import com.wadii.core.network.PageDto
import com.wadii.core.network.map
import com.wadii.domain.provider.*
import com.wadii.utils.RequestState
import com.wadii.utils.StatusCode

// `/api/v1/providers/me/...` and `/offers?providerId=` (§5.3, §20).
class ProviderWorkspaceRepositoryImpl(private val api: ApiClient) : ProviderWorkspaceRepository {

    override suspend fun me(): RequestState<ProviderProfile> =
        api.get<ProviderOwnViewDto>("/providers/me").map { it.toDomain() }

    override suspend fun update(name: String?, description: String?, serviceRadiusKm: Double?): RequestState<ProviderProfile> =
        api.patch<UpdateProviderRequestDto, ProviderOwnViewDto>("/providers/me", UpdateProviderRequestDto(name, description, serviceRadiusKm))
            .map { it.toDomain() }

    override suspend fun setServices(serviceIds: List<Long>): RequestState<ProviderProfile> =
        api.put<ServicesRequestDto, ProviderOwnViewDto>("/providers/me/services", ServicesRequestDto(serviceIds)).map { it.toDomain() }

    override suspend fun setAvailability(acceptingOrders: Boolean): RequestState<ProviderProfile> =
        api.put<AvailabilityRequestDto, ProviderOwnViewDto>("/providers/me/availability", AvailabilityRequestDto(acceptingOrders)).map { it.toDomain() }

    override suspend fun setLinks(links: List<String>): RequestState<ProviderProfile> =
        api.put<LinksRequestDto, ProviderOwnViewDto>("/providers/me/links", LinksRequestDto(links)).map { it.toDomain() }

    override suspend fun addBranch(draft: BranchDraft): RequestState<Branch> =
        api.post<BranchRequestDto, BranchViewDto>("/providers/me/branches", draft.toDto()).map { it.toDomain() }

    override suspend fun updateBranch(id: Long, draft: BranchDraft): RequestState<Branch> =
        api.patch<BranchRequestDto, BranchViewDto>("/providers/me/branches/$id", draft.toDto()).map { it.toDomain() }

    override suspend fun deactivateBranch(id: Long): RequestState<Branch> =
        api.delete<BranchViewDto>("/providers/me/branches/$id").map { it.toDomain() }

    override suspend fun paymentAccounts(): RequestState<List<PaymentAccount>> =
        api.get<List<PaymentAccountViewDto>>("/providers/me/payment-accounts").map { l -> l.map { it.toDomain() } }

    override suspend fun savePaymentAccount(
        method: ReceivingMethod, accountName: String, accountIdentifier: String, instructions: String?
    ): RequestState<PaymentAccount> =
        api.put<PaymentAccountRequestDto, PaymentAccountViewDto>(
            "/providers/me/payment-accounts/${method.name}",
            PaymentAccountRequestDto(accountName.trim(), accountIdentifier.trim(), instructions?.trim()?.takeIf { it.isNotEmpty() })
        ).map { it.toDomain() }

    override suspend fun deactivatePaymentAccount(method: ReceivingMethod): RequestState<PaymentAccount> =
        api.delete<PaymentAccountViewDto>("/providers/me/payment-accounts/${method.name}").map { it.toDomain() }

    override suspend fun documents(): RequestState<List<ProviderDocument>> =
        api.get<List<DocumentViewDto>>("/providers/me/documents").map { l -> l.map { it.toDomain() } }

    override suspend fun uploadDocument(type: DocumentType, file: UploadFile): RequestState<ProviderDocument> =
        api.upload<DocumentViewDto>("/providers/me/documents", file, query = mapOf("type" to type.name)).map { it.toDomain() }

    override suspend fun stats(): RequestState<ProviderStats> =
        api.get<StatsViewDto>("/providers/me/stats").map { it.toDomain() }

    override suspend fun invitedOrders(scope: InvitedScope, page: Int, size: Int): RequestState<Page<InvitedOrder>> =
        api.get<PageDto<ProviderOrderViewDto>>("/providers/me/orders", mapOf("scope" to scope.name, "page" to page, "size" to size))
            .map { p -> p.map { it.toDomain() } }

    override suspend fun promotions(providerId: Long, page: Int, size: Int): RequestState<Page<Promotion>> =
        api.get<PageDto<OfferViewDto>>("/offers", mapOf("providerId" to providerId, "page" to page, "size" to size))
            .map { p -> p.map { it.toDomain() } }

    override suspend fun createPromotion(draft: PromotionDraft): RequestState<Promotion> =
        api.post<OfferRequestDto, OfferViewDto>("/providers/me/offers", draft.toDto()).map { it.toDomain() }

    override suspend fun updatePromotion(id: Long, draft: PromotionDraft): RequestState<Promotion> =
        api.patch<OfferRequestDto, OfferViewDto>("/providers/me/offers/$id", draft.toDto()).map { it.toDomain() }

    override suspend fun deletePromotion(id: Long): RequestState<Unit> = api.delete("/providers/me/offers/$id")
}

/** `/api/v1/responses` from the provider side, `/orders/{id}` and the invitation (§6.3, §7). */
class ProviderOffersRepositoryImpl(private val api: ApiClient) : ProviderOffersRepository {

    override suspend fun order(orderId: Long): RequestState<InvitedOrder> =
        api.get<ProviderOrderViewDto>("/orders/$orderId").map { it.toDomain() }

    override suspend fun myOffer(orderId: Long): RequestState<MyOffer?> =
        when (val r = api.get<ResponseViewDto>("/orders/$orderId/my-response")) {
            is RequestState.Success -> RequestState.Success(r.data.toDomain())
            is RequestState.Error ->
                if (r.apiCode == "RESPONSE_NOT_FOUND" || (r.apiCode == null && r.code == StatusCode.NotFound)) RequestState.Success(null) else r
            else -> RequestState.Success(null)
        }

    override suspend fun submit(orderId: Long, draft: OfferDraft): RequestState<MyOffer> =
        api.post<SubmitResponseRequestDto, ResponseViewDto>(
            "/responses",
            SubmitResponseRequestDto(
                orderId = orderId,
                description = draft.description.trim(),
                laborCost = draft.laborCost?.let(::roundMoney),
                partsCost = if (draft.partPrices == null) draft.partsCost?.let(::roundMoney) else null,
                discount = draft.discount?.let(::roundMoney),
                partPrices = draft.partPricesDto(),
                estimatedDurationMinutes = draft.estimatedDurationMinutes,
                expiresAt = draft.expiresAt,
                branchId = draft.branchId,
                proposedAppointmentAt = draft.proposedAppointmentAt
            )
        ).map { it.toDomain() }

    override suspend fun update(responseId: Long, draft: OfferDraft): RequestState<MyOffer> =
        api.patch<UpdateResponseRequestDto, ResponseViewDto>(
            "/responses/$responseId",
            UpdateResponseRequestDto(
                description = draft.description.trim(),
                laborCost = roundMoney(draft.laborCost ?: 0.0),
                partsCost = if (draft.partPrices == null) roundMoney(draft.partsCost ?: 0.0) else null,
                discount = roundMoney(draft.discount ?: 0.0),
                partPrices = draft.partPricesDto(),
                estimatedDurationMinutes = draft.estimatedDurationMinutes,
                expiresAt = draft.expiresAt,
                branchId = draft.branchId,
                proposedAppointmentAt = draft.proposedAppointmentAt
            )
        ).map { it.toDomain() }

    override suspend fun withdraw(responseId: Long): RequestState<MyOffer> =
        api.post<ResponseViewDto>("/responses/$responseId/withdraw").map { it.toDomain() }

    override suspend fun declineInvitation(orderId: Long): RequestState<Unit> =
        api.post("/orders/$orderId/decline-invitation")

    override suspend fun sent(page: Int, size: Int): RequestState<Page<MyOffer>> =
        api.get<PageDto<ResponseViewDto>>("/responses/mine", mapOf("page" to page, "size" to size)).map { p -> p.map { it.toDomain() } }
}

/** `/api/v1/admin/providers` (§5.4, SUPPORT_ADMIN). Document files use `GET /providers/documents/{id}/file`. */
class AdminProvidersRepositoryImpl(private val api: ApiClient) : AdminProvidersRepository {

    override suspend fun list(verification: VerificationStatus?, status: ProviderStatus?, page: Int, size: Int): RequestState<Page<ProviderProfile>> =
        api.get<PageDto<ProviderOwnViewDto>>(
            "/admin/providers",
            mapOf("verificationStatus" to verification?.name, "status" to status?.name, "page" to page, "size" to size)
        ).map { p -> p.map { it.toDomain() } }

    override suspend fun get(id: Long): RequestState<ProviderProfile> =
        api.get<ProviderOwnViewDto>("/admin/providers/$id").map { it.toDomain() }

    override suspend fun documents(id: Long): RequestState<List<ProviderDocument>> =
        api.get<List<DocumentViewDto>>("/admin/providers/$id/documents").map { l -> l.map { it.toDomain() } }

    override suspend fun verify(id: Long, decision: VerificationStatus, reason: String?): RequestState<ProviderProfile> =
        api.post<VerificationDecisionDto, ProviderOwnViewDto>(
            "/admin/providers/$id/verification", VerificationDecisionDto(decision.name, reason?.trim()?.takeIf { it.isNotEmpty() })
        ).map { it.toDomain() }

    override suspend fun changeStatus(id: Long, status: ProviderStatus, reason: String?): RequestState<ProviderStatusChange> =
        api.post<StatusDecisionDto, StatusChangeResultDto>(
            "/admin/providers/$id/status", StatusDecisionDto(status.name, reason?.trim()?.takeIf { it.isNotEmpty() })
        ).map { ProviderStatusChange(it.provider.toDomain(), it.withdrawnOffers, it.assignedOrdersNeedingAction) }
}
