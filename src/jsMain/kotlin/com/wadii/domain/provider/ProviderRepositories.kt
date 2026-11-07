package com.wadii.domain.provider

import com.wadii.core.network.Page
import com.wadii.domain.shared.DocumentType
import com.wadii.domain.shared.LedgerEntry
import com.wadii.domain.shared.LedgerStatus
import com.wadii.domain.shared.LedgerType
import com.wadii.domain.shared.PaymentMethod
import com.wadii.domain.shared.ProviderApplication
import com.wadii.domain.shared.ProviderDocument
import com.wadii.domain.shared.ProviderSubscription
import com.wadii.utils.RequestState

/** Application, business profile, services, vehicle support, policy and branches (API_V1 §5). */
interface ProviderBusinessRepository {
    /** 404 `PROVIDER_NOT_FOUND` when the user never started an application. */
    suspend fun application(): RequestState<ProviderApplication>
    /** Create or update while DRAFT / REJECTED. */
    suspend fun saveApplication(input: ApplicationInput): RequestState<ProviderApplication>
    suspend fun addDocument(type: DocumentType, fileKey: String): RequestState<ProviderDocument>
    suspend fun deleteDocument(id: Long): RequestState<Unit>
    suspend fun submitApplication(): RequestState<ProviderApplication>

    suspend fun profile(): RequestState<ProviderApplication>
    suspend fun updateProfile(description: String?, phone: String?, acceptingOrders: Boolean?): RequestState<ProviderApplication>
    suspend fun updateServices(categoryIds: List<Long>): RequestState<ProviderApplication>
    suspend fun vehicleSupport(): RequestState<List<VehicleSupport>>
    /** An empty list means "supports all vehicles". */
    suspend fun saveVehicleSupport(items: List<VehicleSupportInput>): RequestState<List<VehicleSupport>>
    /** Null when no policy version exists yet (the server answers 404). */
    suspend fun policy(): RequestState<ProviderPolicy?>
    /** Every save creates a new version. */
    suspend fun savePolicy(input: PolicyInput): RequestState<ProviderPolicy>

    suspend fun branches(): RequestState<List<Branch>>
    suspend fun createBranch(input: BranchInput): RequestState<Branch>
    suspend fun updateBranch(id: Long, input: BranchInput): RequestState<Branch>
    suspend fun saveHours(id: Long, hours: List<WorkingHours>): RequestState<Branch>
}

/** Request inbox and offers (API_V1 §7). */
interface ProviderWorkRepository {
    suspend fun requests(status: TargetStatus?, page: Int): RequestState<Page<ProviderRequestSummary>>
    /** Marks this provider's target VIEWED. */
    suspend fun request(requestId: Long): RequestState<ProviderRequestView>
    suspend fun declineRequest(requestId: Long): RequestState<Unit>
    suspend fun createOffer(requestId: Long, input: OfferInput): RequestState<ProviderOffer>
    suspend fun updateOffer(offerId: Long, input: OfferInput): RequestState<ProviderOffer>
    suspend fun withdrawOffer(offerId: Long): RequestState<ProviderOffer>
    suspend fun offers(status: OfferStatus?, page: Int): RequestState<Page<ProviderOffer>>
}

/** Dashboard, subscription and ledger (API_V1 §13). */
interface ProviderFinanceRepository {
    suspend fun dashboard(days: Int): RequestState<ProviderDashboard>
    suspend fun subscription(): RequestState<ProviderSubscription>
    suspend fun ledger(type: LedgerType?, status: LedgerStatus?, page: Int): RequestState<Page<LedgerEntry>>
    /** Records the provider's claim; WaDii finance settles it later. */
    suspend fun reportPaid(entryId: Long, method: PaymentMethod, reference: String?): RequestState<LedgerEntry>
}
