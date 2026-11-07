package com.wadii.data.provider

import com.wadii.core.network.ApiClient
import com.wadii.core.network.ErrorCodes
import com.wadii.core.network.Page
import com.wadii.core.network.PageDto
import com.wadii.core.network.map
import com.wadii.data.shared.LedgerEntryDto
import com.wadii.data.shared.ProviderApplicationDto
import com.wadii.data.shared.ProviderDocumentDto
import com.wadii.data.shared.ProviderSubscriptionDto
import com.wadii.data.shared.ReportPaidBody
import com.wadii.data.shared.toDomain
import com.wadii.domain.provider.ApplicationInput
import com.wadii.domain.provider.Branch
import com.wadii.domain.provider.BranchInput
import com.wadii.domain.provider.OfferInput
import com.wadii.domain.provider.OfferStatus
import com.wadii.domain.provider.PolicyInput
import com.wadii.domain.provider.ProviderBusinessRepository
import com.wadii.domain.provider.ProviderDashboard
import com.wadii.domain.provider.ProviderFinanceRepository
import com.wadii.domain.provider.ProviderOffer
import com.wadii.domain.provider.ProviderPolicy
import com.wadii.domain.provider.ProviderRequestSummary
import com.wadii.domain.provider.ProviderRequestView
import com.wadii.domain.provider.ProviderWorkRepository
import com.wadii.domain.provider.TargetStatus
import com.wadii.domain.provider.VehicleSupport
import com.wadii.domain.provider.VehicleSupportInput
import com.wadii.domain.provider.WorkingHours
import com.wadii.domain.shared.DocumentType
import com.wadii.domain.shared.LedgerEntry
import com.wadii.domain.shared.LedgerStatus
import com.wadii.domain.shared.LedgerType
import com.wadii.domain.shared.PaymentMethod
import com.wadii.domain.shared.ProviderApplication
import com.wadii.domain.shared.ProviderDocument
import com.wadii.domain.shared.ProviderSubscription
import com.wadii.utils.RequestState

private const val PAGE_SIZE = 20

class ProviderBusinessRepositoryImpl(private val api: ApiClient) : ProviderBusinessRepository {
    override suspend fun application(): RequestState<ProviderApplication> =
        api.get<ProviderApplicationDto>("/provider/application").map { it.toDomain() }

    override suspend fun saveApplication(input: ApplicationInput): RequestState<ProviderApplication> =
        api.put<ApplicationBody, ProviderApplicationDto>("/provider/application", input.toBody()).map { it.toDomain() }

    override suspend fun addDocument(type: DocumentType, fileKey: String): RequestState<ProviderDocument> =
        api.post<DocumentBody, ProviderDocumentDto>("/provider/application/documents", DocumentBody(type.name, fileKey)).map { it.toDomain() }

    override suspend fun deleteDocument(id: Long): RequestState<Unit> = api.delete("/provider/application/documents/$id")

    override suspend fun submitApplication(): RequestState<ProviderApplication> =
        api.post<ProviderApplicationDto>("/provider/application/submit").map { it.toDomain() }

    override suspend fun profile(): RequestState<ProviderApplication> =
        api.get<ProviderApplicationDto>("/provider/profile").map { it.toDomain() }

    override suspend fun updateProfile(description: String?, phone: String?, acceptingOrders: Boolean?): RequestState<ProviderApplication> =
        api.patch<ProfilePatchBody, ProviderApplicationDto>("/provider/profile", ProfilePatchBody(description, phone, acceptingOrders)).map { it.toDomain() }

    override suspend fun updateServices(categoryIds: List<Long>): RequestState<ProviderApplication> =
        api.put<ServicesBody, ProviderApplicationDto>("/provider/services", ServicesBody(categoryIds)).map { it.toDomain() }

    override suspend fun vehicleSupport(): RequestState<List<VehicleSupport>> =
        api.get<List<VehicleSupportDto>>("/provider/vehicle-support").map { list -> list.map { it.toDomain() } }

    override suspend fun saveVehicleSupport(items: List<VehicleSupportInput>): RequestState<List<VehicleSupport>> =
        api.put<VehicleSupportBody, List<VehicleSupportDto>>("/provider/vehicle-support", VehicleSupportBody(items.map { it.toBody() }))
            .map { list -> list.map { it.toDomain() } }

    override suspend fun policy(): RequestState<ProviderPolicy?> =
        when (val r = api.get<ProviderPolicyDto>("/provider/policy")) {
            is RequestState.Error -> if (r.apiCode == ErrorCodes.NOT_FOUND) RequestState.Success(null) else r
            else -> r.map { it.toDomain() }
        }

    override suspend fun savePolicy(input: PolicyInput): RequestState<ProviderPolicy> =
        api.put<PolicyBody, ProviderPolicyDto>("/provider/policy", input.toBody()).map { it.toDomain() }

    override suspend fun branches(): RequestState<List<Branch>> =
        api.get<List<BranchDto>>("/provider/branches").map { list -> list.map { it.toDomain() } }

    override suspend fun createBranch(input: BranchInput): RequestState<Branch> =
        api.post<BranchBody, BranchDto>("/provider/branches", input.toBody()).map { it.toDomain() }

    override suspend fun updateBranch(id: Long, input: BranchInput): RequestState<Branch> =
        api.put<BranchBody, BranchDto>("/provider/branches/$id", input.toBody()).map { it.toDomain() }

    override suspend fun saveHours(id: Long, hours: List<WorkingHours>): RequestState<Branch> =
        api.put<HoursBody, BranchDto>("/provider/branches/$id/hours", HoursBody(hours.map { it.toDto() })).map { it.toDomain() }
}

class ProviderWorkRepositoryImpl(private val api: ApiClient) : ProviderWorkRepository {
    override suspend fun requests(status: TargetStatus?, page: Int): RequestState<Page<ProviderRequestSummary>> =
        api.get<PageDto<ProviderRequestSummaryDto>>("/provider/requests", mapOf("status" to status?.name, "page" to page, "size" to PAGE_SIZE))
            .map { p -> p.map { it.toDomain() } }

    override suspend fun request(requestId: Long): RequestState<ProviderRequestView> =
        api.get<ProviderRequestViewDto>("/provider/requests/$requestId").map { it.toDomain() }

    override suspend fun declineRequest(requestId: Long): RequestState<Unit> = api.post("/provider/requests/$requestId/decline")

    override suspend fun createOffer(requestId: Long, input: OfferInput): RequestState<ProviderOffer> =
        api.post<OfferBody, ProviderOfferDto>("/provider/requests/$requestId/offer", input.toBody()).map { it.toDomain() }

    override suspend fun updateOffer(offerId: Long, input: OfferInput): RequestState<ProviderOffer> =
        api.put<OfferBody, ProviderOfferDto>("/provider/offers/$offerId", input.toBody()).map { it.toDomain() }

    override suspend fun withdrawOffer(offerId: Long): RequestState<ProviderOffer> =
        api.post<ProviderOfferDto>("/provider/offers/$offerId/withdraw").map { it.toDomain() }

    override suspend fun offers(status: OfferStatus?, page: Int): RequestState<Page<ProviderOffer>> =
        api.get<PageDto<ProviderOfferDto>>("/provider/offers", mapOf("status" to status?.name, "page" to page, "size" to PAGE_SIZE))
            .map { p -> p.map { it.toDomain() } }
}

class ProviderFinanceRepositoryImpl(private val api: ApiClient) : ProviderFinanceRepository {
    override suspend fun dashboard(days: Int): RequestState<ProviderDashboard> =
        api.get<ProviderDashboardDto>("/provider/dashboard", mapOf("days" to days)).map { it.toDomain() }

    override suspend fun subscription(): RequestState<ProviderSubscription> =
        api.get<ProviderSubscriptionDto>("/provider/subscription").map { it.toDomain() }

    override suspend fun ledger(type: LedgerType?, status: LedgerStatus?, page: Int): RequestState<Page<LedgerEntry>> =
        api.get<PageDto<LedgerEntryDto>>("/provider/ledger", mapOf("type" to type?.name, "status" to status?.name, "page" to page, "size" to PAGE_SIZE))
            .map { p -> p.map { it.toDomain() } }

    override suspend fun reportPaid(entryId: Long, method: PaymentMethod, reference: String?): RequestState<LedgerEntry> =
        api.post<ReportPaidBody, LedgerEntryDto>("/provider/ledger/$entryId/report-paid", ReportPaidBody(method.name, reference?.takeIf { it.isNotBlank() }))
            .map { it.toDomain() }
}
