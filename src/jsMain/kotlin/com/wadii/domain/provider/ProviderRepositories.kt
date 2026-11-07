package com.wadii.domain.provider

import com.wadii.core.UploadFile
import com.wadii.core.network.Page
import com.wadii.utils.RequestState

/** PROVIDER: own profile, branches, receiving accounts, documents, stats, invited orders and promotions (§5.3, §20). */
interface ProviderWorkspaceRepository {
    suspend fun me(): RequestState<ProviderProfile>
    /** Null fields are left unchanged. Radius 1..500 km. */
    suspend fun update(name: String?, description: String?, serviceRadiusKm: Double?): RequestState<ProviderProfile>
    /** Replaces the list; active catalog services only. */
    suspend fun setServices(serviceIds: List<Long>): RequestState<ProviderProfile>
    suspend fun setAvailability(acceptingOrders: Boolean): RequestState<ProviderProfile>
    /** Replaces the list; at most 10 http(s) links. */
    suspend fun setLinks(links: List<String>): RequestState<ProviderProfile>

    suspend fun addBranch(draft: BranchDraft): RequestState<Branch>
    suspend fun updateBranch(id: Long, draft: BranchDraft): RequestState<Branch>
    /** Branches are history: DELETE deactivates. */
    suspend fun deactivateBranch(id: Long): RequestState<Branch>

    suspend fun paymentAccounts(): RequestState<List<PaymentAccount>>
    suspend fun savePaymentAccount(method: ReceivingMethod, accountName: String, accountIdentifier: String, instructions: String?): RequestState<PaymentAccount>
    suspend fun deactivatePaymentAccount(method: ReceivingMethod): RequestState<PaymentAccount>

    suspend fun documents(): RequestState<List<ProviderDocument>>
    /** jpg / png / webp / pdf up to 10 MB. */
    suspend fun uploadDocument(type: DocumentType, file: UploadFile): RequestState<ProviderDocument>

    suspend fun stats(): RequestState<ProviderStats>
    suspend fun invitedOrders(scope: InvitedScope, page: Int, size: Int = 20): RequestState<Page<InvitedOrder>>

    /** `GET /offers?providerId=` lists every promotion of the provider. */
    suspend fun promotions(providerId: Long, page: Int, size: Int = 20): RequestState<Page<Promotion>>
    suspend fun createPromotion(draft: PromotionDraft): RequestState<Promotion>
    suspend fun updatePromotion(id: Long, draft: PromotionDraft): RequestState<Promotion>
    suspend fun deletePromotion(id: Long): RequestState<Unit>
}

/** PROVIDER: the own offer on one order (§7) and the invitation. */
interface ProviderOffersRepository {
    /** `GET /orders/{id}` as the invited / accepted provider (marks the invitation VIEWED). */
    suspend fun order(orderId: Long): RequestState<InvitedOrder>
    /** Success(null) when no offer was sent yet (404 RESPONSE_NOT_FOUND). */
    suspend fun myOffer(orderId: Long): RequestState<MyOffer?>
    suspend fun submit(orderId: Long, draft: OfferDraft): RequestState<MyOffer>
    suspend fun update(responseId: Long, draft: OfferDraft): RequestState<MyOffer>
    suspend fun withdraw(responseId: Long): RequestState<MyOffer>
    suspend fun declineInvitation(orderId: Long): RequestState<Unit>
    suspend fun sent(page: Int, size: Int = 20): RequestState<Page<MyOffer>>
}

/** SUPPORT_ADMIN: provider verification and status (§5.4). */
interface AdminProvidersRepository {
    suspend fun list(verification: VerificationStatus?, status: ProviderStatus?, page: Int, size: Int = 20): RequestState<Page<ProviderProfile>>
    suspend fun get(id: Long): RequestState<ProviderProfile>
    suspend fun documents(id: Long): RequestState<List<ProviderDocument>>
    /** [decision] is VERIFIED or REJECTED. */
    suspend fun verify(id: Long, decision: VerificationStatus, reason: String?): RequestState<ProviderProfile>
    suspend fun changeStatus(id: Long, status: ProviderStatus, reason: String?): RequestState<ProviderStatusChange>
}
